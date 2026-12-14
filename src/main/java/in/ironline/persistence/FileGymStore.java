package in.ironline.persistence;

import in.ironline.model.GymData;
import in.ironline.model.WorkspaceSettings;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** SQLite-backed workspace store with encrypted Live storage, DPAPI/passphrase key envelopes, safe migration, rolling backups, and verified restore. */
public final class FileGymStore implements GymStore {
    public static final int SCHEMA_VERSION = SqliteDatabase.SCHEMA_VERSION;
    public static final int MAX_AUTO_BACKUPS = 10;
    public static final int MIN_PASSPHRASE_LENGTH = 10;
    private static final DateTimeFormatter BACKUP_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);
    private static final List<String> PROTECTED_NAMES = List.of(
            "demo.db", "gym.db", "demo.ser", "gym.ser",
            "live-key.enc", "live-key-pending.tmp",
            "demo-settings.properties", "live-settings.properties",
            "workspace.txt", "window.properties", "application.lock",
            "demo.db-wal", "demo.db-shm", "demo.db-journal",
            "gym.db-wal", "gym.db-shm", "gym.db-journal"
    );

    public enum KeyUnlockRequirement {
        NONE,
        INITIAL_PASSPHRASE_SETUP,
        PASSPHRASE_REQUIRED,
        RECOVERY_KEY_REQUIRED,
        KEY_ENVELOPE_MISSING,
        CORRUPT_KEY_ENVELOPE
    }

    public static final class WorkspaceKeyRequiredException extends IOException {
        private final KeyUnlockRequirement requirement;

        public WorkspaceKeyRequiredException(KeyUnlockRequirement requirement, String message) {
            super(message);
            this.requirement = requirement;
        }

        public WorkspaceKeyRequiredException(KeyUnlockRequirement requirement, String message, Throwable cause) {
            super(message, cause);
            this.requirement = requirement;
        }

        public KeyUnlockRequirement requirement() {
            return requirement;
        }
    }

    private final Path directory;
    private final boolean demo;
    private final Path dbFile;
    private final Path keyFile;
    private final Path pendingKeyFile;
    private final Path legacyFile;
    private final Path legacyArchiveDir;
    private final Path settingsFile;
    private final Path backupDir;
    private final Path corruptArchiveDir;
    private final Path preEncryptionBackupDir;
    private byte[] unlockedDek;
    private char[] pendingRecoveryKey;

    public FileGymStore(Path directory, boolean demo) {
        this.directory = directory.toAbsolutePath().normalize();
        this.demo = demo;
        this.dbFile = this.directory.resolve(demo ? "demo.db" : "gym.db");
        this.keyFile = this.directory.resolve("live-key.enc");
        this.pendingKeyFile = this.directory.resolve("live-key-pending.tmp");
        this.legacyFile = this.directory.resolve(demo ? "demo.ser" : "gym.ser");
        this.legacyArchiveDir = this.directory.resolve("legacy");
        this.settingsFile = this.directory.resolve(demo ? "demo-settings.properties" : "live-settings.properties");
        this.backupDir = this.directory.resolve("backups").resolve(demo ? "demo" : "live");
        this.corruptArchiveDir = this.backupDir.resolve("preserved-corrupt");
        this.preEncryptionBackupDir = this.backupDir.resolve("pre-encryption");
    }

    public Path databaseFile() { return dbFile; }
    public Path keyEnvelopeFile() { return keyFile; }
    public Path legacyFile() { return legacyFile; }
    public Path legacyArchiveDirectory() { return legacyArchiveDir; }
    public Path settingsFile() { return settingsFile; }
    public Path backupDirectory() { return backupDir; }
    public Path preservedCorruptDirectory() { return corruptArchiveDir; }
    public Path preEncryptionBackupDirectory() { return preEncryptionBackupDir; }
    public String workspaceKind() { return demo ? "demo" : "live"; }
    public boolean isDemo() { return demo; }
    public boolean isEncryptedWorkspace() { return !demo; }

    public synchronized boolean isKeyUnlocked() {
        return demo || (unlockedDek != null && unlockedDek.length == SqliteDatabase.DEK_BYTES);
    }

    public synchronized KeyEnvelope.ProtectionMode protectionMode() throws IOException {
        if (demo || !Files.isRegularFile(keyFile)) return null;
        return KeyEnvelope.load(keyFile, "live").mode();
    }

    public synchronized KeyUnlockRequirement keyUnlockRequirement() {
        if (demo || isKeyUnlocked()) return KeyUnlockRequirement.NONE;
        if (!Files.exists(keyFile)) {
            try {
                if (Files.exists(dbFile) && Files.size(dbFile) >= 16 && !SqliteDatabase.isPlaintextSqliteFile(dbFile)) {
                    return KeyUnlockRequirement.KEY_ENVELOPE_MISSING;
                }
            } catch (IOException ignored) {
                return KeyUnlockRequirement.CORRUPT_KEY_ENVELOPE;
            }
            return WindowsDataProtection.isDpapiAvailable()
                    ? KeyUnlockRequirement.NONE
                    : KeyUnlockRequirement.INITIAL_PASSPHRASE_SETUP;
        }
        try {
            KeyEnvelope envelope = KeyEnvelope.load(keyFile, "live");
            if (envelope.mode() == KeyEnvelope.ProtectionMode.PASSPHRASE_WITH_RECOVERY) {
                return KeyUnlockRequirement.PASSPHRASE_REQUIRED;
            }
            return WindowsDataProtection.isDpapiAvailable()
                    ? KeyUnlockRequirement.NONE
                    : KeyUnlockRequirement.RECOVERY_KEY_REQUIRED;
        } catch (IOException corrupt) {
            return KeyUnlockRequirement.CORRUPT_KEY_ENVELOPE;
        }
    }

    public synchronized void lockWorkspaceKey() {
        clearArray(unlockedDek);
        unlockedDek = null;
        clearChars(pendingRecoveryKey);
        pendingRecoveryKey = null;
    }

    /** Returns and immediately wipes the newly generated Recovery Key shown once after key initialization or rotation. */
    public synchronized char[] consumePendingRecoveryKey() {
        if (pendingRecoveryKey == null) return null;
        char[] copy = Arrays.copyOf(pendingRecoveryKey, pendingRecoveryKey.length);
        clearChars(pendingRecoveryKey);
        pendingRecoveryKey = null;
        return copy;
    }

    /** Initializes a fresh or migrating Live key envelope with a required Workspace Passphrase (macOS/Linux or optional Windows mode). */
    public synchronized char[] setupLiveWithPassphrase(char[] passphrase) throws IOException {
        if (demo) throw new IOException("Demo workspace does not use workspace encryption.");
        validatePassphrase(passphrase);
        if (Files.isRegularFile(keyFile)) {
            unlockWithPassphrase(passphrase);
            return null;
        }
        byte[] dek = KeyEnvelope.generateDek();
        char[] recoveryKey = KeyEnvelope.generateRecoveryKey().toCharArray();
        try {
            KeyEnvelope envelope = KeyEnvelope.createWithPassphraseAndRecovery("live", dek, passphrase, recoveryKey);
            envelope.save(keyFile);
            setUnlockedDek(dek);
            setPendingRecoveryKey(recoveryKey);
            return Arrays.copyOf(recoveryKey, recoveryKey.length);
        } catch (Throwable failure) {
            clearArray(dek);
            throw failure;
        } finally {
            clearChars(recoveryKey);
        }
    }

    public synchronized void unlockWithPassphrase(char[] passphrase) throws IOException {
        if (demo) return;
        if (passphrase == null || passphrase.length == 0) {
            throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.PASSPHRASE_REQUIRED,
                    "Enter the Live workspace passphrase.");
        }
        if (!Files.isRegularFile(keyFile)) {
            throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.KEY_ENVELOPE_MISSING,
                    "Workspace key file (live-key.enc) is missing.");
        }
        KeyEnvelope envelope = loadEnvelopeStrict();
        byte[] dek = null;
        try {
            dek = envelope.unwrapWithPassphrase(passphrase);
        } catch (IOException primaryFailure) {
            dek = tryRecoverFromPendingKey(pending -> pending.unwrapWithPassphrase(passphrase));
            if (dek == null) {
                throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.PASSPHRASE_REQUIRED,
                        primaryFailure.getMessage(), primaryFailure);
            }
        }
        dek = verifyKeyOrRecoverPending(dek, pending -> pending.unwrapWithPassphrase(passphrase),
                KeyUnlockRequirement.PASSPHRASE_REQUIRED);
        setUnlockedDek(dek);
        clearArray(dek);
    }

    public synchronized boolean verifyRecoveryKey(char[] recoveryKey) throws IOException {
        if (demo) return false;
        if (!Files.isRegularFile(keyFile)) return false;
        KeyEnvelope envelope = loadEnvelopeStrict();
        try {
            byte[] dek = envelope.unwrapWithRecoveryKey(recoveryKey);
            clearArray(dek);
            return true;
        } catch (IOException invalid) {
            return false;
        }
    }

    public synchronized void unlockWithRecoveryKey(char[] recoveryKey, char[] replacementPassphrase) throws IOException {
        if (demo) return;
        if (recoveryKey == null || recoveryKey.length == 0) {
            throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.RECOVERY_KEY_REQUIRED,
                    "Enter your GymStack Recovery Key.");
        }
        KeyEnvelope envelope = loadEnvelopeStrict();
        byte[] dek = null;
        try {
            dek = envelope.unwrapWithRecoveryKey(recoveryKey);
        } catch (IOException primaryFailure) {
            dek = tryRecoverFromPendingKey(pending -> pending.unwrapWithRecoveryKey(recoveryKey));
            if (dek == null) throw primaryFailure;
        }
        try {
            dek = verifyKeyOrRecoverPending(dek, pending -> pending.unwrapWithRecoveryKey(recoveryKey),
                    KeyUnlockRequirement.RECOVERY_KEY_REQUIRED);
            envelope = loadEnvelopeStrict();
            if (replacementPassphrase != null && replacementPassphrase.length > 0) {
                validatePassphrase(replacementPassphrase);
                envelope.withPassphrase(dek, replacementPassphrase, recoveryKey).save(keyFile);
            } else if (envelope.mode() == KeyEnvelope.ProtectionMode.DPAPI_WITH_RECOVERY
                    && WindowsDataProtection.isDpapiAvailable()) {
                // Re-wrap DPAPI slot for the current Windows user after cross-machine Recovery Key unlock.
                envelope.withDpapi(dek, recoveryKey).save(keyFile);
            }
            setUnlockedDek(dek);
        } finally {
            clearArray(dek);
        }
    }

    /** Switches protection mode to mandatory Passphrase+Recovery (removing DPAPI bypass slot) and optionally rotates the DB DEK. */
    public synchronized char[] enablePassphraseProtection(char[] newPassphrase, boolean rotateDek) throws IOException {
        if (demo) throw new IOException("Demo workspace does not use encryption.");
        validatePassphrase(newPassphrase);
        byte[] currentDek = ensureLiveDekUnlocked();
        byte[] targetDek = rotateDek ? KeyEnvelope.generateDek() : Arrays.copyOf(currentDek, currentDek.length);
        char[] newRecovery = KeyEnvelope.generateRecoveryKey().toCharArray();
        try {
            KeyEnvelope newEnvelope = KeyEnvelope.createWithPassphraseAndRecovery("live", targetDek, newPassphrase, newRecovery);
            applyKeyTransition(currentDek, targetDek, newEnvelope, rotateDek);
            clearChars(pendingRecoveryKey);
            pendingRecoveryKey = null;
            return Arrays.copyOf(newRecovery, newRecovery.length);
        } finally {
            clearArray(currentDek);
            clearArray(targetDek);
            clearChars(newRecovery);
        }
    }

    /** Switches protection mode to Windows DPAPI+Recovery and optionally rotates the DB DEK. */
    public synchronized char[] switchToDpapiProtection(boolean rotateDek) throws IOException {
        if (demo) throw new IOException("Demo workspace does not use encryption.");
        if (!WindowsDataProtection.isDpapiAvailable()) {
            throw new IOException("Windows Data Protection (DPAPI) is not available on this operating system.");
        }
        byte[] currentDek = ensureLiveDekUnlocked();
        byte[] targetDek = rotateDek ? KeyEnvelope.generateDek() : Arrays.copyOf(currentDek, currentDek.length);
        char[] newRecovery = KeyEnvelope.generateRecoveryKey().toCharArray();
        try {
            KeyEnvelope newEnvelope = KeyEnvelope.createWithDpapiAndRecovery("live", targetDek, newRecovery);
            applyKeyTransition(currentDek, targetDek, newEnvelope, rotateDek);
            clearChars(pendingRecoveryKey);
            pendingRecoveryKey = null;
            return Arrays.copyOf(newRecovery, newRecovery.length);
        } finally {
            clearArray(currentDek);
            clearArray(targetDek);
            clearChars(newRecovery);
        }
    }

    /** Rotates both the 256-bit ChaCha20 database DEK and the 160-bit Recovery Key, preserving a verified backup. */
    public synchronized char[] rotateEncryptionAndRecoveryKey(char[] passphraseIfPassphraseMode) throws IOException {
        if (demo) throw new IOException("Demo workspace does not use encryption.");
        byte[] currentDek = ensureLiveDekUnlocked();
        KeyEnvelope currentEnvelope = loadEnvelopeStrict();
        byte[] newDek = KeyEnvelope.generateDek();
        char[] newRecovery = KeyEnvelope.generateRecoveryKey().toCharArray();
        try {
            KeyEnvelope newEnvelope;
            if (currentEnvelope.mode() == KeyEnvelope.ProtectionMode.PASSPHRASE_WITH_RECOVERY) {
                validatePassphrase(passphraseIfPassphraseMode);
                newEnvelope = KeyEnvelope.createWithPassphraseAndRecovery("live", newDek, passphraseIfPassphraseMode, newRecovery);
            } else {
                newEnvelope = KeyEnvelope.createWithDpapiAndRecovery("live", newDek, newRecovery);
            }
            applyKeyTransition(currentDek, newDek, newEnvelope, true);
            clearChars(pendingRecoveryKey);
            pendingRecoveryKey = null;
            return Arrays.copyOf(newRecovery, newRecovery.length);
        } finally {
            clearArray(currentDek);
            clearArray(newDek);
            clearChars(newRecovery);
        }
    }

    /** Package-private connection opener so OperationsStore shares active DEK lifecycle cleanly without duplicating keys. */
    synchronized java.sql.Connection openDatabase(boolean readOnly) throws IOException, java.sql.SQLException {
        byte[] key = activeKeyOrNull();
        try {
            return SqliteDatabase.open(dbFile, readOnly, key);
        } finally {
            clearArray(key);
        }
    }

    public static String workspaceFingerprint(GymData data, WorkspaceSettings settings, boolean demo) {
        return (demo ? "demo:" : "live:") + SqliteDatabase.contentDigest(data, settings);
    }

    @Override
    public synchronized Map<String, Integer> receiptHighWaterMarks() throws IOException {
        byte[] key = activeKeyIfDbExists();
        try {
            return SqliteDatabase.readReceiptHighWaterMarks(dbFile, workspaceKind(), key);
        } finally {
            clearArray(key);
        }
    }

    public boolean hasLegacyArchive() {
        return Files.isRegularFile(legacyFile)
                || Files.isRegularFile(legacyArchiveDir.resolve(legacyFile.getFileName()));
    }

    @Override
    public synchronized GymData load() throws IOException {
        WorkspaceState state = loadWorkspace();
        return state == null ? null : state.data();
    }

    /** Loads records and business settings together, performing safe v1.6 plaintext->encrypted migration, .ser migration, or schema upgrade when needed. */
    public synchronized WorkspaceState loadWorkspace() throws IOException {
        cleanupStaleTempFiles();
        if (Files.exists(dbFile)) {
            if (!demo && SqliteDatabase.isPlaintextSqliteFile(dbFile)) {
                return migratePlaintextDbToEncrypted();
            }
            byte[] key = activeKeyOrNull();
            try {
                var snapshot = SqliteDatabase.readAndVerify(dbFile, workspaceKind(), key);
                String statusWarning = null;
                if (Files.exists(legacyFile)) {
                    statusWarning = reconcileStrayLegacyFile(snapshot);
                }
                if (snapshot.schemaVersion() < SCHEMA_VERSION) {
                    int priorVersion = snapshot.schemaVersion();
                    writeBackup(BackupEntry.Kind.SAFETY, "safety");
                    SettingsLoadResult imported = readSettingsFallback();
                    SqliteDatabase.upgradeToCurrentSchema(dbFile, demo, imported.settings(), key);
                    snapshot = SqliteDatabase.readAndVerify(dbFile, workspaceKind(), key);
                    if (!demo) archivePlaintextLiveSettingsIfPresent();
                    return new WorkspaceState(snapshot.data(), snapshot.settings(),
                            priorVersion < 2 && imported.unreadableFallback(), statusWarning);
                }
                if (!demo) archivePlaintextLiveSettingsIfPresent();
                return new WorkspaceState(snapshot.data(), snapshot.settings(), false, statusWarning);
            } finally {
                clearArray(key);
            }
        }
        if (Files.exists(legacyFile)) {
            return migrateLegacyArchive();
        }
        return null;
    }

    @Override
    public synchronized void save(GymData data) throws IOException {
        WorkspaceSettings settings = null;
        if (!Files.exists(dbFile)) {
            settings = readSettingsFallback().settings();
        }
        byte[] key = activeKeyOrNull();
        try {
            SqliteDatabase.save(dbFile, data, settings, demo, Map.of(), false, key);
            if (!demo) archivePlaintextLiveSettingsIfPresent();
        } finally {
            clearArray(key);
        }
    }

    @Override
    public synchronized void reset(GymData data) throws IOException {
        byte[] key = activeKeyOrNull();
        try {
            SqliteDatabase.save(dbFile, data, null, demo, Map.of(), demo, key);
            if (!demo) archivePlaintextLiveSettingsIfPresent();
        } finally {
            clearArray(key);
        }
    }

    /** Commits records and settings atomically in SQLite; only Demo syncs a non-secret .properties mirror. */
    public synchronized String saveWithSettings(GymData data, WorkspaceSettings settings) throws IOException {
        byte[] key = activeKeyOrNull();
        try {
            SqliteDatabase.save(dbFile, data, settings, demo, Map.of(), false, key);
            if (!demo) {
                archivePlaintextLiveSettingsIfPresent();
                return null;
            }
            return trySyncSettingsMirror(settings);
        } finally {
            clearArray(key);
        }
    }

    /** Commits settings atomically in SQLite; Live keeps settings strictly inside encrypted gym.db. */
    public synchronized String saveSettings(WorkspaceSettings settings) throws IOException {
        byte[] key = activeKeyOrNull();
        try {
            SqliteDatabase.saveSettingsOnly(dbFile, settings, demo, key);
            if (!demo) {
                archivePlaintextLiveSettingsIfPresent();
                return null;
            }
            return trySyncSettingsMirror(settings);
        } finally {
            clearArray(key);
        }
    }

    /** Ensures at least one automatic backup matches the current workspace content digest (records + settings). */
    public synchronized BackupEntry ensureRollingBackup() throws IOException {
        if (!Files.exists(dbFile)) return null;
        byte[] key = activeKeyOrNull();
        try {
            var snapshot = SqliteDatabase.readAndVerify(dbFile, workspaceKind(), key);
            String currentDigest = snapshot.metadata().get("content_digest");
            List<BackupEntry> existing = listBackups();
            for (BackupEntry entry : existing) {
                if (entry.kind() == BackupEntry.Kind.AUTO && entry.checksum() == BackupEntry.ChecksumStatus.VERIFIED) {
                    try {
                        var latestAuto = SqliteDatabase.readAndVerify(entry.file(), workspaceKind(), key);
                        if (Objects.equals(currentDigest, latestAuto.metadata().get("content_digest"))
                                && Objects.equals(snapshot.metadata().get("operations_revision"), latestAuto.metadata().get("operations_revision"))) {
                            return entry;
                        }
                    } catch (IOException ignored) {
                        // Replace unreadable automatic snapshot cleanly with a fresh verified one.
                    }
                    break;
                }
            }
            BackupEntry created = writeBackup(BackupEntry.Kind.AUTO, "auto");
            pruneAutoBackups();
            return created;
        } finally {
            clearArray(key);
        }
    }

    public synchronized BackupEntry createBackup(BackupEntry.Kind kind) throws IOException {
        Objects.requireNonNull(kind);
        if (!Files.exists(dbFile)) {
            throw new IOException("No workspace database exists yet to back up.");
        }
        byte[] key = activeKeyOrNull();
        try {
            SqliteDatabase.readAndVerify(dbFile, workspaceKind(), key);
            String prefix = switch (kind) {
                case AUTO -> "auto";
                case MANUAL -> "manual";
                case SAFETY -> "safety";
            };
            BackupEntry created = writeBackup(kind, prefix);
            if (kind == BackupEntry.Kind.AUTO) pruneAutoBackups();
            return created;
        } finally {
            clearArray(key);
        }
    }

    /** Exports a verified standalone backup plus sibling .sha256 (and encrypted .key.enc sidecar for Live portability). */
    public synchronized BackupEntry exportBackupCopy(Path destination) throws IOException {
        return exportBackupCopy(destination, null);
    }

    /** Exports a verified standalone backup; optional exportPassphrase creates a portable passphrase-wrapped key sidecar. */
    public synchronized BackupEntry exportBackupCopy(Path destination, char[] exportPassphrase) throws IOException {
        if (!Files.exists(dbFile)) {
            throw new IOException("No workspace database exists yet to export.");
        }
        Path target = validateExportDestination(destination);
        Path shaTarget = target.resolveSibling(target.getFileName() + ".sha256");
        Path keyTarget = target.resolveSibling(target.getFileName() + ".key.enc");
        Files.createDirectories(target.getParent());
        byte[] sourceKey = activeKeyOrNull();
        byte[] exportKey = sourceKey;
        KeyEnvelope exportEnvelope = null;
        if (!demo && exportPassphrase != null && exportPassphrase.length > 0) {
            validatePassphrase(exportPassphrase);
            exportKey = KeyEnvelope.generateDek();
            char[] backupRecovery = KeyEnvelope.generateRecoveryKey().toCharArray();
            try {
                exportEnvelope = KeyEnvelope.createWithPassphraseAndRecovery("live", exportKey, exportPassphrase, backupRecovery);
            } finally {
                clearChars(backupRecovery);
            }
        }
        try {
            SqliteDatabase.readAndVerify(dbFile, workspaceKind(), sourceKey);

            Path staged = Files.createTempFile(target.getParent(), "gymstack-export-", ".tmp");
            Path stagedSha = target.resolveSibling(staged.getFileName() + ".sha256");
            try {
                SqliteDatabase.vacuumInto(dbFile, sourceKey, staged, exportKey);
                SqliteDatabase.readAndVerify(staged, workspaceKind(), exportKey);
                String hash = sha256Hex(staged);
                Files.writeString(stagedSha, hash + "  " + target.getFileName() + System.lineSeparator(), StandardCharsets.UTF_8);
                Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                Files.move(stagedSha, shaTarget, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                if (!demo) {
                    if (exportEnvelope != null) {
                        exportEnvelope.save(keyTarget);
                    } else if (Files.isRegularFile(keyFile)) {
                        KeyEnvelope.load(keyFile, "live").save(keyTarget);
                    }
                    SqliteDatabase.restrictOwnerOnly(keyTarget);
                }
                SqliteDatabase.restrictOwnerOnly(target);
                SqliteDatabase.restrictOwnerOnly(shaTarget);
                return new BackupEntry(target, BackupEntry.Kind.MANUAL, Files.getLastModifiedTime(target).toInstant(),
                        Files.size(target), BackupEntry.ChecksumStatus.VERIFIED);
            } finally {
                Files.deleteIfExists(staged);
                Files.deleteIfExists(stagedSha);
            }
        } finally {
            if (exportKey != sourceKey) clearArray(exportKey);
            clearArray(sourceKey);
        }
    }

    public synchronized List<BackupEntry> listBackups() throws IOException {
        if (!Files.isDirectory(backupDir)) return List.of();
        List<BackupEntry> entries = new ArrayList<>();
        try (var stream = Files.list(backupDir)) {
            for (Path candidate : stream.toList()) {
                String name = candidate.getFileName().toString();
                if (!Files.isRegularFile(candidate) || !name.endsWith(".db")) continue;
                BackupEntry.Kind kind = classify(name);
                Instant modified = Files.getLastModifiedTime(candidate).toInstant();
                long size = Files.size(candidate);
                BackupEntry.ChecksumStatus status = checkSidecar(candidate);
                entries.add(new BackupEntry(candidate, kind, modified, size, status));
            }
        }
        entries.sort(Comparator.comparing(BackupEntry::createdAt)
                .thenComparing(e -> e.file().getFileName().toString()).reversed());
        return List.copyOf(entries);
    }

    public synchronized WorkspaceState validateBackup(Path source) throws IOException {
        return validateBackup(source, null);
    }

    public synchronized WorkspaceState validateBackup(Path source, char[] backupCredential) throws IOException {
        Path file = source.toAbsolutePath().normalize();
        if (!Files.isRegularFile(file) || Files.size(file) == 0) {
            throw new IOException("Selected backup file is empty or does not exist.");
        }
        BackupEntry.ChecksumStatus checksum = checkSidecar(file);
        if (checksum == BackupEntry.ChecksumStatus.MISMATCH) {
            throw new IOException("Backup verification failed: SHA-256 checksum does not match " + file.getFileName() + ".");
        }
        byte[] key = resolveBackupReadKey(file, backupCredential);
        try {
            var snapshot = SqliteDatabase.readAndVerify(file, workspaceKind(), key);
            return new WorkspaceState(snapshot.data(), snapshot.settings(), false);
        } finally {
            clearArray(key);
        }
    }

    /** Restores a verified backup atomically, strictly preserving valid active DBs via mandatory safety backups,
     *  supporting both encrypted and legacy unencrypted backups, and preserving corrupt DBs before recovery. */
    public synchronized WorkspaceState restoreBackup(Path source) throws IOException {
        return restoreBackup(source, null);
    }

    public synchronized WorkspaceState restoreBackup(Path source, char[] backupCredential) throws IOException {
        validateBackup(source, backupCredential);
        Files.createDirectories(directory);
        SqliteDatabase.restrictOwnerOnly(directory);
        Path normalizedSource = source.toAbsolutePath().normalize();
        byte[] targetKey = activeKeyOrNull();
        byte[] backupKey = resolveBackupReadKey(normalizedSource, backupCredential);
        Path staged = Files.createTempFile(directory, (demo ? "demo" : "gym") + "-restore-", ".tmp");
        Path stagedTarget = Files.createTempFile(directory, (demo ? "demo" : "gym") + "-restore-enc-", ".tmp");
        try {
            Files.copy(normalizedSource, staged, StandardCopyOption.REPLACE_EXISTING);
            var stagedSnap = SqliteDatabase.readAndVerify(staged, workspaceKind(), backupKey);
            if (stagedSnap.schemaVersion() < SCHEMA_VERSION) {
                SettingsLoadResult imported = readSettingsFallback();
                SqliteDatabase.upgradeToCurrentSchema(staged, demo, imported.settings(), backupKey);
                stagedSnap = SqliteDatabase.readAndVerify(staged, workspaceKind(), backupKey);
            }

            Path readyToInstall = staged;
            if (!demo) {
                if (backupKey == null) {
                    // Legacy pre-encryption backup restored into v1.7+ Live workspace: convert to encrypted DB.
                    SqliteDatabase.vacuumInto(staged, null, stagedTarget, targetKey);
                    SqliteDatabase.readAndVerify(stagedTarget, workspaceKind(), targetKey);
                    readyToInstall = stagedTarget;
                } else if (!Arrays.equals(backupKey, targetKey)) {
                    // Encrypted backup from another machine or pre-rotation key: rekey cleanly to active DEK.
                    SqliteDatabase.rekeyDatabase(staged, backupKey, targetKey);
                    SqliteDatabase.readAndVerify(staged, workspaceKind(), targetKey);
                }
            }

            boolean currentValid = false;
            Map<String, Integer> preservedSequences = Map.of();
            if (Files.exists(dbFile)) {
                boolean currentPlain = !demo && SqliteDatabase.isPlaintextSqliteFile(dbFile);
                byte[] inspectKey = currentPlain ? null : targetKey;
                try {
                    SqliteDatabase.readAndVerify(dbFile, workspaceKind(), inspectKey);
                    currentValid = true;
                    preservedSequences = SqliteDatabase.readReceiptHighWaterMarks(dbFile, workspaceKind(), inspectKey);
                } catch (IOException corruptOrMismatch) {
                    currentValid = false;
                }
                if (currentValid) {
                    // Valid active DB: safety backup MUST succeed or restore aborts without modifying dbFile.
                    try {
                        writeBackupWithKey(BackupEntry.Kind.SAFETY, "safety", inspectKey);
                    } catch (IOException safetyFailure) {
                        throw new IOException("Could not create a safety backup before restoring; active database was left untouched. "
                                + safetyFailure.getMessage(), safetyFailure);
                    }
                } else {
                    // Stage a verified copy in preserved-corrupt/ while keeping dbFile on disk until atomic swap succeeds.
                    preserveCorruptDatabase(dbFile);
                }
            }
            SqliteDatabase.mergeReceiptHighWaterMarks(readyToInstall, preservedSequences, targetKey);

            try {
                Files.move(readyToInstall, dbFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(readyToInstall, dbFile, StandardCopyOption.REPLACE_EXISTING);
            }
            SqliteDatabase.restrictOwnerOnly(dbFile);
            var restoredSnap = SqliteDatabase.readAndVerify(dbFile, workspaceKind(), targetKey);
            String mirrorWarning;
            if (!demo) {
                archivePlaintextLiveSettingsIfPresent();
                mirrorWarning = null;
            } else {
                mirrorWarning = trySyncSettingsMirror(restoredSnap.settings());
            }
            return new WorkspaceState(restoredSnap.data(), restoredSnap.settings(), false, mirrorWarning);
        } finally {
            clearArray(targetKey);
            clearArray(backupKey);
            Files.deleteIfExists(staged);
            Files.deleteIfExists(stagedTarget);
        }
    }

    public static AutoCloseable lockDirectory(Path directory) throws IOException {
        Files.createDirectories(directory);
        FileChannel channel = FileChannel.open(directory.resolve("application.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock lock = channel.tryLock();
            if (lock == null) throw new IOException("GymStack is already using this data folder.");
            return () -> {
                try (channel; lock) {
                    // Releasing the OS lock allows another GymStack window to open the data.
                }
            };
        } catch (IOException | OverlappingFileLockException failure) {
            channel.close();
            throw new IOException("Close any other GymStack window using this data folder and try again.", failure);
        }
    }

    private WorkspaceState migrateLegacyArchive() throws IOException {
        GymData legacyData = LegacySerializer.read(legacyFile);
        if (legacyData == null) return null;
        SqliteDatabase.validateDomainIntegrity(legacyData);

        byte[] key = activeKeyOrNull();
        SettingsLoadResult settingsLoad = readSettingsFallback();
        String legacyHash = sha256Hex(legacyFile);
        Files.createDirectories(directory);
        Path staged = Files.createTempFile(directory, (demo ? "demo" : "gym") + "-migrating-", ".tmp");
        try {
            Map<String, String> meta = new LinkedHashMap<>();
            meta.put("created_at", Instant.now().toString());
            meta.put("migrated_from_legacy", legacyFile.getFileName().toString());
            meta.put("legacy_sha256", legacyHash);
            meta.put("migrated_at", Instant.now().toString());
            SqliteDatabase.stageCopyVerified(legacyData, settingsLoad.settings(), demo, staged, meta, key);

            if (Files.exists(dbFile)) {
                throw new IOException("Target database appeared concurrently during legacy migration.");
            }
            Files.move(staged, dbFile, StandardCopyOption.ATOMIC_MOVE);
            SqliteDatabase.restrictOwnerOnly(dbFile);

            // Preserve original pre-encryption .ser cleanly in legacy/ without deleting user's historical records.
            archiveLegacyFile(legacyHash, legacyFile.getFileName().toString());
            if (!demo) archivePlaintextLiveSettingsIfPresent();

            var verified = SqliteDatabase.readAndVerify(dbFile, workspaceKind(), key);
            return new WorkspaceState(verified.data(), verified.settings(), settingsLoad.unreadableFallback(), null);
        } finally {
            clearArray(key);
            Files.deleteIfExists(staged);
        }
    }

    /** Crash-safe upgrade from unencrypted v1.x-v1.6.0 Live SQLite DB into ChaCha20 encrypted gym.db. */
    private WorkspaceState migratePlaintextDbToEncrypted() throws IOException {
        SqliteDatabase.restrictOwnerOnly(directory);
        var plainSnap = SqliteDatabase.readAndVerify(dbFile, "live", null);
        if (plainSnap == null) return null;
        byte[] key = activeKeyOrNull();
        try {
            // Step 1: Preserve verified pre-encryption snapshot outside main dbFile before touching dbFile.
            preservePreEncryptionDatabase(dbFile);
            SettingsLoadResult imported = readSettingsFallback();

            // Step 2: Vacuum plaintext DB into a verified encrypted ChaCha20 temporary database.
            Path staged = Files.createTempFile(directory, "gym-encrypting-", ".tmp");
            try {
                SqliteDatabase.vacuumInto(dbFile, null, staged, key);
                var encSnap = SqliteDatabase.readAndVerify(staged, "live", key);
                if (encSnap.schemaVersion() < SCHEMA_VERSION) {
                    writeBackupFromSource(staged, BackupEntry.Kind.SAFETY, "safety", key);
                    SqliteDatabase.upgradeToCurrentSchema(staged, false, imported.settings(), key);
                    encSnap = SqliteDatabase.readAndVerify(staged, "live", key);
                }
                if (!SqliteDatabase.equivalent(plainSnap.data(), encSnap.data())) {
                    throw new IOException("Encrypted database verification failed: record comparison mismatch.");
                }
                if (SqliteDatabase.isPlaintextSqliteFile(staged)) {
                    throw new IOException("Encrypted database verification failed: plaintext header remained.");
                }
                // Step 3: Atomically swap verified encrypted DB over dbFile.
                try {
                    Files.move(staged, dbFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(staged, dbFile, StandardCopyOption.REPLACE_EXISTING);
                }
                SqliteDatabase.restrictOwnerOnly(dbFile);
            } finally {
                Files.deleteIfExists(staged);
            }

            // Step 4: Eliminate live plaintext settings mirror after archiving pre-upgrade copy safely.
            archivePlaintextLiveSettingsIfPresent();

            var finalSnap = SqliteDatabase.readAndVerify(dbFile, "live", key);
            String warning = null;
            if (Files.exists(legacyFile)) {
                warning = reconcileStrayLegacyFile(finalSnap);
            }
            return new WorkspaceState(finalSnap.data(), finalSnap.settings(),
                    plainSnap.schemaVersion() < 2 && imported.unreadableFallback(), warning);
        } finally {
            clearArray(key);
        }
    }

    private String reconcileStrayLegacyFile(SqliteDatabase.WorkspaceSnapshot snapshot) throws IOException {
        String recordedHash = snapshot.metadata().get("legacy_sha256");
        String currentHash = sha256Hex(legacyFile);
        if (recordedHash != null && recordedHash.equalsIgnoreCase(currentHash)) {
            archiveLegacyFile(currentHash, legacyFile.getFileName().toString());
            return null;
        }
        GymData strayData;
        try {
            strayData = LegacySerializer.read(legacyFile);
        } catch (IOException unreadable) {
            throw new IOException("Detected an unexpected or unreadable legacy file (" + legacyFile.getFileName()
                    + ") alongside " + dbFile.getFileName() + ". Both files have been preserved untouched in "
                    + directory + ". " + unreadable.getMessage(), unreadable);
        }
        if (strayData != null && SqliteDatabase.equivalent(strayData, snapshot.data())) {
            archiveLegacyFile(currentHash, legacyFile.getFileName().toString());
            return null;
        }
        if (demo || (isEmptyWorkspace(strayData) && !isEmptyWorkspace(snapshot.data()))) {
            String stem = legacyFile.getFileName().toString().replace(".ser", "");
            String uniqueName = stem + "-downgrade-" + BACKUP_STAMP.format(Instant.now()) + ".ser";
            archiveLegacyFile(currentHash, uniqueName);
            return "An earlier GymStack version wrote " + legacyFile.getFileName()
                    + "; it was moved safely to legacy/" + uniqueName + " while keeping your database.";
        }
        throw new IOException("Detected an unexpected or modified legacy file (" + legacyFile.getFileName()
                + ") alongside " + dbFile.getFileName()
                + ". An older version of GymStack may have written records here. Both files have been preserved untouched in "
                + directory + ".");
    }

    private static boolean isEmptyWorkspace(GymData data) {
        return data == null || (data.members().isEmpty() && data.trainers().isEmpty()
                && data.plans().isEmpty() && data.memberships().isEmpty()
                && data.payments().isEmpty() && data.activity().isEmpty());
    }

    private void archiveLegacyFile(String hash, String preferredName) throws IOException {
        Files.createDirectories(legacyArchiveDir);
        Path dest = legacyArchiveDir.resolve(preferredName);
        if (Files.exists(dest)) {
            if (sha256Hex(dest).equalsIgnoreCase(hash)) {
                // Exact identical archive copy already stored safely in legacy/; remove duplicate top-level pointer.
                Files.deleteIfExists(legacyFile);
                return;
            }
            String stem = preferredName.replace(".ser", "");
            dest = legacyArchiveDir.resolve(stem + "-" + BACKUP_STAMP.format(Instant.now()) + ".ser");
        }
        Path shaDest = dest.resolveSibling(dest.getFileName() + ".sha256");
        Path stagedSha = Files.createTempFile(legacyArchiveDir, "legacy-sha-", ".tmp");
        try {
            Files.writeString(stagedSha, hash + "  " + dest.getFileName() + System.lineSeparator(), StandardCharsets.UTF_8);
            try {
                Files.move(stagedSha, shaDest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(stagedSha, shaDest, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(stagedSha);
        }
        try {
            Files.move(legacyFile, dest, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(legacyFile, dest);
        }
    }

    private void preserveCorruptDatabase(Path corruptDb) throws IOException {
        Files.createDirectories(corruptArchiveDir);
        SqliteDatabase.restrictOwnerOnly(corruptArchiveDir);
        long sourceSize = Files.size(corruptDb);
        String hash = sourceSize > 0 ? sha256Hex(corruptDb) : null;
        if (hash != null) {
            try (var existing = Files.list(corruptArchiveDir)) {
                for (Path p : existing.toList()) {
                    if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(".db")
                            && sha256Hex(p).equalsIgnoreCase(hash)) {
                        return;
                    }
                }
            }
        }
        String stamp = BACKUP_STAMP.format(Instant.now());
        String baseName = (demo ? "demo" : "gym") + "-corrupt-" + stamp + ".db";
        Path preserved = corruptArchiveDir.resolve(baseName);
        Path shaTarget = preserved.resolveSibling(baseName + ".sha256");
        Path stagedCopy = Files.createTempFile(corruptArchiveDir, (demo ? "demo" : "gym") + "-corrupt-", ".tmp");
        Path stagedSha = corruptArchiveDir.resolve(stagedCopy.getFileName() + ".sha256");
        try {
            Files.copy(corruptDb, stagedCopy, StandardCopyOption.REPLACE_EXISTING);
            if (Files.size(stagedCopy) != sourceSize) {
                throw new IOException("Preserved corrupt database copy size mismatch.");
            }
            if (hash != null) {
                String copiedHash = sha256Hex(stagedCopy);
                if (!copiedHash.equalsIgnoreCase(hash)) {
                    throw new IOException("Preserved corrupt database checksum mismatch.");
                }
                Files.writeString(stagedSha, hash + "  " + baseName + System.lineSeparator(), StandardCharsets.UTF_8);
                try {
                    Files.move(stagedSha, shaTarget, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(stagedSha, shaTarget, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            try {
                Files.move(stagedCopy, preserved, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(stagedCopy, preserved, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(stagedCopy);
            Files.deleteIfExists(stagedSha);
        }
    }

    private Path validateExportDestination(Path destination) throws IOException {
        if (destination == null) throw new IOException("Choose a valid backup file destination.");
        Path target = destination.toAbsolutePath().normalize();
        if (Files.isDirectory(target)) {
            throw new IOException("Export destination must be a file path, not a directory.");
        }
        Path parent = target.getParent();
        if (parent == null) throw new IOException("Backup export path has no parent directory.");

        Path realDir = realPathOrNormalized(directory);
        Path realParent = resolveRealWithMissingLeaf(parent);
        if (Files.isSymbolicLink(target)) {
            Path linkTarget = realParent.resolve(Files.readSymbolicLink(target)).normalize();
            Path resolvedLink = realPathOrNormalized(linkTarget);
            if (startsWithNormalized(resolvedLink, realDir) || startsWithNormalized(linkTarget, realDir)) {
                throw new IOException("Export destination symlink targets GymStack's managed data folder.");
            }
        }
        Path realTarget = Files.exists(target)
                ? target.toRealPath()
                : realParent.resolve(target.getFileName());
        Path realSha = realParent.resolve(target.getFileName() + ".sha256");

        // Block exporting directly into the managed root workspace directory or into internal backup/legacy vaults.
        if (samePath(realParent, realDir)
                || startsWithNormalized(realTarget, realPathOrNormalized(directory.resolve("backups")))
                || startsWithNormalized(realTarget, realPathOrNormalized(legacyArchiveDir))) {
            throw new IOException("Choose an export folder outside GymStack's internal data and backup directories.");
        }

        // Also block symlink aliases or file-identity matches pointing at any protected workspace artifact.
        List<Path> protectedPaths = new ArrayList<>();
        for (String name : PROTECTED_NAMES) {
            Path p = directory.resolve(name);
            protectedPaths.add(p);
            protectedPaths.add(p.resolveSibling(name + ".sha256"));
        }
        for (Path candidate : new Path[]{realTarget, realSha, target, target.resolveSibling(target.getFileName() + ".sha256")}) {
            for (Path protectedPath : protectedPaths) {
                Path realProtected = realPathOrNormalized(protectedPath);
                if (samePath(candidate, realProtected) || samePath(candidate, protectedPath)) {
                    throw new IOException("Export destination cannot overwrite protected workspace file " + protectedPath.getFileName() + ".");
                }
                if (Files.exists(protectedPath) && Files.exists(candidate) && Files.isSameFile(candidate, protectedPath)) {
                    throw new IOException("Export destination resolves to protected workspace file " + protectedPath.getFileName() + ".");
                }
            }
        }
        return target;
    }

    private static Path resolveRealWithMissingLeaf(Path path) throws IOException {
        Path norm = path.toAbsolutePath().normalize();
        Deque<Path> missingParts = new ArrayDeque<>();
        Path probe = norm;
        while (probe != null && !Files.exists(probe)) {
            missingParts.addFirst(probe.getFileName());
            probe = probe.getParent();
        }
        Path resolved = probe != null ? probe.toRealPath() : norm;
        for (Path part : missingParts) {
            if (part != null) resolved = resolved.resolve(part);
        }
        return resolved.normalize();
    }

    private static Path realPathOrNormalized(Path path) {
        try {
            return Files.exists(path) ? path.toRealPath().normalize() : resolveRealWithMissingLeaf(path);
        } catch (IOException ignored) {
            return path.toAbsolutePath().normalize();
        }
    }

    private static boolean samePath(Path a, Path b) {
        boolean ignoreCase = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
        String sa = a.toAbsolutePath().normalize().toString();
        String sb = b.toAbsolutePath().normalize().toString();
        return ignoreCase ? sa.equalsIgnoreCase(sb) : sa.equals(sb);
    }

    private static boolean startsWithNormalized(Path child, Path ancestor) {
        boolean ignoreCase = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
        if (!ignoreCase) return child.normalize().startsWith(ancestor.normalize());
        String c = child.toAbsolutePath().normalize().toString().toLowerCase(Locale.ROOT);
        String a = ancestor.toAbsolutePath().normalize().toString().toLowerCase(Locale.ROOT);
        return c.equals(a) || c.startsWith(a + java.io.File.separator);
    }

    private String trySyncSettingsMirror(WorkspaceSettings settings) {
        if (settings == null) return null;
        try {
            settings.save(settingsFile);
            SqliteDatabase.restrictOwnerOnly(settingsFile);
            return null;
        } catch (IOException failure) {
            return "Saved in database, but could not update " + settingsFile.getFileName()
                    + ": " + failure.getMessage();
        }
    }

    private SettingsLoadResult readSettingsFallback() {
        WorkspaceSettings defaults = WorkspaceSettings.defaults(demo);
        try {
            return new SettingsLoadResult(WorkspaceSettings.load(settingsFile, defaults), false);
        } catch (IOException unreadable) {
            return new SettingsLoadResult(defaults, true);
        }
    }

    private BackupEntry writeBackup(BackupEntry.Kind kind, String prefix) throws IOException {
        byte[] key = activeKeyOrNull();
        try {
            return writeBackupWithKey(kind, prefix, key);
        } finally {
            clearArray(key);
        }
    }

    private BackupEntry writeBackupWithKey(BackupEntry.Kind kind, String prefix, byte[] sourceAndDestKey) throws IOException {
        return writeBackupFromSource(dbFile, kind, prefix, sourceAndDestKey);
    }

    private BackupEntry writeBackupFromSource(Path sourceDb, BackupEntry.Kind kind, String prefix,
                                              byte[] sourceAndDestKey) throws IOException {
        Files.createDirectories(backupDir);
        SqliteDatabase.restrictOwnerOnly(backupDir);
        String name = prefix + "-" + BACKUP_STAMP.format(Instant.now()) + ".db";
        Path target = backupDir.resolve(name);
        Path shaTarget = backupDir.resolve(name + ".sha256");
        Path staged = Files.createTempFile(backupDir, "backup-", ".tmp");
        Path stagedSha = backupDir.resolve(staged.getFileName() + ".sha256");
        try {
            SqliteDatabase.vacuumInto(sourceDb, sourceAndDestKey, staged, sourceAndDestKey);
            SqliteDatabase.readAndVerify(staged, workspaceKind(), sourceAndDestKey);
            String hash = sha256Hex(staged);
            Files.writeString(stagedSha, hash + "  " + name + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            Files.move(stagedSha, shaTarget, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            SqliteDatabase.restrictOwnerOnly(target);
            SqliteDatabase.restrictOwnerOnly(shaTarget);
            return new BackupEntry(target, kind, Files.getLastModifiedTime(target).toInstant(),
                    Files.size(target), BackupEntry.ChecksumStatus.VERIFIED);
        } finally {
            Files.deleteIfExists(staged);
            Files.deleteIfExists(stagedSha);
        }
    }

    private void pruneAutoBackups() throws IOException {
        List<BackupEntry> autos = listBackups().stream()
                .filter(entry -> entry.kind() == BackupEntry.Kind.AUTO)
                .toList();
        for (int i = MAX_AUTO_BACKUPS; i < autos.size(); i++) {
            Path old = autos.get(i).file();
            Files.deleteIfExists(old);
            Files.deleteIfExists(old.resolveSibling(old.getFileName() + ".sha256"));
        }
    }

    private void cleanupStaleTempFiles() {
        try {
            if (Files.isDirectory(directory)) {
                try (var stream = Files.list(directory)) {
                    for (Path p : stream.toList()) {
                        String name = p.getFileName().toString();
                        if ((name.startsWith("demo-migrating-") || name.startsWith("gym-migrating-")
                                || name.startsWith("gym-encrypting-")
                                || name.startsWith("gymdb-") || name.contains("-restore-")
                                || name.startsWith("live-key-") || name.startsWith("gym-rekey-")
                                || name.startsWith("settings-") || name.startsWith("workspace-")
                                || name.startsWith("window-")) && name.endsWith(".tmp")) {
                            Files.deleteIfExists(p);
                        }
                    }
                }
            }
            if (Files.isDirectory(backupDir)) {
                try (var stream = Files.list(backupDir)) {
                    for (Path p : stream.toList()) {
                        String name = p.getFileName().toString();
                        if (name.startsWith("backup-") && (name.endsWith(".tmp") || name.endsWith(".tmp.sha256"))) {
                            Files.deleteIfExists(p);
                        }
                    }
                }
            }
            if (Files.isDirectory(corruptArchiveDir)) {
                try (var stream = Files.list(corruptArchiveDir)) {
                    for (Path p : stream.toList()) {
                        String name = p.getFileName().toString();
                        if (name.endsWith(".tmp") || name.endsWith(".tmp.sha256")) {
                            Files.deleteIfExists(p);
                        }
                    }
                }
            }
            if (Files.isDirectory(legacyArchiveDir)) {
                try (var stream = Files.list(legacyArchiveDir)) {
                    for (Path p : stream.toList()) {
                        String name = p.getFileName().toString();
                        if (name.startsWith("legacy-sha-") && name.endsWith(".tmp")) {
                            Files.deleteIfExists(p);
                        }
                    }
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static BackupEntry.Kind classify(String fileName) {
        if (fileName.startsWith("manual-")) return BackupEntry.Kind.MANUAL;
        if (fileName.startsWith("safety-")) return BackupEntry.Kind.SAFETY;
        return BackupEntry.Kind.AUTO;
    }

    private static BackupEntry.ChecksumStatus checkSidecar(Path file) {
        Path sidecar = file.resolveSibling(file.getFileName() + ".sha256");
        if (!Files.isRegularFile(sidecar)) return BackupEntry.ChecksumStatus.MISSING;
        try {
            String raw = Files.readString(sidecar, StandardCharsets.UTF_8).trim();
            if (raw.isEmpty()) return BackupEntry.ChecksumStatus.MISMATCH;
            String expected = raw.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
            String actual = sha256Hex(file).toLowerCase(Locale.ROOT);
            return expected.equals(actual) ? BackupEntry.ChecksumStatus.VERIFIED : BackupEntry.ChecksumStatus.MISMATCH;
        } catch (IOException failure) {
            return BackupEntry.ChecksumStatus.MISMATCH;
        }
    }

    static String sha256Hex(Path file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[16384];
            try (InputStream in = Files.newInputStream(file)) {
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    if (read > 0) md.update(buffer, 0, read);
                }
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException unreachable) {
            throw new IllegalStateException(unreachable);
        }
    }

    private byte[] activeKeyIfDbExists() throws IOException {
        if (demo) return null;
        if (Files.exists(dbFile) && SqliteDatabase.isPlaintextSqliteFile(dbFile)) {
            return null;
        }
        return activeKeyOrNull();
    }

    private byte[] activeKeyOrNull() throws IOException {
        if (demo) return null;
        return ensureLiveDekUnlocked();
    }

    private byte[] ensureLiveDekUnlocked() throws IOException {
        if (unlockedDek != null && unlockedDek.length == SqliteDatabase.DEK_BYTES) {
            return Arrays.copyOf(unlockedDek, unlockedDek.length);
        }
        if (!Files.exists(keyFile)) {
            if (Files.exists(dbFile) && Files.size(dbFile) >= 16 && !SqliteDatabase.isPlaintextSqliteFile(dbFile)) {
                throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.KEY_ENVELOPE_MISSING,
                        "Encrypted Live database exists, but live-key.enc is missing. "
                                + "Restore live-key.enc or restore a portable encrypted backup with its Recovery Key.");
            }
            if (!WindowsDataProtection.isDpapiAvailable()) {
                throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.INITIAL_PASSPHRASE_SETUP,
                        "Set a Live workspace passphrase to initialize database encryption on this system.");
            }
            byte[] dek = KeyEnvelope.generateDek();
            char[] recovery = KeyEnvelope.generateRecoveryKey().toCharArray();
            try {
                KeyEnvelope envelope = KeyEnvelope.createWithDpapiAndRecovery("live", dek, recovery);
                envelope.save(keyFile);
                setUnlockedDek(dek);
                setPendingRecoveryKey(recovery);
                return Arrays.copyOf(dek, dek.length);
            } finally {
                clearArray(dek);
                clearChars(recovery);
            }
        }

        KeyEnvelope envelope = loadEnvelopeStrict();
        if (envelope.mode() == KeyEnvelope.ProtectionMode.PASSPHRASE_WITH_RECOVERY) {
            throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.PASSPHRASE_REQUIRED,
                    "Enter the Live workspace passphrase to unlock encrypted storage.");
        }
        if (!WindowsDataProtection.isDpapiAvailable()) {
            throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.RECOVERY_KEY_REQUIRED,
                    "This encrypted Live workspace uses Windows DPAPI protection, which is unavailable on this OS. "
                            + "Unlock with your Recovery Key and set a workspace passphrase.");
        }
        byte[] dek;
        try {
            dek = envelope.unwrapWithDpapi();
        } catch (IOException dpapiFailure) {
            throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.RECOVERY_KEY_REQUIRED,
                    "Windows could not automatically unwrap the Live key (for example, after moving to another PC or user account). "
                            + "Unlock using your Recovery Key.",
                    dpapiFailure);
        }
        dek = verifyKeyOrRecoverPending(dek, KeyEnvelope::unwrapWithDpapi,
                KeyUnlockRequirement.RECOVERY_KEY_REQUIRED);
        setUnlockedDek(dek);
        return dek;
    }

    private KeyEnvelope loadEnvelopeStrict() throws IOException {
        try {
            return KeyEnvelope.load(keyFile, "live");
        } catch (IOException failure) {
            throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.CORRUPT_KEY_ENVELOPE,
                    "Could not read workspace encryption envelope (live-key.enc). " + failure.getMessage(), failure);
        }
    }

    private void verifyKeyAgainstExistingDbIfEncrypted(byte[] candidateDek) throws IOException {
        if (Files.isRegularFile(dbFile) && Files.size(dbFile) >= 16 && !SqliteDatabase.isPlaintextSqliteFile(dbFile)) {
            SqliteDatabase.readAndVerify(dbFile, "live", candidateDek);
        }
    }

    private byte[] resolveBackupReadKey(Path backupFile, char[] credential) throws IOException {
        if (demo || SqliteDatabase.isPlaintextSqliteFile(backupFile)) {
            return null;
        }
        if (isKeyUnlocked()) {
            byte[] current = Arrays.copyOf(unlockedDek, unlockedDek.length);
            try {
                SqliteDatabase.readAndVerify(backupFile, "live", current);
                return current;
            } catch (IOException mismatch) {
                clearArray(current);
            }
        }
        Path siblingKey = backupFile.resolveSibling(backupFile.getFileName() + ".key.enc");
        KeyEnvelope candidateEnv = null;
        if (Files.isRegularFile(siblingKey)) {
            candidateEnv = KeyEnvelope.load(siblingKey, "live");
        } else if (Files.isRegularFile(keyFile)) {
            candidateEnv = KeyEnvelope.load(keyFile, "live");
        }
        if (candidateEnv == null) {
            throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.KEY_ENVELOPE_MISSING,
                    "Encrypted backup requires its key envelope (" + siblingKey.getFileName() + ") or active workspace key.");
        }
        if (credential != null && credential.length > 0) {
            byte[] unwrapped;
            try {
                unwrapped = candidateEnv.unwrapWithRecoveryKey(credential);
                return unwrapped;
            } catch (IOException notRecovery) {
                if (candidateEnv.mode() == KeyEnvelope.ProtectionMode.PASSPHRASE_WITH_RECOVERY) {
                    return candidateEnv.unwrapWithPassphrase(credential);
                }
                throw notRecovery;
            }
        }
        if (candidateEnv.mode() == KeyEnvelope.ProtectionMode.DPAPI_WITH_RECOVERY
                && WindowsDataProtection.isDpapiAvailable()) {
            try {
                byte[] unwrapped = candidateEnv.unwrapWithDpapi();
                try {
                    SqliteDatabase.readAndVerify(backupFile, "live", unwrapped);
                    return unwrapped;
                } catch (IOException mismatched) {
                    clearArray(unwrapped);
                }
            } catch (IOException ignored) {
                // Fall through to credential prompt
            }
        }
        throw new WorkspaceKeyRequiredException(
                candidateEnv.mode() == KeyEnvelope.ProtectionMode.PASSPHRASE_WITH_RECOVERY
                        ? KeyUnlockRequirement.PASSPHRASE_REQUIRED
                        : KeyUnlockRequirement.RECOVERY_KEY_REQUIRED,
                "Enter the Recovery Key"
                        + (candidateEnv.mode() == KeyEnvelope.ProtectionMode.PASSPHRASE_WITH_RECOVERY
                        ? " or export passphrase" : "")
                        + " for this encrypted backup.");
    }

    private void applyKeyTransition(byte[] currentDek, byte[] targetDek, KeyEnvelope newEnvelope, boolean rotateDek) throws IOException {
        Files.createDirectories(directory);
        if (Files.isRegularFile(keyFile)) {
            Files.createDirectories(backupDir);
            SqliteDatabase.restrictOwnerOnly(backupDir);
            String stamp = BACKUP_STAMP.format(Instant.now());
            Path keyBackup = backupDir.resolve("safety-key-" + stamp + ".enc");
            Files.copy(keyFile, keyBackup, StandardCopyOption.REPLACE_EXISTING);
            SqliteDatabase.restrictOwnerOnly(keyBackup);
        }
        if (Files.isRegularFile(dbFile) && !SqliteDatabase.isPlaintextSqliteFile(dbFile)) {
            writeBackupWithKey(BackupEntry.Kind.SAFETY, "safety", currentDek);
        }
        if (rotateDek && Files.isRegularFile(dbFile) && !SqliteDatabase.isPlaintextSqliteFile(dbFile)) {
            Path stagedDb = Files.createTempFile(directory, "gym-rekey-", ".tmp");
            try {
                SqliteDatabase.vacuumInto(dbFile, currentDek, stagedDb, targetDek);
                SqliteDatabase.readAndVerify(stagedDb, "live", targetDek);
                // Stage pending key envelope before swapping gym.db so any crash between the two moves
                // leaves live-key-pending.tmp ready for automatic recovery on next unlock.
                newEnvelope.save(pendingKeyFile);
                KeyEnvelope.load(pendingKeyFile, "live");
                try {
                    Files.move(stagedDb, dbFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(stagedDb, dbFile, StandardCopyOption.REPLACE_EXISTING);
                }
                SqliteDatabase.restrictOwnerOnly(dbFile);
                promotePendingKeyFile();
            } finally {
                Files.deleteIfExists(stagedDb);
                if (Files.isRegularFile(pendingKeyFile)) {
                    // Remove stale pending envelope only if active keyFile already decrypts dbFile cleanly.
                    try {
                        verifyKeyAgainstExistingDbIfEncrypted(currentDek);
                        Files.deleteIfExists(pendingKeyFile);
                    } catch (IOException ignoredKeepForRecovery) {
                    }
                }
            }
        } else {
            newEnvelope.save(keyFile);
        }
        setUnlockedDek(targetDek);
        if (Files.isRegularFile(dbFile)) {
            writeBackupWithKey(BackupEntry.Kind.MANUAL, "manual", targetDek);
        }
    }

    private void preservePreEncryptionDatabase(Path sourceDb) throws IOException {
        Files.createDirectories(preEncryptionBackupDir);
        SqliteDatabase.restrictOwnerOnly(preEncryptionBackupDir);
        String sourceHash = sha256Hex(sourceDb);
        try (var list = Files.list(preEncryptionBackupDir)) {
            for (Path existing : list.toList()) {
                if (Files.isRegularFile(existing) && existing.getFileName().toString().endsWith(".db")
                        && sha256Hex(existing).equalsIgnoreCase(sourceHash)) {
                    return;
                }
            }
        }
        String name = "pre-encryption-" + BACKUP_STAMP.format(Instant.now()) + ".db";
        Path target = preEncryptionBackupDir.resolve(name);
        Path shaTarget = preEncryptionBackupDir.resolve(name + ".sha256");
        Path staged = Files.createTempFile(preEncryptionBackupDir, "pre-enc-", ".tmp");
        Path stagedSha = preEncryptionBackupDir.resolve(staged.getFileName() + ".sha256");
        try {
            SqliteDatabase.vacuumInto(sourceDb, null, staged, null);
            String hash = sha256Hex(staged);
            Files.writeString(stagedSha, hash + "  " + name + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            Files.move(stagedSha, shaTarget, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            SqliteDatabase.restrictOwnerOnly(target);
            SqliteDatabase.restrictOwnerOnly(shaTarget);
        } finally {
            Files.deleteIfExists(staged);
            Files.deleteIfExists(stagedSha);
        }
    }

    private void archivePlaintextLiveSettingsIfPresent() {
        if (demo || !Files.isRegularFile(settingsFile)) return;
        try {
            Files.createDirectories(preEncryptionBackupDir);
            SqliteDatabase.restrictOwnerOnly(preEncryptionBackupDir);
            String hash = sha256Hex(settingsFile);
            Path archive = preEncryptionBackupDir.resolve("live-settings-" + BACKUP_STAMP.format(Instant.now()) + ".properties");
            Path shaArchive = archive.resolveSibling(archive.getFileName() + ".sha256");
            Files.writeString(shaArchive, hash + "  " + archive.getFileName() + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(settingsFile, archive, StandardCopyOption.REPLACE_EXISTING);
            SqliteDatabase.restrictOwnerOnly(archive);
            SqliteDatabase.restrictOwnerOnly(shaArchive);
        } catch (IOException ignored) {
            // Do not fail a committed SQLite transaction if legacy settings cleanup fails.
        }
    }

    @FunctionalInterface
    private interface PendingUnwrapper {
        byte[] unwrap(KeyEnvelope envelope) throws IOException;
    }

    private byte[] tryRecoverFromPendingKey(PendingUnwrapper unwrapper) {
        if (!Files.isRegularFile(pendingKeyFile)) return null;
        try {
            KeyEnvelope pending = KeyEnvelope.load(pendingKeyFile, "live");
            byte[] candidate = unwrapper.unwrap(pending);
            try {
                verifyKeyAgainstExistingDbIfEncrypted(candidate);
                promotePendingKeyFile();
                return candidate;
            } catch (IOException mismatch) {
                clearArray(candidate);
                return null;
            }
        } catch (IOException ignored) {
            return null;
        }
    }

    private byte[] verifyKeyOrRecoverPending(byte[] dek, PendingUnwrapper unwrapper,
                                             KeyUnlockRequirement fallbackReq) throws IOException {
        try {
            verifyKeyAgainstExistingDbIfEncrypted(dek);
            Files.deleteIfExists(pendingKeyFile);
            return dek;
        } catch (IOException primaryMismatch) {
            byte[] recovered = tryRecoverFromPendingKey(unwrapper);
            if (recovered != null) {
                clearArray(dek);
                return recovered;
            }
            if (Files.isRegularFile(pendingKeyFile)) {
                try {
                    KeyEnvelope pending = KeyEnvelope.load(pendingKeyFile, "live");
                    if (pending.mode() == KeyEnvelope.ProtectionMode.PASSPHRASE_WITH_RECOVERY) {
                        clearArray(dek);
                        throw new WorkspaceKeyRequiredException(KeyUnlockRequirement.PASSPHRASE_REQUIRED,
                                "Enter the new workspace passphrase to finish recovering interrupted key rotation.");
                    }
                } catch (WorkspaceKeyRequiredException passthrough) {
                    throw passthrough;
                } catch (IOException ignored) {
                }
            }
            clearArray(dek);
            if (primaryMismatch instanceof WorkspaceKeyRequiredException wke) throw wke;
            throw new WorkspaceKeyRequiredException(fallbackReq, primaryMismatch.getMessage(), primaryMismatch);
        }
    }

    private void promotePendingKeyFile() throws IOException {
        try {
            Files.move(pendingKeyFile, keyFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(pendingKeyFile, keyFile, StandardCopyOption.REPLACE_EXISTING);
        }
        SqliteDatabase.restrictOwnerOnly(keyFile);
    }

    private void setUnlockedDek(byte[] dek) {
        clearArray(unlockedDek);
        unlockedDek = Arrays.copyOf(dek, dek.length);
    }

    private void setPendingRecoveryKey(char[] recovery) {
        clearChars(pendingRecoveryKey);
        pendingRecoveryKey = Arrays.copyOf(recovery, recovery.length);
    }

    private static void validatePassphrase(char[] passphrase) throws IOException {
        if (passphrase == null || passphrase.length < MIN_PASSPHRASE_LENGTH) {
            throw new IOException("Workspace passphrase must be at least " + MIN_PASSPHRASE_LENGTH + " characters.");
        }
    }

    private static void clearArray(byte[] data) {
        if (data != null) Arrays.fill(data, (byte) 0);
    }

    private static void clearChars(char[] data) {
        if (data != null) Arrays.fill(data, '\0');
    }

    public record WorkspaceState(GymData data, WorkspaceSettings settings,
                                 boolean settingsFallbackWarning, String statusWarning) {
        public WorkspaceState(GymData data, WorkspaceSettings settings, boolean settingsFallbackWarning) {
            this(data, settings, settingsFallbackWarning, null);
        }
    }
    private record SettingsLoadResult(WorkspaceSettings settings, boolean unreadableFallback) {}
}
