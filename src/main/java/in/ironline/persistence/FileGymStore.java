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

/** SQLite-backed workspace store with safe .ser migration, settings inclusion, rolling backups, and verified restore. */
public final class FileGymStore implements GymStore {
    public static final int SCHEMA_VERSION = SqliteDatabase.SCHEMA_VERSION;
    public static final int MAX_AUTO_BACKUPS = 10;
    private static final DateTimeFormatter BACKUP_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);
    private static final List<String> PROTECTED_NAMES = List.of(
            "demo.db", "gym.db", "demo.ser", "gym.ser",
            "demo-settings.properties", "live-settings.properties",
            "workspace.txt", "window.properties", "application.lock"
    );

    private final Path directory;
    private final boolean demo;
    private final Path dbFile;
    private final Path legacyFile;
    private final Path legacyArchiveDir;
    private final Path settingsFile;
    private final Path backupDir;
    private final Path corruptArchiveDir;

    public FileGymStore(Path directory, boolean demo) {
        this.directory = directory.toAbsolutePath().normalize();
        this.demo = demo;
        this.dbFile = this.directory.resolve(demo ? "demo.db" : "gym.db");
        this.legacyFile = this.directory.resolve(demo ? "demo.ser" : "gym.ser");
        this.legacyArchiveDir = this.directory.resolve("legacy");
        this.settingsFile = this.directory.resolve(demo ? "demo-settings.properties" : "live-settings.properties");
        this.backupDir = this.directory.resolve("backups").resolve(demo ? "demo" : "live");
        this.corruptArchiveDir = this.backupDir.resolve("preserved-corrupt");
    }

    public Path databaseFile() { return dbFile; }
    public Path legacyFile() { return legacyFile; }
    public Path legacyArchiveDirectory() { return legacyArchiveDir; }
    public Path settingsFile() { return settingsFile; }
    public Path backupDirectory() { return backupDir; }
    public Path preservedCorruptDirectory() { return corruptArchiveDir; }
    public String workspaceKind() { return demo ? "demo" : "live"; }
    public boolean isDemo() { return demo; }

    public static String workspaceFingerprint(GymData data, WorkspaceSettings settings, boolean demo) {
        return (demo ? "demo:" : "live:") + SqliteDatabase.contentDigest(data, settings);
    }

    @Override
    public synchronized Map<String, Integer> receiptHighWaterMarks() throws IOException {
        return SqliteDatabase.readReceiptHighWaterMarks(dbFile, workspaceKind());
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

    /** Loads records and business settings together, performing safe migration or v1->v2 upgrade when needed. */
    public synchronized WorkspaceState loadWorkspace() throws IOException {
        cleanupStaleTempFiles();
        if (Files.exists(dbFile)) {
            var snapshot = SqliteDatabase.readAndVerify(dbFile, workspaceKind());
            String statusWarning = null;
            if (Files.exists(legacyFile)) {
                statusWarning = reconcileStrayLegacyFile(snapshot);
            }
            if (snapshot.schemaVersion() < SCHEMA_VERSION) {
                int priorVersion = snapshot.schemaVersion();
                writeBackup(BackupEntry.Kind.SAFETY, "safety");
                SettingsLoadResult imported = readSettingsFallback();
                SqliteDatabase.upgradeToCurrentSchema(dbFile, demo, imported.settings());
                snapshot = SqliteDatabase.readAndVerify(dbFile, workspaceKind());
                return new WorkspaceState(snapshot.data(), snapshot.settings(),
                        priorVersion < 2 && imported.unreadableFallback(), statusWarning);
            }
            return new WorkspaceState(snapshot.data(), snapshot.settings(), false, statusWarning);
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
        SqliteDatabase.save(dbFile, data, settings, demo, Map.of());
    }

    @Override
    public synchronized void reset(GymData data) throws IOException {
        SqliteDatabase.save(dbFile, data, null, demo, Map.of(), demo);
    }

    /** Commits records and settings atomically in SQLite, then syncs the .properties mirror non-fatally. */
    public synchronized String saveWithSettings(GymData data, WorkspaceSettings settings) throws IOException {
        SqliteDatabase.save(dbFile, data, settings, demo, Map.of());
        return trySyncSettingsMirror(settings);
    }

    /** Commits settings atomically in SQLite, then syncs the .properties mirror non-fatally. */
    public synchronized String saveSettings(WorkspaceSettings settings) throws IOException {
        SqliteDatabase.saveSettingsOnly(dbFile, settings, demo);
        return trySyncSettingsMirror(settings);
    }

    /** Ensures at least one automatic backup matches the current workspace content digest (records + settings). */
    public synchronized BackupEntry ensureRollingBackup() throws IOException {
        if (!Files.exists(dbFile)) return null;
        var snapshot = SqliteDatabase.readAndVerify(dbFile, workspaceKind());
        String currentDigest = snapshot.metadata().get("content_digest");
        List<BackupEntry> existing = listBackups();
        for (BackupEntry entry : existing) {
            if (entry.kind() == BackupEntry.Kind.AUTO && entry.checksum() == BackupEntry.ChecksumStatus.VERIFIED) {
                try {
                    var latestAuto = SqliteDatabase.readAndVerify(entry.file(), workspaceKind());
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
    }

    public synchronized BackupEntry createBackup(BackupEntry.Kind kind) throws IOException {
        Objects.requireNonNull(kind);
        if (!Files.exists(dbFile)) {
            throw new IOException("No workspace database exists yet to back up.");
        }
        SqliteDatabase.readAndVerify(dbFile, workspaceKind());
        String prefix = switch (kind) {
            case AUTO -> "auto";
            case MANUAL -> "manual";
            case SAFETY -> "safety";
        };
        BackupEntry created = writeBackup(kind, prefix);
        if (kind == BackupEntry.Kind.AUTO) pruneAutoBackups();
        return created;
    }

    /** Exports a verified standalone SQLite backup plus sibling .sha256 file outside managed workspace files. */
    public synchronized BackupEntry exportBackupCopy(Path destination) throws IOException {
        if (!Files.exists(dbFile)) {
            throw new IOException("No workspace database exists yet to export.");
        }
        Path target = validateExportDestination(destination);
        Path shaTarget = target.resolveSibling(target.getFileName() + ".sha256");
        Files.createDirectories(target.getParent());
        SqliteDatabase.readAndVerify(dbFile, workspaceKind());

        Path staged = Files.createTempFile(target.getParent(), "gymstack-export-", ".tmp");
        Path stagedSha = target.resolveSibling(staged.getFileName() + ".sha256");
        try {
            SqliteDatabase.vacuumInto(dbFile, staged);
            SqliteDatabase.readAndVerify(staged, workspaceKind());
            String hash = sha256Hex(staged);
            Files.writeString(stagedSha, hash + "  " + target.getFileName() + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            Files.move(stagedSha, shaTarget, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            SqliteDatabase.restrictOwnerOnly(target);
            SqliteDatabase.restrictOwnerOnly(shaTarget);
            return new BackupEntry(target, BackupEntry.Kind.MANUAL, Files.getLastModifiedTime(target).toInstant(),
                    Files.size(target), BackupEntry.ChecksumStatus.VERIFIED);
        } finally {
            Files.deleteIfExists(staged);
            Files.deleteIfExists(stagedSha);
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
        Path file = source.toAbsolutePath().normalize();
        if (!Files.isRegularFile(file) || Files.size(file) == 0) {
            throw new IOException("Selected backup file is empty or does not exist.");
        }
        BackupEntry.ChecksumStatus checksum = checkSidecar(file);
        if (checksum == BackupEntry.ChecksumStatus.MISMATCH) {
            throw new IOException("Backup verification failed: SHA-256 checksum does not match " + file.getFileName() + ".");
        }
        var snapshot = SqliteDatabase.readAndVerify(file, workspaceKind());
        return new WorkspaceState(snapshot.data(), snapshot.settings(), false);
    }

    /** Restores a verified backup atomically, strictly preserving valid active DBs via mandatory safety backups
     *  and preserving corrupt DBs before recovery. */
    public synchronized WorkspaceState restoreBackup(Path source) throws IOException {
        validateBackup(source);
        Files.createDirectories(directory);
        SqliteDatabase.restrictOwnerOnly(directory);
        Path staged = Files.createTempFile(directory, (demo ? "demo" : "gym") + "-restore-", ".tmp");
        try {
            Files.copy(source.toAbsolutePath().normalize(), staged, StandardCopyOption.REPLACE_EXISTING);
            var stagedSnap = SqliteDatabase.readAndVerify(staged, workspaceKind());
            if (stagedSnap.schemaVersion() < SCHEMA_VERSION) {
                SettingsLoadResult imported = readSettingsFallback();
                SqliteDatabase.upgradeToCurrentSchema(staged, demo, imported.settings());
                stagedSnap = SqliteDatabase.readAndVerify(staged, workspaceKind());
            }

            boolean currentValid = false;
            Map<String, Integer> preservedSequences = Map.of();
            if (Files.exists(dbFile)) {
                try {
                    SqliteDatabase.readAndVerify(dbFile, workspaceKind());
                    currentValid = true;
                    preservedSequences = SqliteDatabase.readReceiptHighWaterMarks(dbFile, workspaceKind());
                } catch (IOException corruptOrMismatch) {
                    currentValid = false;
                }
                if (currentValid) {
                    // Valid active DB: safety backup MUST succeed or restore aborts without modifying dbFile.
                    try {
                        writeBackup(BackupEntry.Kind.SAFETY, "safety");
                    } catch (IOException safetyFailure) {
                        throw new IOException("Could not create a safety backup before restoring; active database was left untouched. "
                                + safetyFailure.getMessage(), safetyFailure);
                    }
                } else {
                    // Stage a verified copy in preserved-corrupt/ while keeping dbFile on disk until atomic swap succeeds.
                    preserveCorruptDatabase(dbFile);
                }
            }
            SqliteDatabase.mergeReceiptHighWaterMarks(staged, preservedSequences);

            try {
                Files.move(staged, dbFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(staged, dbFile, StandardCopyOption.REPLACE_EXISTING);
            SqliteDatabase.restrictOwnerOnly(dbFile);
            }
            var restoredSnap = SqliteDatabase.readAndVerify(dbFile, workspaceKind());
            String mirrorWarning = trySyncSettingsMirror(restoredSnap.settings());
            return new WorkspaceState(restoredSnap.data(), restoredSnap.settings(), false, mirrorWarning);
        } finally {
            Files.deleteIfExists(staged);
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
            SqliteDatabase.stageCopyVerified(legacyData, settingsLoad.settings(), demo, staged, meta);

            if (Files.exists(dbFile)) {
                throw new IOException("Target database appeared concurrently during legacy migration.");
            }
            Files.move(staged, dbFile, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(staged);
        }

        // Only after the new SQLite database is safely committed and verified, archive legacy .ser out of top-level
        // data/ into legacy/ so older GymStack binaries cannot unknowingly resume stale .ser records on downgrade.
        archiveLegacyFile(legacyHash, legacyFile.getFileName().toString());

        var verified = SqliteDatabase.readAndVerify(dbFile, workspaceKind());
        return new WorkspaceState(verified.data(), verified.settings(), settingsLoad.unreadableFallback(), null);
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
        Files.createDirectories(backupDir);
        SqliteDatabase.restrictOwnerOnly(backupDir);
        String name = prefix + "-" + BACKUP_STAMP.format(Instant.now()) + ".db";
        Path target = backupDir.resolve(name);
        Path shaTarget = backupDir.resolve(name + ".sha256");
        Path staged = Files.createTempFile(backupDir, "backup-", ".tmp");
        Path stagedSha = backupDir.resolve(staged.getFileName() + ".sha256");
        try {
            SqliteDatabase.vacuumInto(dbFile, staged);
            SqliteDatabase.readAndVerify(staged, workspaceKind());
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
                                || name.startsWith("gymdb-") || name.contains("-restore-")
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

    public record WorkspaceState(GymData data, WorkspaceSettings settings,
                                 boolean settingsFallbackWarning, String statusWarning) {
        public WorkspaceState(GymData data, WorkspaceSettings settings, boolean settingsFallbackWarning) {
            this(data, settings, settingsFallbackWarning, null);
        }
    }
    private record SettingsLoadResult(WorkspaceSettings settings, boolean unreadableFallback) {}
}
