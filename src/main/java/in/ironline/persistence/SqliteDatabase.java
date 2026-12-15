package in.ironline.persistence;

import in.ironline.model.*;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteConnection;
import org.sqlite.SQLiteLimits;
import org.sqlite.mc.SQLiteMCChacha20Config;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/** SQLite persistence engine, SQLite3MultipleCiphers ChaCha20 encryption, strict schema validation, and atomic snapshot helper. */
final class SqliteDatabase {
    private static final byte[] SQLITE_HEADER = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
    private static final String CIPHER_NAME = "chacha20";
    static final int DEK_BYTES = 32;
    static final int SCHEMA_VERSION = 9;
    private static final String FORMAT_ID = "gymstack-sqlite";
    private static final java.util.regex.Pattern RECEIPT_SEQ_PATTERN =
            java.util.regex.Pattern.compile("^(.+-\\d{4})-(\\d+)$");
    private static final Set<String> CORE_TABLES = Set.of(
            "metadata", "trainers", "members", "plans", "memberships", "payments", "activity"
    );
    private static final Set<String> V2_TABLES = Set.of(
            "metadata", "trainers", "members", "plans", "memberships", "payments", "activity", "workspace_settings"
    );
    private static final Set<String> V4_TABLES = Set.of(
            "metadata", "trainers", "members", "plans", "memberships", "payments", "activity", "workspace_settings", "receipt_sequences"
    );

    private static final Set<String> V5_TABLES = java.util.stream.Stream.concat(V4_TABLES.stream(),
            java.util.stream.Stream.of("operations_staff", "operations_visits", "operations_schedule", "operations_audit"))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    private SqliteDatabase() {}

    static boolean isPlaintextSqliteFile(Path file) throws IOException {
        if (file == null || !Files.isRegularFile(file) || Files.size(file) < SQLITE_HEADER.length) {
            return false;
        }
        byte[] prefix = new byte[SQLITE_HEADER.length];
        try (InputStream in = Files.newInputStream(file)) {
            int read = in.readNBytes(prefix, 0, prefix.length);
            return read == prefix.length && Arrays.equals(prefix, SQLITE_HEADER);
        }
    }

    static Connection open(Path file, boolean readOnly) throws SQLException {
        return open(file, readOnly, null);
    }

    static Connection open(Path file, boolean readOnly, byte[] encryptionKey) throws SQLException {
        if (encryptionKey != null && encryptionKey.length != DEK_BYTES) {
            throw new IllegalArgumentException("Workspace encryption key must be 32 bytes.");
        }
        Path normalized = file.toAbsolutePath().normalize();
        try {
            if (Files.isRegularFile(normalized) && Files.size(normalized) >= SQLITE_HEADER.length) {
                boolean plainHeader = isPlaintextSqliteFile(normalized);
                if (encryptionKey != null && plainHeader) {
                    throw new SQLException("Unencrypted database must be migrated before encrypted access.");
                }
                if (encryptionKey == null && !plainHeader) {
                    throw new SQLException("Encrypted database cannot be loaded or restored without its workspace key.");
                }
            }
        } catch (IOException io) {
            throw new SQLException("Could not inspect database header.", io);
        }

        SQLiteConfig config = encryptionKey == null
                ? new SQLiteConfig()
                : SQLiteMCChacha20Config.getDefault()
                        .withRawUnsaltedKey(encryptionKey)
                        .build();
        config.setReadOnly(readOnly);
        config.setBusyTimeout(5000);
        config.enforceForeignKeys(true);
        config.enableLoadExtension(false);
        config.setTempStore(SQLiteConfig.TempStore.MEMORY);
        if (!readOnly) {
            config.setJournalMode(SQLiteConfig.JournalMode.DELETE);
            config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
        }
        String url = "jdbc:sqlite:" + normalized;
        Connection conn = DriverManager.getConnection(url, config.toProperties());
        try {
            applyConnectionHardening(conn, normalized, encryptionKey != null);
            return conn;
        } catch (SQLException | RuntimeException failure) {
            try {
                conn.close();
            } catch (SQLException sup) {
                failure.addSuppressed(sup);
            }
            throw failure;
        }
    }

    private static void applyConnectionHardening(Connection conn, Path file, boolean encrypted) throws SQLException {
        if (conn instanceof SQLiteConnection sqliteConn) {
            sqliteConn.setLimit(SQLiteLimits.SQLITE_LIMIT_EXPR_DEPTH, 128);
            sqliteConn.setLimit(SQLiteLimits.SQLITE_LIMIT_TRIGGER_DEPTH, 8);
        }
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA trusted_schema = OFF");
            st.execute("PRAGMA cell_size_check = ON");
            if (encrypted) {
                try (ResultSet rs = st.executeQuery("PRAGMA cipher")) {
                    String activeCipher = rs.next() ? rs.getString(1) : null;
                    if (!CIPHER_NAME.equalsIgnoreCase(activeCipher)) {
                        throw new SQLException("Expected ChaCha20 encryption on " + file.getFileName()
                                + " but cipher was " + activeCipher + ".");
                    }
                }
            }
        }
    }

    static WorkspaceSnapshot readAndVerify(Path file, String expectedWorkspaceKind) throws IOException {
        return readAndVerify(file, expectedWorkspaceKind, null);
    }

    static WorkspaceSnapshot readAndVerify(Path file, String expectedWorkspaceKind,
                                             byte[] encryptionKey) throws IOException {
        if (!Files.exists(file)) return null;
        if (Files.isDirectory(file) || Files.size(file) == 0) {
            throw new IOException("Could not open " + file.getFileName()
                    + ". The database file is empty or incomplete, and has been preserved.");
        }
        try (Connection conn = open(file, true, encryptionKey)) {
            verifyIntegrity(conn, file);
            verifyAllowedSchemaObjects(conn, file);
            int version = userVersion(conn);
            if (version <= 0) {
                throw new IOException("Could not open " + file.getFileName()
                        + ". The database schema is missing or uninitialized, and the file has been preserved.");
            }
            if (version > SCHEMA_VERSION) {
                throw new IOException(file.getFileName() + " uses schema v" + version
                        + ", which requires a newer version of GymStack. The existing file has been preserved.");
            }
            Set<String> requiredTables = version >= 5 ? V5_TABLES : version >= 4 ? V4_TABLES : (version >= 2 ? V2_TABLES : CORE_TABLES);
            verifyRequiredTables(conn, file, requiredTables);
            Map<String, String> meta = readMetadata(conn);
            validateMetadata(meta, file, version, expectedWorkspaceKind);
            boolean demo = "demo".equals(meta.get("workspace_kind"));
            GymData data = readEntities(conn, version);
            validateDomainIntegrity(data);
            WorkspaceSettings settings = version >= 2
                    ? readSettings(conn, version)
                    : WorkspaceSettings.defaults(demo);
            return new WorkspaceSnapshot(data, settings, meta, version);
        } catch (SQLException | RuntimeException failure) {
            if (failure instanceof IOException io) throw io;
            String msg = failure.getMessage() == null ? "" : failure.getMessage();
            if (encryptionKey != null && (msg.contains("SQLITE_NOTADB") || msg.contains("file is not a database")
                    || msg.contains("SQLITE_CORRUPT") || msg.contains("database disk image is malformed"))) {
                throw new EncryptedDatabaseException("Could not unlock or verify encrypted database "
                        + file.getFileName() + ". The workspace key may not match or the file was modified. "
                        + "The original file has been preserved.", failure);
            }
            throw new IOException("Could not open " + file.getFileName()
                    + ". The original file has been preserved. " + msg, failure);
        }
    }

    static void save(Path file, GymData data, WorkspaceSettings settings, boolean demo,
                     Map<String, String> extraMeta) throws IOException {
        save(file, data, settings, demo, extraMeta, false, null);
    }

    static void save(Path file, GymData data, WorkspaceSettings settings, boolean demo,
                     Map<String, String> extraMeta, boolean resetOperations) throws IOException {
        save(file, data, settings, demo, extraMeta, resetOperations, null);
    }

    static void save(Path file, GymData data, WorkspaceSettings settings, boolean demo,
                     Map<String, String> extraMeta, boolean resetOperations,
                     byte[] encryptionKey) throws IOException {
        String expectedKind = demo ? "demo" : "live";
        WorkspaceSettings effectiveSettings = settings == null ? WorkspaceSettings.defaults(demo) : settings;
        validateDomainIntegrity(data);
        Files.createDirectories(file.getParent());
        if (!Files.exists(file)) {
            Path staged = Files.createTempFile(file.getParent(), "gymdb-", ".tmp");
            try {
                Map<String, String> meta = new LinkedHashMap<>(extraMeta);
                meta.putIfAbsent("created_at", Instant.now().toString());
                if (encryptionKey != null) {
                    meta.put("encryption_cipher", CIPHER_NAME);
                }
                stageCopyVerified(data, effectiveSettings, demo, staged, meta, encryptionKey);
                Files.move(staged, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                restrictOwnerOnly(file.getParent());
                restrictOwnerOnly(file);
            } finally {
                Files.deleteIfExists(staged);
            }
            return;
        }

        WorkspaceSnapshot current = readAndVerify(file, expectedKind, encryptionKey);
        WorkspaceSettings settingsToPersist = settings != null ? settings : current.settings();
        if (current.schemaVersion() < SCHEMA_VERSION) {
            upgradeToCurrentSchema(file, demo, settingsToPersist, current.schemaVersion(), encryptionKey);
        }
        try (Connection conn = open(file, false, encryptionKey)) {
            conn.setAutoCommit(false);
            try {
                if (resetOperations) {
                    try (Statement operations = conn.createStatement()) {
                        operations.executeUpdate("DELETE FROM operations_visits");
                        operations.executeUpdate("DELETE FROM operations_schedule");
                        operations.executeUpdate("DELETE FROM operations_audit");
                        operations.executeUpdate("DELETE FROM operations_staff");
                        operations.executeUpdate("DELETE FROM metadata WHERE key = 'operations_revision'");
                    }
                }
                writeDataRows(conn, data);
                syncReceiptSequences(conn, data);
                writeSettingsRow(conn, settingsToPersist);
                Map<String, String> metaUpdates = new LinkedHashMap<>(extraMeta);
                if (encryptionKey != null) {
                    metaUpdates.put("encryption_cipher", CIPHER_NAME);
                }
                upsertMetadata(conn, demo, metaUpdates, data, settingsToPersist);
                conn.commit();
                restrictOwnerOnly(file);
            } catch (SQLException | RuntimeException failure) {
                rollbackQuietly(conn);
                throw failure;
            }
        } catch (SQLException | RuntimeException failure) {
            throw new IOException("Could not save workspace changes cleanly. " + failure.getMessage(), failure);
        }
    }

    static void saveSettingsOnly(Path file, WorkspaceSettings settings, boolean demo) throws IOException {
        saveSettingsOnly(file, settings, demo, null);
    }

    static void saveSettingsOnly(Path file, WorkspaceSettings settings, boolean demo,
                                 byte[] encryptionKey) throws IOException {
        Objects.requireNonNull(settings);
        String expectedKind = demo ? "demo" : "live";
        WorkspaceSnapshot current = readAndVerify(file, expectedKind, encryptionKey);
        if (current == null) {
            throw new IOException("No workspace database exists to save settings.");
        }
        if (current.schemaVersion() < SCHEMA_VERSION) {
            upgradeToCurrentSchema(file, demo, settings, current.schemaVersion(), encryptionKey);
            return;
        }
        try (Connection conn = open(file, false, encryptionKey)) {
            conn.setAutoCommit(false);
            try {
                writeSettingsRow(conn, settings);
                upsertMetadata(conn, demo, Map.of(), current.data(), settings);
                conn.commit();
                restrictOwnerOnly(file);
            } catch (SQLException | RuntimeException failure) {
                rollbackQuietly(conn);
                throw failure;
            }
        } catch (SQLException | RuntimeException failure) {
            throw new IOException("Could not save workspace settings cleanly. " + failure.getMessage(), failure);
        }
    }

    static void upgradeToCurrentSchema(Path file, boolean demo, WorkspaceSettings importedSettings) throws IOException {
        upgradeToCurrentSchema(file, demo, importedSettings, null);
    }

    static void upgradeToCurrentSchema(Path file, boolean demo, WorkspaceSettings importedSettings,
                                       byte[] encryptionKey) throws IOException {
        String expectedKind = demo ? "demo" : "live";
        WorkspaceSnapshot snap = readAndVerify(file, expectedKind, encryptionKey);
        if (snap == null || snap.schemaVersion() >= SCHEMA_VERSION) return;
        upgradeToCurrentSchema(file, demo, importedSettings, snap.schemaVersion(), encryptionKey);
    }

    private static void upgradeToCurrentSchema(Path file, boolean demo, WorkspaceSettings importedSettings,
                                               int fromVersion, byte[] encryptionKey) throws IOException {
        String expectedKind = demo ? "demo" : "live";
        WorkspaceSnapshot snap = readAndVerify(file, expectedKind, encryptionKey);
        if (snap == null || snap.schemaVersion() >= SCHEMA_VERSION) return;
        WorkspaceSettings baseSettings = fromVersion >= 2
                ? snap.settings()
                : (importedSettings == null ? WorkspaceSettings.defaults(demo) : importedSettings);
        try (Connection conn = open(file, false, encryptionKey)) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                if (fromVersion < 2) {
                    createSettingsTable(st);
                }
                if (fromVersion < 3) {
                    addV3Columns(conn);
                }
                if (fromVersion < 4) {
                    addV4Schema(conn, st);
                }
                if (fromVersion < 5) {
                    OperationsSchema.create(st);
                }
                if (fromVersion < 6) {
                    upgradePayments(st);
                }
                if (fromVersion < 7) {
                    ensureColumn(conn, "memberships", "freeze_windows TEXT NOT NULL DEFAULT ''");
                    ensureColumn(conn, "memberships", "cancelled_on TEXT NULL");
                }
                if (fromVersion < 8) addAdjustmentColumns(conn);
                if (fromVersion < 9) {
                    ensureColumn(conn, "memberships", "discount TEXT NOT NULL DEFAULT '0'");
                }
                syncReceiptSequences(conn, snap.data());
                writeSettingsRow(conn, baseSettings);
                st.execute("PRAGMA user_version = " + SCHEMA_VERSION);
                upsertMetadata(conn, demo, Map.of("upgraded_at", Instant.now().toString()), snap.data(), baseSettings);
                conn.commit();
            } catch (SQLException | RuntimeException failure) {
                rollbackQuietly(conn);
                throw failure;
            }
        } catch (SQLException failure) {
            throw new IOException("Schema upgrade failed cleanly. Original file was preserved. " + failure.getMessage(), failure);
        }
    }

    private static void addAdjustmentColumns(Connection conn) throws SQLException {
        ensureColumn(conn, "payments", "adjustment_original_id TEXT NULL");
        ensureColumn(conn, "payments", "adjustment_original_receipt TEXT NULL");
        ensureColumn(conn, "payments", "adjustment_kind TEXT NULL");
        ensureColumn(conn, "payments", "adjustment_reason TEXT NULL");
        ensureColumn(conn, "payments", "adjustment_actor TEXT NULL");
    }

    private static void addV3Columns(Connection conn) throws SQLException {
        ensureColumn(conn, "plans", "currency_code TEXT NOT NULL DEFAULT 'INR'");
        ensureColumn(conn, "memberships", "currency_code TEXT NOT NULL DEFAULT 'INR'");
        ensureColumn(conn, "payments", "currency_code TEXT NOT NULL DEFAULT 'INR'");
        ensureColumn(conn, "payments", "receipt_code TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "workspace_settings", "locale_tag TEXT NOT NULL DEFAULT 'en-IN'");
        ensureColumn(conn, "workspace_settings", "currency_code TEXT NOT NULL DEFAULT 'INR'");
        ensureColumn(conn, "workspace_settings", "time_zone_id TEXT NOT NULL DEFAULT 'Asia/Kolkata'");
        ensureColumn(conn, "workspace_settings", "date_format TEXT NOT NULL DEFAULT 'MEDIUM_DMY'");
        ensureColumn(conn, "workspace_settings", "gym_phone TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "workspace_settings", "gym_email TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "workspace_settings", "tax_id TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "workspace_settings", "receipt_prefix TEXT NOT NULL DEFAULT 'GS'");
        ensureColumn(conn, "workspace_settings", "receipt_footer TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "workspace_settings", "logo_png BLOB NULL");
    }

    private static void addV4Schema(Connection conn, Statement st) throws SQLException {
        ensureColumn(conn, "payments", "receipt_gym_name TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_branch TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_location TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_gym_phone TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_gym_email TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_tax_id TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_footer TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_logo_png BLOB NULL");
        ensureColumn(conn, "payments", "receipt_member_code TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_member_phone TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "receipt_member_email TEXT NOT NULL DEFAULT ''");
        ensureColumn(conn, "payments", "has_receipt_snapshot INTEGER NOT NULL DEFAULT 0 CHECK (has_receipt_snapshot IN (0, 1))");
        st.execute("""
                CREATE TABLE IF NOT EXISTS receipt_sequences (
                    prefix_year TEXT PRIMARY KEY NOT NULL,
                    last_seq INTEGER NOT NULL CHECK (last_seq >= 0)
                )""");
        st.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS idx_payments_receipt_code
                ON payments(LOWER(receipt_code)) WHERE receipt_code <> ''""");
    }

    private static void ensureColumn(Connection conn, String table, String definition) throws SQLException {
        String columnName = definition.substring(0, definition.indexOf(' '));
        Set<String> columns = tableColumns(conn, table);
        if (!columns.contains(columnName)) {
            try (Statement st = conn.createStatement()) {
                st.execute("ALTER TABLE " + table + " ADD COLUMN " + definition);
            }
        }
    }

    private static Set<String> tableColumns(Connection conn, String table) throws SQLException {
        Set<String> cols = new HashSet<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) cols.add(rs.getString("name"));
        }
        return cols;
    }

    static void stageCopyVerified(GymData data, WorkspaceSettings settings, boolean demo,
                                  Path destination, Map<String, String> extraMeta) throws IOException {
        stageCopyVerified(data, settings, demo, destination, extraMeta, null);
    }

    static void stageCopyVerified(GymData data, WorkspaceSettings settings, boolean demo,
                                  Path destination, Map<String, String> extraMeta,
                                  byte[] encryptionKey) throws IOException {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(demo) : settings;
        writeBrandNew(destination, data, effective, demo, extraMeta, encryptionKey);
        WorkspaceSnapshot verified = readAndVerify(destination, demo ? "demo" : "live", encryptionKey);
        if (verified == null || !equivalent(data, verified.data()) || !effective.equals(verified.settings())) {
            throw new IOException("Database verification failed after writing staged snapshot.");
        }
        if (encryptionKey != null && isPlaintextSqliteFile(destination)) {
            throw new IOException("Database encryption verification failed: staged snapshot still carries a plaintext header.");
        }
    }

    static void vacuumInto(Path sourceDb, Path destinationFile) throws IOException {
        vacuumInto(sourceDb, null, destinationFile, null);
    }

    static void vacuumInto(Path sourceDb, byte[] sourceKey, Path destinationFile, byte[] destinationKey) throws IOException {
        if (destinationKey != null && destinationKey.length != DEK_BYTES) {
            throw new IllegalArgumentException("Destination encryption key must be 32 bytes.");
        }
        Files.deleteIfExists(destinationFile);
        Path normalizedDest = destinationFile.toAbsolutePath().normalize();
        try (Connection conn = open(sourceDb, true, sourceKey)) {
            if (destinationKey == null) {
                try (PreparedStatement stmt = conn.prepareStatement("VACUUM INTO ?")) {
                    stmt.setString(1, normalizedDest.toString());
                    stmt.execute();
                }
            } else {
                String uri = normalizedDest.toUri().toString()
                        + "?cipher=" + CIPHER_NAME
                        + "&legacy=0&key=raw:" + toHex(destinationKey);
                try (Statement st = conn.createStatement()) {
                    st.execute("VACUUM INTO '" + uri.replace("'", "''") + "'");
                }
                if (isPlaintextSqliteFile(normalizedDest)) {
                    throw new IOException("Encrypted VACUUM verification failed: plaintext header detected.");
                }
            }
        } catch (SQLException failure) {
            throw new IOException("Could not create backup snapshot. " + failure.getMessage(), failure);
        }
    }

    static void rekeyDatabase(Path file, byte[] currentKey, byte[] newKey) throws IOException {
        Objects.requireNonNull(currentKey);
        Objects.requireNonNull(newKey);
        if (currentKey.length != DEK_BYTES || newKey.length != DEK_BYTES) {
            throw new IllegalArgumentException("Encryption keys must be 32 bytes.");
        }
        try (Connection conn = open(file, false, currentKey);
             Statement st = conn.createStatement()) {
            st.execute("PRAGMA rekey = 'raw:" + toHex(newKey) + "'");
        } catch (SQLException failure) {
            throw new IOException("Could not rotate database encryption key cleanly. " + failure.getMessage(), failure);
        }
        if (isPlaintextSqliteFile(file)) {
            throw new IOException("Database key rotation verification failed: plaintext header detected.");
        }
    }

    static boolean equivalent(GymData a, GymData b) {
        if (a == null || b == null) return false;
        if (a.trainers().size() != b.trainers().size() || a.members().size() != b.members().size()
                || a.plans().size() != b.plans().size() || a.memberships().size() != b.memberships().size()
                || a.payments().size() != b.payments().size() || a.activity().size() != b.activity().size()) {
            return false;
        }
        for (int i = 0; i < a.trainers().size(); i++) {
            Trainer x = a.trainers().get(i), y = b.trainers().get(i);
            if (!Objects.equals(x.id(), y.id()) || !Objects.equals(x.name(), y.name())
                    || !Objects.equals(x.phone(), y.phone()) || !Objects.equals(x.specialty(), y.specialty())
                    || x.capacity() != y.capacity()) return false;
        }
        for (int i = 0; i < a.members().size(); i++) {
            Member x = a.members().get(i), y = b.members().get(i);
            if (!Objects.equals(x.id(), y.id()) || !Objects.equals(x.name(), y.name())
                    || !Objects.equals(x.phone(), y.phone()) || !Objects.equals(x.email(), y.email())
                    || !Objects.equals(x.joinedOn(), y.joinedOn()) || !Objects.equals(x.trainerId(), y.trainerId())) {
                return false;
            }
        }
        for (int i = 0; i < a.plans().size(); i++) {
            Plan x = a.plans().get(i), y = b.plans().get(i);
            if (!Objects.equals(x.id(), y.id()) || !Objects.equals(x.name(), y.name())
                    || x.term() != y.term() || x.fee().compareTo(y.fee()) != 0 || x.offered() != y.offered()
                    || !Objects.equals(x.currencyCode(), y.currencyCode())) {
                return false;
            }
        }
        for (int i = 0; i < a.memberships().size(); i++) {
            Membership x = a.memberships().get(i), y = b.memberships().get(i);
            if (!Objects.equals(x.id(), y.id()) || !Objects.equals(x.memberId(), y.memberId())
                    || !Objects.equals(x.memberName(), y.memberName()) || !Objects.equals(x.planId(), y.planId())
                    || !Objects.equals(x.planName(), y.planName()) || x.term() != y.term()
                    || x.fee().compareTo(y.fee()) != 0 || !Objects.equals(x.start(), y.start())
                    || !Objects.equals(x.end(), y.end()) || !Objects.equals(x.currencyCode(), y.currencyCode())
                    || !x.holds().equals(y.holds()) || !Objects.equals(x.cancelledOn(), y.cancelledOn())
                    || x.discount().compareTo(y.discount()) != 0) return false;
        }
        for (int i = 0; i < a.payments().size(); i++) {
            Payment x = a.payments().get(i), y = b.payments().get(i);
            if (!Objects.equals(x.id(), y.id()) || !Objects.equals(x.membershipId(), y.membershipId())
                    || !Objects.equals(x.memberName(), y.memberName()) || !Objects.equals(x.planName(), y.planName())
                    || x.amount().compareTo(y.amount()) != 0 || !Objects.equals(x.paidOn(), y.paidOn())
                    || x.method() != y.method()
                    || !Objects.equals(x.currencyCode(), y.currencyCode())
                    || !Objects.equals(x.receiptCode(), y.receiptCode())
                    || !Objects.equals(x.receiptSnapshot(), y.receiptSnapshot())
                    || !Objects.equals(x.adjustment(), y.adjustment())) return false;
        }
        for (int i = 0; i < a.activity().size(); i++) {
            Activity x = a.activity().get(i), y = b.activity().get(i);
            if (!Objects.equals(x.date(), y.date()) || x.kind() != y.kind()
                    || !Objects.equals(x.title(), y.title()) || !Objects.equals(x.detail(), y.detail())
                    || !Objects.equals(x.recordId(), y.recordId())) return false;
        }
        return true;
    }

    static String contentDigest(GymData data, WorkspaceSettings settings) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder(1024);
            for (Trainer t : data.trainers()) {
                sb.append("T|").append(t.id()).append('|').append(t.name()).append('|')
                        .append(t.phone()).append('|').append(t.specialty()).append('|').append(t.capacity()).append('\n');
            }
            for (Member m : data.members()) {
                sb.append("M|").append(m.id()).append('|').append(m.name()).append('|').append(m.phone()).append('|')
                        .append(m.email()).append('|').append(m.joinedOn()).append('|').append(m.trainerId()).append('\n');
            }
            for (Plan p : data.plans()) {
                sb.append("P|").append(p.id()).append('|').append(p.name()).append('|').append(p.term().name())
                        .append('|').append(p.fee().toPlainString()).append('|').append(p.offered())
                        .append('|').append(p.currencyCode()).append('\n');
            }
            for (Membership s : data.memberships()) {
                sb.append("S|").append(s.id()).append('|').append(s.memberId()).append('|').append(s.memberName()).append('|')
                        .append(s.planId()).append('|').append(s.planName()).append('|').append(s.term().name()).append('|')
                        .append(s.fee().toPlainString()).append('|').append(s.start()).append('|').append(s.end())
                        .append('|').append(s.currencyCode());
                if (!s.holds().isEmpty() || s.cancelledOn() != null) {
                    sb.append('|').append(encodeHolds(s.holds())).append('|').append(s.cancelledOn());
                }
                if (s.discount().signum() != 0) sb.append("|D|").append(s.discount().toPlainString());
                sb.append('\n');
            }
            for (Payment y : data.payments()) {
                sb.append("Y|").append(y.id()).append('|').append(y.membershipId()).append('|').append(y.memberName()).append('|')
                        .append(y.planName()).append('|').append(y.amount().toPlainString()).append('|')
                        .append(y.paidOn()).append('|').append(y.method().name())
                        .append('|').append(y.currencyCode()).append('|').append(y.receiptCode());
                if (y.receiptSnapshot() != null) {
                    ReceiptSnapshot rs = y.receiptSnapshot();
                    sb.append("|S|").append(rs.gymName()).append('|').append(rs.branch()).append('|').append(rs.location())
                            .append('|').append(rs.gymPhone()).append('|').append(rs.gymEmail()).append('|').append(rs.taxId())
                            .append('|').append(rs.receiptFooter()).append('|').append(rs.memberCode())
                            .append('|').append(rs.memberPhone()).append('|').append(rs.memberEmail()).append('|')
                            .append(rs.hasLogo() ? Base64.getEncoder().encodeToString(rs.logoBytes()) : "");
                }
                if (y.adjustment() != null) {
                    Payment.Adjustment adjustment = y.adjustment();
                    sb.append("|R|").append(adjustment.originalId()).append('|')
                            .append(adjustment.originalReceipt()).append('|').append(adjustment.kind().name())
                            .append('|').append(adjustment.reason().length()).append(':').append(adjustment.reason())
                            .append('|').append(adjustment.recordedBy());
                }
                sb.append('\n');
            }
            for (Activity a : data.activity()) {
                sb.append("A|").append(a.date()).append('|').append(a.kind().name()).append('|').append(a.title())
                        .append('|').append(a.detail()).append('|').append(a.recordId()).append('\n');
            }
            if (settings != null) {
                sb.append("W|").append(settings.gymName()).append('|').append(settings.branch()).append('|')
                        .append(settings.location()).append('|').append(settings.opens()).append('|')
                        .append(settings.closes()).append('|')
                        .append(settings.openDays().stream().sorted().map(DayOfWeek::name).collect(Collectors.joining(",")))
                        .append('|').append(settings.paymentMethod()).append('|').append(settings.renewalBadge())
                        .append('|').append(settings.localeTag()).append('|').append(settings.currencyCode())
                        .append('|').append(settings.timeZoneId()).append('|').append(settings.dateFormat().name())
                        .append('|').append(settings.gymPhone()).append('|').append(settings.gymEmail())
                        .append('|').append(settings.taxId()).append('|').append(settings.receiptPrefix())
                        .append('|').append(settings.receiptFooter()).append('|')
                        .append(settings.logo().isEmpty() ? "" : Base64.getEncoder().encodeToString(settings.logo().bytes())).append('\n');
            }
            return HexFormat.of().formatHex(md.digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException unreachable) {
            throw new IllegalStateException(unreachable);
        }
    }

    private static void writeBrandNew(Path target, GymData data, WorkspaceSettings settings,
                                      boolean demo, Map<String, String> meta,
                                      byte[] encryptionKey) throws IOException {
        Files.deleteIfExists(target);
        try (Connection conn = open(target, false, encryptionKey)) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                createSchema(st);
                addAdjustmentColumns(conn);
                OperationsSchema.create(st);
                st.execute("PRAGMA user_version = " + SCHEMA_VERSION);
                writeDataRows(conn, data);
                syncReceiptSequences(conn, data);
                writeSettingsRow(conn, settings);
                Map<String, String> fullMeta = new LinkedHashMap<>(meta);
                if (encryptionKey != null) {
                    fullMeta.put("encryption_cipher", CIPHER_NAME);
                }
                upsertMetadata(conn, demo, fullMeta, data, settings);
                conn.commit();
            } catch (SQLException | RuntimeException failure) {
                rollbackQuietly(conn);
                throw failure;
            }
        } catch (SQLException failure) {
            throw new IOException("Could not create workspace database. " + failure.getMessage(), failure);
        }
    }

    private static void upgradePayments(Statement st) throws SQLException {
        st.execute("DROP INDEX IF EXISTS idx_payments_receipt_code");
        st.execute("DROP INDEX IF EXISTS idx_payments_membership");
        st.execute("ALTER TABLE payments RENAME TO payments_before_installments");
        createPaymentsTable(st);
        st.execute("""
                INSERT INTO payments
                SELECT sort_order, id, membership_id, member_name, plan_name, amount, paid_on, method,
                    currency_code, receipt_code, receipt_gym_name, receipt_branch, receipt_location,
                    receipt_gym_phone, receipt_gym_email, receipt_tax_id, receipt_footer, receipt_logo_png,
                    receipt_member_code, receipt_member_phone, receipt_member_email, has_receipt_snapshot
                FROM payments_before_installments""");
        st.execute("DROP TABLE payments_before_installments");
    }

    private static void createPaymentsTable(Statement st) throws SQLException {
        st.execute("""
                CREATE TABLE payments (
                    sort_order INTEGER NOT NULL,
                    id TEXT PRIMARY KEY NOT NULL,
                    membership_id TEXT NOT NULL REFERENCES memberships(id),
                    member_name TEXT NOT NULL,
                    plan_name TEXT NOT NULL,
                    amount TEXT NOT NULL,
                    paid_on TEXT NOT NULL,
                    method TEXT NOT NULL,
                    currency_code TEXT NOT NULL DEFAULT 'INR',
                    receipt_code TEXT NOT NULL DEFAULT '',
                    receipt_gym_name TEXT NOT NULL DEFAULT '',
                    receipt_branch TEXT NOT NULL DEFAULT '',
                    receipt_location TEXT NOT NULL DEFAULT '',
                    receipt_gym_phone TEXT NOT NULL DEFAULT '',
                    receipt_gym_email TEXT NOT NULL DEFAULT '',
                    receipt_tax_id TEXT NOT NULL DEFAULT '',
                    receipt_footer TEXT NOT NULL DEFAULT '',
                    receipt_logo_png BLOB NULL,
                    receipt_member_code TEXT NOT NULL DEFAULT '',
                    receipt_member_phone TEXT NOT NULL DEFAULT '',
                    receipt_member_email TEXT NOT NULL DEFAULT '',
                    has_receipt_snapshot INTEGER NOT NULL DEFAULT 0 CHECK (has_receipt_snapshot IN (0, 1))
                )""");
        st.execute("CREATE INDEX idx_payments_membership ON payments(membership_id)");
        st.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS idx_payments_receipt_code
                ON payments(LOWER(receipt_code)) WHERE receipt_code <> ''""");
    }

    private static void createSchema(Statement st) throws SQLException {
        st.execute("""
                CREATE TABLE metadata (
                    key TEXT PRIMARY KEY NOT NULL,
                    value TEXT NOT NULL
                )""");
        st.execute("""
                CREATE TABLE trainers (
                    sort_order INTEGER NOT NULL,
                    id TEXT PRIMARY KEY NOT NULL,
                    name TEXT NOT NULL,
                    phone TEXT NOT NULL,
                    specialty TEXT NOT NULL,
                    capacity INTEGER NOT NULL CHECK (capacity BETWEEN 1 AND 100)
                )""");
        st.execute("""
                CREATE TABLE members (
                    sort_order INTEGER NOT NULL,
                    id TEXT PRIMARY KEY NOT NULL,
                    name TEXT NOT NULL,
                    phone TEXT NOT NULL,
                    email TEXT NOT NULL,
                    joined_on TEXT NOT NULL,
                    trainer_id TEXT NULL REFERENCES trainers(id) ON DELETE SET NULL
                )""");
        st.execute("""
                CREATE TABLE plans (
                    sort_order INTEGER NOT NULL,
                    id TEXT PRIMARY KEY NOT NULL,
                    name TEXT NOT NULL,
                    term TEXT NOT NULL,
                    fee TEXT NOT NULL,
                    offered INTEGER NOT NULL CHECK (offered IN (0, 1)),
                    currency_code TEXT NOT NULL DEFAULT 'INR'
                )""");
        st.execute("""
                CREATE TABLE memberships (
                    sort_order INTEGER NOT NULL,
                    id TEXT PRIMARY KEY NOT NULL,
                    member_id TEXT NOT NULL,
                    member_name TEXT NOT NULL,
                    plan_id TEXT NOT NULL,
                    plan_name TEXT NOT NULL,
                    term TEXT NOT NULL,
                    fee TEXT NOT NULL,
                    start_date TEXT NOT NULL,
                    end_date TEXT NOT NULL,
                    currency_code TEXT NOT NULL DEFAULT 'INR',
                    freeze_windows TEXT NOT NULL DEFAULT '',
                    cancelled_on TEXT NULL,
                    discount TEXT NOT NULL DEFAULT '0'
                )""");
        createPaymentsTable(st);
        st.execute("""
                CREATE TABLE receipt_sequences (
                    prefix_year TEXT PRIMARY KEY NOT NULL,
                    last_seq INTEGER NOT NULL CHECK (last_seq >= 0)
                )""");
        st.execute("""
                CREATE TABLE activity (
                    seq INTEGER PRIMARY KEY AUTOINCREMENT,
                    event_date TEXT NOT NULL,
                    kind TEXT NOT NULL,
                    title TEXT NOT NULL,
                    detail TEXT NOT NULL,
                    record_id TEXT NULL
                )""");
        createSettingsTable(st);
    }

    private static void createSettingsTable(Statement st) throws SQLException {
        st.execute("""
                CREATE TABLE IF NOT EXISTS workspace_settings (
                    id INTEGER PRIMARY KEY CHECK (id = 1),
                    gym_name TEXT NOT NULL,
                    branch TEXT NOT NULL,
                    location TEXT NOT NULL,
                    opens TEXT NOT NULL,
                    closes TEXT NOT NULL,
                    open_days TEXT NOT NULL,
                    payment_method TEXT NOT NULL,
                    renewal_badge INTEGER NOT NULL CHECK (renewal_badge IN (0, 1)),
                    locale_tag TEXT NOT NULL DEFAULT 'en-IN',
                    currency_code TEXT NOT NULL DEFAULT 'INR',
                    time_zone_id TEXT NOT NULL DEFAULT 'Asia/Kolkata',
                    date_format TEXT NOT NULL DEFAULT 'MEDIUM_DMY',
                    gym_phone TEXT NOT NULL DEFAULT '',
                    gym_email TEXT NOT NULL DEFAULT '',
                    tax_id TEXT NOT NULL DEFAULT '',
                    receipt_prefix TEXT NOT NULL DEFAULT 'GS',
                    receipt_footer TEXT NOT NULL DEFAULT '',
                    logo_png BLOB NULL
                )""");
    }

    private static void writeDataRows(Connection conn, GymData data) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("DELETE FROM payments");
            st.executeUpdate("DELETE FROM memberships");
            st.executeUpdate("DELETE FROM members");
            st.executeUpdate("DELETE FROM trainers");
            st.executeUpdate("DELETE FROM plans");
            st.executeUpdate("DELETE FROM activity");
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO trainers(sort_order, id, name, phone, specialty, capacity) VALUES(?, ?, ?, ?, ?, ?)")) {
            int i = 0;
            for (Trainer t : data.trainers()) {
                ps.setInt(1, i++);
                ps.setString(2, t.id().toString());
                ps.setString(3, t.name());
                ps.setString(4, t.phone());
                ps.setString(5, t.specialty());
                ps.setInt(6, t.capacity());
                ps.addBatch();
            }
            ps.executeBatch();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO members(sort_order, id, name, phone, email, joined_on, trainer_id) VALUES(?, ?, ?, ?, ?, ?, ?)")) {
            int i = 0;
            for (Member m : data.members()) {
                ps.setInt(1, i++);
                ps.setString(2, m.id().toString());
                ps.setString(3, m.name());
                ps.setString(4, m.phone());
                ps.setString(5, m.email());
                ps.setString(6, m.joinedOn().toString());
                if (m.trainerId() == null) ps.setNull(7, Types.VARCHAR);
                else ps.setString(7, m.trainerId().toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO plans(sort_order, id, name, term, fee, offered, currency_code) VALUES(?, ?, ?, ?, ?, ?, ?)")) {
            int i = 0;
            for (Plan p : data.plans()) {
                ps.setInt(1, i++);
                ps.setString(2, p.id().toString());
                ps.setString(3, p.name());
                ps.setString(4, p.term().name());
                ps.setString(5, p.fee().toPlainString());
                ps.setInt(6, p.offered() ? 1 : 0);
                ps.setString(7, p.currencyCode());
                ps.addBatch();
            }
            ps.executeBatch();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO memberships(sort_order, id, member_id, member_name, plan_id, plan_name, term, fee, start_date, end_date, currency_code, freeze_windows, cancelled_on, discount) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            int i = 0;
            for (Membership s : data.memberships()) {
                ps.setInt(1, i++);
                ps.setString(2, s.id().toString());
                ps.setString(3, s.memberId().toString());
                ps.setString(4, s.memberName());
                ps.setString(5, s.planId().toString());
                ps.setString(6, s.planName());
                ps.setString(7, s.term().name());
                ps.setString(8, s.fee().toPlainString());
                ps.setString(9, s.start().toString());
                ps.setString(10, s.end().toString());
                ps.setString(11, s.currencyCode());
                ps.setString(12, encodeHolds(s.holds()));
                ps.setString(13, s.cancelledOn() == null ? null : s.cancelledOn().toString());
                ps.setString(14, s.discount().toPlainString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO payments(sort_order, id, membership_id, member_name, plan_name, amount, paid_on, method, currency_code, receipt_code, "
                        + "receipt_gym_name, receipt_branch, receipt_location, receipt_gym_phone, receipt_gym_email, receipt_tax_id, receipt_footer, receipt_logo_png, "
                        + "receipt_member_code, receipt_member_phone, receipt_member_email, has_receipt_snapshot, "
                        + "adjustment_original_id, adjustment_original_receipt, adjustment_kind, adjustment_reason, adjustment_actor) "
                        + "VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            int i = 0;
            for (Payment y : data.payments()) {
                ps.setInt(1, i++);
                ps.setString(2, y.id().toString());
                ps.setString(3, y.membershipId().toString());
                ps.setString(4, y.memberName());
                ps.setString(5, y.planName());
                ps.setString(6, y.amount().toPlainString());
                ps.setString(7, y.paidOn().toString());
                ps.setString(8, y.method().name());
                ps.setString(9, y.currencyCode());
                ps.setString(10, y.receiptCode());
                ReceiptSnapshot rs = y.receiptSnapshot();
                if (rs != null) {
                    ps.setString(11, rs.gymName());
                    ps.setString(12, rs.branch());
                    ps.setString(13, rs.location());
                    ps.setString(14, rs.gymPhone());
                    ps.setString(15, rs.gymEmail());
                    ps.setString(16, rs.taxId());
                    ps.setString(17, rs.receiptFooter());
                    if (rs.hasLogo()) ps.setBytes(18, rs.logoBytes());
                    else ps.setNull(18, Types.BLOB);
                    ps.setString(19, rs.memberCode());
                    ps.setString(20, rs.memberPhone());
                    ps.setString(21, rs.memberEmail());
                    ps.setInt(22, 1);
                } else {
                    ps.setString(11, "");
                    ps.setString(12, "");
                    ps.setString(13, "");
                    ps.setString(14, "");
                    ps.setString(15, "");
                    ps.setString(16, "");
                    ps.setString(17, "");
                    ps.setNull(18, Types.BLOB);
                    ps.setString(19, "");
                    ps.setString(20, "");
                    ps.setString(21, "");
                    ps.setInt(22, 0);
                }
                Payment.Adjustment adjustment = y.adjustment();
                ps.setString(23, adjustment == null ? null : adjustment.originalId().toString());
                ps.setString(24, adjustment == null ? null : adjustment.originalReceipt());
                ps.setString(25, adjustment == null ? null : adjustment.kind().name());
                ps.setString(26, adjustment == null ? null : adjustment.reason());
                ps.setString(27, adjustment == null ? null : adjustment.recordedBy());
                ps.addBatch();
            }
            ps.executeBatch();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO activity(event_date, kind, title, detail, record_id) VALUES(?, ?, ?, ?, ?)")) {
            for (Activity a : data.activity()) {
                ps.setString(1, a.date().toString());
                ps.setString(2, a.kind().name());
                ps.setString(3, a.title());
                ps.setString(4, a.detail());
                if (a.recordId() == null) ps.setNull(5, Types.VARCHAR);
                else ps.setString(5, a.recordId().toString());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void writeSettingsRow(Connection conn, WorkspaceSettings settings) throws SQLException {
        String openDays = settings.openDays().stream().sorted().map(DayOfWeek::name).collect(Collectors.joining(","));
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO workspace_settings(
                    id, gym_name, branch, location, opens, closes, open_days, payment_method, renewal_badge,
                    locale_tag, currency_code, time_zone_id, date_format, gym_phone, gym_email, tax_id,
                    receipt_prefix, receipt_footer, logo_png
                )
                VALUES(1, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    gym_name=excluded.gym_name,
                    branch=excluded.branch,
                    location=excluded.location,
                    opens=excluded.opens,
                    closes=excluded.closes,
                    open_days=excluded.open_days,
                    payment_method=excluded.payment_method,
                    renewal_badge=excluded.renewal_badge,
                    locale_tag=excluded.locale_tag,
                    currency_code=excluded.currency_code,
                    time_zone_id=excluded.time_zone_id,
                    date_format=excluded.date_format,
                    gym_phone=excluded.gym_phone,
                    gym_email=excluded.gym_email,
                    tax_id=excluded.tax_id,
                    receipt_prefix=excluded.receipt_prefix,
                    receipt_footer=excluded.receipt_footer,
                    logo_png=excluded.logo_png
                """)) {
            ps.setString(1, settings.gymName());
            ps.setString(2, settings.branch());
            ps.setString(3, settings.location());
            ps.setString(4, settings.opens() == null ? "" : settings.opens().toString());
            ps.setString(5, settings.closes() == null ? "" : settings.closes().toString());
            ps.setString(6, openDays);
            ps.setString(7, settings.paymentMethod() == null ? "" : settings.paymentMethod().name());
            ps.setInt(8, settings.renewalBadge() ? 1 : 0);
            ps.setString(9, settings.localeTag());
            ps.setString(10, settings.currencyCode());
            ps.setString(11, settings.timeZoneId());
            ps.setString(12, settings.dateFormat().name());
            ps.setString(13, settings.gymPhone());
            ps.setString(14, settings.gymEmail());
            ps.setString(15, settings.taxId());
            ps.setString(16, settings.receiptPrefix());
            ps.setString(17, settings.receiptFooter());
            if (settings.logo().isEmpty()) ps.setNull(18, Types.BLOB);
            else ps.setBytes(18, settings.logo().bytes());
            ps.executeUpdate();
        }
    }

    private static void upsertMetadata(Connection conn, boolean demo, Map<String, String> extra,
                                       GymData data, WorkspaceSettings settings) throws SQLException {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("format", FORMAT_ID);
        entries.put("schema_version", Integer.toString(SCHEMA_VERSION));
        entries.put("workspace_kind", demo ? "demo" : "live");
        entries.put("content_digest", contentDigest(data, settings));
        entries.put("last_saved_at", Instant.now().toString());
        entries.putAll(extra);
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO metadata(key, value) VALUES(?, ?) ON CONFLICT(key) DO UPDATE SET value=excluded.value")) {
            for (var entry : entries.entrySet()) {
                ps.setString(1, entry.getKey());
                ps.setString(2, entry.getValue());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void verifyIntegrity(Connection conn, Path file) throws SQLException, IOException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("PRAGMA integrity_check(1)")) {
            if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) {
                throw new IOException("Database integrity check failed for " + file.getFileName()
                        + ". The original file has been preserved.");
            }
        }
    }

    private static int userVersion(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public static void restrictOwnerOnly(Path path) {
        if (path == null || !Files.exists(path)) return;
        if (WindowsDataProtection.isWindows()) {
            WindowsDataProtection.restrictNtfsOwnerOnly(path);
            return;
        }
        try {
            if (!java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) return;
            var perms = Files.isDirectory(path)
                    ? java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")
                    : java.nio.file.attribute.PosixFilePermissions.fromString("rw-------");
            Files.setPosixFilePermissions(path, perms);
        } catch (UnsupportedOperationException | IOException ignored) {
        }
    }

    private static void verifyRequiredTables(Connection conn, Path file, Set<String> required) throws SQLException, IOException {
        Set<String> present = new HashSet<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type='table'")) {
            while (rs.next()) present.add(rs.getString(1));
        }
        if (!present.containsAll(required)) {
            throw new IOException(file.getFileName() + " is missing required workspace tables. The file has been preserved.");
        }
    }

    private static void verifyAllowedSchemaObjects(Connection conn, Path file) throws SQLException, IOException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT type, name, sql FROM sqlite_master")) {
            while (rs.next()) {
                String type = rs.getString(1);
                String sql = rs.getString(3);
                if (!"table".equalsIgnoreCase(type) && !"index".equalsIgnoreCase(type)) {
                    throw new IOException(file.getFileName()
                            + " contains unsupported SQLite schema object (" + type + "). The file has been preserved.");
                }
                if ("table".equalsIgnoreCase(type) && sql != null
                        && sql.toUpperCase(Locale.ROOT).contains("VIRTUAL TABLE")) {
                    throw new IOException(file.getFileName()
                            + " contains unsupported virtual tables. The file has been preserved.");
                }
            }
        }
    }

    private static void validateMetadata(Map<String, String> meta, Path file, int version,
                                         String expectedWorkspaceKind) throws IOException {
        if (!FORMAT_ID.equals(meta.get("format"))) {
            throw new IOException(file.getFileName() + " is missing a valid GymStack format marker. The file has been preserved.");
        }
        String kind = meta.get("workspace_kind");
        if (!"demo".equals(kind) && !"live".equals(kind)) {
            throw new IOException(file.getFileName() + " is missing a valid workspace identity (demo/live). The file has been preserved.");
        }
        if (expectedWorkspaceKind != null && !expectedWorkspaceKind.equals(kind)) {
            throw new IOException(file.getFileName() + " belongs to the " + kind
                    + " workspace and cannot be loaded or restored into " + expectedWorkspaceKind + ".");
        }
        String metaVer = meta.get("schema_version");
        if (!Integer.toString(version).equals(metaVer)) {
            throw new IOException(file.getFileName() + " has inconsistent schema metadata. The file has been preserved.");
        }
    }

    private static Map<String, String> readMetadata(Connection conn) throws SQLException {
        Map<String, String> meta = new LinkedHashMap<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT key, value FROM metadata")) {
            while (rs.next()) meta.put(rs.getString(1), rs.getString(2));
        }
        return meta;
    }

    private static WorkspaceSettings readSettings(Connection conn, int version) throws SQLException, IOException {
        String sql = version >= 3
                ? "SELECT gym_name, branch, location, opens, closes, open_days, payment_method, renewal_badge, "
                        + "locale_tag, currency_code, time_zone_id, date_format, gym_phone, gym_email, tax_id, "
                        + "receipt_prefix, receipt_footer, logo_png FROM workspace_settings WHERE id = 1"
                : "SELECT gym_name, branch, location, opens, closes, open_days, payment_method, renewal_badge "
                        + "FROM workspace_settings WHERE id = 1";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (!rs.next()) {
                throw new IOException("Workspace settings row is missing from database.");
            }
            var days = EnumSet.noneOf(DayOfWeek.class);
            String openDaysRaw = Objects.requireNonNull(rs.getString(6));
            if (!openDaysRaw.isEmpty()) {
                for (String day : openDaysRaw.split(",")) days.add(DayOfWeek.valueOf(day));
            }
            String opensRaw = Objects.requireNonNull(rs.getString(4));
            String closesRaw = Objects.requireNonNull(rs.getString(5));
            String methodRaw = Objects.requireNonNull(rs.getString(7));
            if (version < 3) {
                return new WorkspaceSettings(
                        Objects.requireNonNull(rs.getString(1)),
                        Objects.requireNonNull(rs.getString(2)),
                        Objects.requireNonNull(rs.getString(3)),
                        opensRaw.isEmpty() ? null : LocalTime.parse(opensRaw),
                        closesRaw.isEmpty() ? null : LocalTime.parse(closesRaw),
                        days,
                        methodRaw.isEmpty() ? null : Payment.Method.valueOf(methodRaw),
                        rs.getInt(8) != 0);
            }
            byte[] logoBytes = rs.getBytes(18);
            return new WorkspaceSettings(
                    Objects.requireNonNull(rs.getString(1)),
                    Objects.requireNonNull(rs.getString(2)),
                    Objects.requireNonNull(rs.getString(3)),
                    opensRaw.isEmpty() ? null : LocalTime.parse(opensRaw),
                    closesRaw.isEmpty() ? null : LocalTime.parse(closesRaw),
                    days,
                    methodRaw.isEmpty() ? null : Payment.Method.valueOf(methodRaw),
                    rs.getInt(8) != 0,
                    rs.getString(9),
                    rs.getString(10),
                    rs.getString(11),
                    WorkspaceSettings.DateStyle.valueOf(rs.getString(12)),
                    rs.getString(13),
                    rs.getString(14),
                    rs.getString(15),
                    rs.getString(16),
                    rs.getString(17),
                    WorkspaceSettings.GymLogo.of(logoBytes));
        } catch (IllegalArgumentException | DateTimeParseException invalid) {
            throw new IOException("Stored workspace settings contain invalid values.", invalid);
        }
    }

    private static GymData readEntities(Connection conn, int version) throws SQLException {
        List<Trainer> trainers = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, name, phone, specialty, capacity FROM trainers ORDER BY sort_order, rowid")) {
            while (rs.next()) {
                trainers.add(Trainer.restore(
                        UUID.fromString(rs.getString(1)),
                        Objects.requireNonNull(rs.getString(2)),
                        Objects.requireNonNull(rs.getString(3)),
                        Objects.requireNonNull(rs.getString(4)),
                        rs.getInt(5)));
            }
        }
        List<Member> members = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, name, phone, email, joined_on, trainer_id FROM members ORDER BY sort_order, rowid")) {
            while (rs.next()) {
                String trainerId = rs.getString(6);
                members.add(Member.restore(
                        UUID.fromString(rs.getString(1)),
                        Objects.requireNonNull(rs.getString(2)),
                        Objects.requireNonNull(rs.getString(3)),
                        Objects.requireNonNull(rs.getString(4)),
                        LocalDate.parse(rs.getString(5)),
                        trainerId == null ? null : UUID.fromString(trainerId)));
            }
        }
        List<Plan> plans = new ArrayList<>();
        String planSql = version >= 3
                ? "SELECT id, name, term, fee, offered, currency_code FROM plans ORDER BY sort_order, rowid"
                : "SELECT id, name, term, fee, offered FROM plans ORDER BY sort_order, rowid";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(planSql)) {
            while (rs.next()) {
                plans.add(new Plan(
                        UUID.fromString(rs.getString(1)),
                        Objects.requireNonNull(rs.getString(2)),
                        Plan.Term.valueOf(rs.getString(3)),
                        new BigDecimal(rs.getString(4)),
                        rs.getInt(5) != 0,
                        version >= 3 ? rs.getString(6) : WorkspaceSettings.DEFAULT_CURRENCY));
            }
        }
        List<Membership> memberships = new ArrayList<>();
        String membershipSql = "SELECT id, member_id, member_name, plan_id, plan_name, term, fee, start_date, end_date"
                + (version >= 3 ? ", currency_code" : "")
                + (version >= 7 ? ", freeze_windows, cancelled_on" : "")
                + (version >= 9 ? ", discount" : "")
                + " FROM memberships ORDER BY sort_order, rowid";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(membershipSql)) {
            while (rs.next()) {
                memberships.add(new Membership(
                        UUID.fromString(rs.getString(1)),
                        UUID.fromString(rs.getString(2)),
                        Objects.requireNonNull(rs.getString(3)),
                        UUID.fromString(rs.getString(4)),
                        Objects.requireNonNull(rs.getString(5)),
                        Plan.Term.valueOf(rs.getString(6)),
                        new BigDecimal(rs.getString(7)),
                        LocalDate.parse(rs.getString(8)),
                        LocalDate.parse(rs.getString(9)),
                        version >= 3 ? rs.getString(10) : WorkspaceSettings.DEFAULT_CURRENCY,
                        version >= 7 ? decodeHolds(rs.getString(11)) : List.of(),
                        version >= 7 && rs.getString(12) != null ? LocalDate.parse(rs.getString(12)) : null,
                        version >= 9 ? new BigDecimal(rs.getString(13)) : BigDecimal.ZERO));
            }
        }
        List<Payment> payments = new ArrayList<>();
        String paymentSql = version >= 4
                ? "SELECT id, membership_id, member_name, plan_name, amount, paid_on, method, currency_code, receipt_code, "
                        + "receipt_gym_name, receipt_branch, receipt_location, receipt_gym_phone, receipt_gym_email, receipt_tax_id, receipt_footer, receipt_logo_png, "
                        + "receipt_member_code, receipt_member_phone, receipt_member_email, has_receipt_snapshot"
                        + (version >= 8 ? ", adjustment_original_id, adjustment_original_receipt, adjustment_kind, adjustment_reason, adjustment_actor" : "")
                        + " FROM payments ORDER BY sort_order, rowid"
                : (version >= 3
                        ? "SELECT id, membership_id, member_name, plan_name, amount, paid_on, method, currency_code, receipt_code FROM payments ORDER BY sort_order, rowid"
                        : "SELECT id, membership_id, member_name, plan_name, amount, paid_on, method FROM payments ORDER BY sort_order, rowid");
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(paymentSql)) {
            while (rs.next()) {
                ReceiptSnapshot receiptSnapshot = null;
                if (version >= 4 && rs.getInt(21) != 0) {
                    receiptSnapshot = new ReceiptSnapshot(
                            rs.getString(10), rs.getString(11), rs.getString(12),
                            rs.getString(13), rs.getString(14), rs.getString(15),
                            rs.getString(16), rs.getBytes(17),
                            rs.getString(18), rs.getString(19), rs.getString(20));
                }
                payments.add(new Payment(
                        UUID.fromString(rs.getString(1)),
                        UUID.fromString(rs.getString(2)),
                        Objects.requireNonNull(rs.getString(3)),
                        Objects.requireNonNull(rs.getString(4)),
                        new BigDecimal(rs.getString(5)),
                        LocalDate.parse(rs.getString(6)),
                        Payment.Method.valueOf(rs.getString(7)),
                        version >= 3 ? rs.getString(8) : WorkspaceSettings.DEFAULT_CURRENCY,
                        version >= 3 ? rs.getString(9) : "",
                        receiptSnapshot,
                        version >= 8 && rs.getString(22) != null ? new Payment.Adjustment(UUID.fromString(rs.getString(22)),
                                rs.getString(23), Payment.AdjustmentKind.valueOf(rs.getString(24)), rs.getString(25),
                                rs.getString(26)) : null));
            }
        }
        List<Activity> activity = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT event_date, kind, title, detail, record_id FROM activity ORDER BY seq")) {
            while (rs.next()) {
                String recId = rs.getString(5);
                activity.add(new Activity(
                        LocalDate.parse(rs.getString(1)),
                        Activity.Kind.valueOf(rs.getString(2)),
                        Objects.requireNonNull(rs.getString(3)),
                        Objects.requireNonNull(rs.getString(4)),
                        recId == null ? null : UUID.fromString(recId)));
            }
        }
        return new GymData(members, trainers, plans, memberships, payments, activity);
    }

    static void validateDomainIntegrity(GymData data) throws IOException {
        Set<UUID> trainerIds = new HashSet<>();
        for (Trainer t : data.trainers()) {
            if (t.id() == null || !trainerIds.add(t.id())) throw new IOException("Duplicate or missing trainer ID.");
        }
        Set<UUID> memberIds = new HashSet<>();
        for (Member m : data.members()) {
            if (m.id() == null || !memberIds.add(m.id())) throw new IOException("Duplicate or missing member ID.");
            if (m.trainerId() != null && !trainerIds.contains(m.trainerId())) {
                throw new IOException("Member " + m.name() + " references a missing trainer.");
            }
        }
        Set<UUID> membershipIds = new HashSet<>();
        for (Membership s : data.memberships()) {
            if (s.id() == null || !membershipIds.add(s.id())) throw new IOException("Duplicate or missing membership ID.");
            if (s.end().isBefore(s.start()) || s.fee() == null || s.fee().signum() < 0) {
                throw new IOException("Membership " + s.id() + " contains invalid dates or fee.");
            }
        }
        Map<UUID, Payment> paymentIds = new HashMap<>();
        Set<String> receiptCodes = new HashSet<>();
        for (Payment p : data.payments()) {
            if (p.id() == null || p.membershipId() == null || !membershipIds.contains(p.membershipId())) {
                throw new IOException("Payment references a missing subscription.");
            }
            if (paymentIds.putIfAbsent(p.id(), p) != null) {
                throw new IOException("Duplicate payment ID: " + p.id());
            }
            if (!p.receiptCode().isBlank() && !receiptCodes.add(p.receiptCode().toLowerCase(Locale.ROOT))) {
                throw new IOException("Duplicate receipt number: " + p.receiptCode());
            }
        }
        Map<UUID, BigDecimal> reductions = new HashMap<>();
        for (Payment p : data.payments()) {
            if (p.adjustment() == null) continue;
            Payment original = paymentIds.get(p.adjustment().originalId());
            if (original == null || original.adjustment() != null
                    || !p.membershipId().equals(original.membershipId())
                    || !p.currencyCode().equals(original.currencyCode())
                    || !p.adjustment().originalReceipt().equals(original.receiptNumber())
                    || p.paidOn().isBefore(original.paidOn())) {
                throw new IOException("Invalid original receipt on adjustment " + p.receiptNumber() + ".");
            }
            if (reductions.merge(original.id(), p.amount().negate(), BigDecimal::add).compareTo(original.amount()) > 0) {
                throw new IOException("Adjustments exceed the original receipt amount.");
            }
        }
    }

    private static String encodeHolds(List<Membership.Hold> holds) {
        return holds.stream().map(hold -> hold.from() + ":" + hold.through()).collect(Collectors.joining(","));
    }

    static List<Membership.Hold> decodeHolds(String value) {
        if (value.isEmpty()) return List.of();
        return Arrays.stream(value.split(",")).map(window -> {
            String[] dates = window.split(":", -1);
            if (dates.length != 2) throw new IllegalArgumentException("Invalid stored freeze window.");
            return new Membership.Hold(LocalDate.parse(dates[0]), LocalDate.parse(dates[1]));
        }).toList();
    }

    static Map<String, Integer> extractReceiptSequencesFromData(GymData data) {
        Map<String, Integer> marks = new LinkedHashMap<>();
        for (Payment p : data.payments()) {
            String code = p.receiptNumber();
            var m = RECEIPT_SEQ_PATTERN.matcher(code);
            if (m.matches()) {
                try {
                    int seq = Integer.parseInt(m.group(2));
                    if (seq >= 0) {
                        marks.merge(m.group(1).toUpperCase(Locale.ROOT), seq, Math::max);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return marks;
    }

    private static void syncReceiptSequences(Connection conn, GymData data) throws SQLException {
        mergeReceiptSequencesIntoConnection(conn, extractReceiptSequencesFromData(data));
    }

    private static void mergeReceiptSequencesIntoConnection(Connection conn, Map<String, Integer> marks) throws SQLException {
        if (marks == null || marks.isEmpty()) return;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO receipt_sequences(prefix_year, last_seq) VALUES(?, ?) "
                        + "ON CONFLICT(prefix_year) DO UPDATE SET last_seq = MAX(receipt_sequences.last_seq, excluded.last_seq)")) {
            for (var entry : marks.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null || entry.getValue() < 0) continue;
                ps.setString(1, entry.getKey().toUpperCase(Locale.ROOT));
                ps.setInt(2, entry.getValue());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    static Map<String, Integer> readReceiptHighWaterMarks(Path file, String expectedWorkspaceKind) throws IOException {
        return readReceiptHighWaterMarks(file, expectedWorkspaceKind, null);
    }

    static Map<String, Integer> readReceiptHighWaterMarks(Path file, String expectedWorkspaceKind,
                                                          byte[] encryptionKey) throws IOException {
        if (!Files.exists(file)) return Map.of();
        WorkspaceSnapshot snap = readAndVerify(file, expectedWorkspaceKind, encryptionKey);
        if (snap == null) return Map.of();
        Map<String, Integer> marks = new LinkedHashMap<>(extractReceiptSequencesFromData(snap.data()));
        if (snap.schemaVersion() >= 4) {
            try (Connection conn = open(file, true, encryptionKey);
                 Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT prefix_year, last_seq FROM receipt_sequences")) {
                while (rs.next()) {
                    marks.merge(rs.getString(1).toUpperCase(Locale.ROOT), rs.getInt(2), Math::max);
                }
            } catch (SQLException failure) {
                throw new IOException("Could not read receipt sequence state. " + failure.getMessage(), failure);
            }
        }
        return Collections.unmodifiableMap(marks);
    }

    static void mergeReceiptHighWaterMarks(Path file, Map<String, Integer> extraMarks) throws IOException {
        mergeReceiptHighWaterMarks(file, extraMarks, null);
    }

    static void mergeReceiptHighWaterMarks(Path file, Map<String, Integer> extraMarks,
                                           byte[] encryptionKey) throws IOException {
        if (extraMarks == null || extraMarks.isEmpty() || !Files.exists(file)) return;
        try (Connection conn = open(file, false, encryptionKey)) {
            conn.setAutoCommit(false);
            try {
                mergeReceiptSequencesIntoConnection(conn, extraMarks);
                conn.commit();
            } catch (SQLException | RuntimeException failure) {
                rollbackQuietly(conn);
                throw failure;
            }
        } catch (SQLException failure) {
            throw new IOException("Could not preserve receipt sequence high-water marks. " + failure.getMessage(), failure);
        }
    }

    static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >>> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    static final class EncryptedDatabaseException extends IOException {
        EncryptedDatabaseException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    record WorkspaceSnapshot(GymData data, WorkspaceSettings settings, Map<String, String> metadata, int schemaVersion) {}
}
