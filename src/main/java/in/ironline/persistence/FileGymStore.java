package in.ironline.persistence;

import in.ironline.model.GymData;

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

/** SQLite-backed workspace store with safe .ser migration, rolling backups, and verified restore. */
public final class FileGymStore implements GymStore {
    public static final int SCHEMA_VERSION = SqliteDatabase.SCHEMA_VERSION;
    public static final int MAX_AUTO_BACKUPS = 10;
    private static final DateTimeFormatter BACKUP_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

    private final Path directory;
    private final boolean demo;
    private final Path dbFile;
    private final Path legacyFile;
    private final Path backupDir;

    public FileGymStore(Path directory, boolean demo) {
        this.directory = directory.toAbsolutePath().normalize();
        this.demo = demo;
        this.dbFile = this.directory.resolve(demo ? "demo.db" : "gym.db");
        this.legacyFile = this.directory.resolve(demo ? "demo.ser" : "gym.ser");
        this.backupDir = this.directory.resolve("backups").resolve(demo ? "demo" : "live");
    }

    public Path databaseFile() { return dbFile; }
    public Path legacyFile() { return legacyFile; }
    public Path backupDirectory() { return backupDir; }
    public boolean hasLegacyArchive() { return Files.isRegularFile(legacyFile); }
    public String workspaceKind() { return demo ? "demo" : "live"; }

    @Override
    public synchronized GymData load() throws IOException {
        cleanupStaleTempFiles();
        if (Files.exists(dbFile)) {
            return SqliteDatabase.readAndVerify(dbFile).data();
        }
        if (Files.exists(legacyFile)) {
            return migrateLegacyArchive();
        }
        return null;
    }

    @Override
    public synchronized void save(GymData data) throws IOException {
        SqliteDatabase.save(dbFile, data, demo, Map.of());
    }

    /** Ensures at least one automatic backup matches the current workspace content digest. */
    public synchronized BackupEntry ensureRollingBackup() throws IOException {
        if (!Files.exists(dbFile)) return null;
        var snapshot = SqliteDatabase.readAndVerify(dbFile);
        String currentDigest = snapshot.metadata().get("content_digest");
        List<BackupEntry> existing = listBackups();
        for (BackupEntry entry : existing) {
            if (entry.kind() == BackupEntry.Kind.AUTO && entry.checksum() == BackupEntry.ChecksumStatus.VERIFIED) {
                try {
                    var latestAuto = SqliteDatabase.readAndVerify(entry.file());
                    if (Objects.equals(currentDigest, latestAuto.metadata().get("content_digest"))) {
                        return entry;
                    }
                } catch (IOException ignored) {
                    // Corrupt prior auto backup: continue and create a fresh verified snapshot.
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
        SqliteDatabase.readAndVerify(dbFile);
        String prefix = switch (kind) {
            case AUTO -> "auto";
            case MANUAL -> "manual";
            case SAFETY -> "safety";
        };
        BackupEntry created = writeBackup(kind, prefix);
        if (kind == BackupEntry.Kind.AUTO) pruneAutoBackups();
        return created;
    }

    /** Exports a verified standalone SQLite backup plus sibling .sha256 file to a user-chosen path. */
    public synchronized BackupEntry exportBackupCopy(Path destination) throws IOException {
        if (!Files.exists(dbFile)) {
            throw new IOException("No workspace database exists yet to export.");
        }
        Path target = destination.toAbsolutePath().normalize();
        Files.createDirectories(target.getParent());
        SqliteDatabase.readAndVerify(dbFile);
        Path staged = Files.createTempFile(target.getParent(), "gymstack-export-", ".tmp");
        Path stagedSha = target.resolveSibling(staged.getFileName() + ".sha256");
        try {
            SqliteDatabase.vacuumInto(dbFile, staged);
            SqliteDatabase.readAndVerify(staged);
            String hash = sha256Hex(staged);
            Path shaTarget = target.resolveSibling(target.getFileName() + ".sha256");
            Files.writeString(stagedSha, hash + "  " + target.getFileName() + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            Files.move(stagedSha, shaTarget, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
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

    public synchronized GymData validateBackup(Path source) throws IOException {
        Path file = source.toAbsolutePath().normalize();
        if (!Files.isRegularFile(file) || Files.size(file) == 0) {
            throw new IOException("Selected backup file is empty or does not exist.");
        }
        BackupEntry.ChecksumStatus checksum = checkSidecar(file);
        if (checksum == BackupEntry.ChecksumStatus.MISMATCH) {
            throw new IOException("Backup verification failed: SHA-256 checksum does not match " + file.getFileName() + ".");
        }
        var snapshot = SqliteDatabase.readAndVerify(file);
        String sourceKind = snapshot.metadata().get("workspace_kind");
        if (sourceKind != null && !sourceKind.equals(workspaceKind())) {
            throw new IOException("Selected backup belongs to the " + sourceKind
                    + " workspace and cannot be restored into the " + workspaceKind() + " workspace.");
        }
        return snapshot.data();
    }

    /** Restores a verified backup atomically after staging and taking a safety snapshot when possible. */
    public synchronized GymData restoreBackup(Path source) throws IOException {
        GymData verifiedData = validateBackup(source);
        Files.createDirectories(directory);
        Path staged = Files.createTempFile(directory, (demo ? "demo" : "gym") + "-restore-", ".tmp");
        try {
            Files.copy(source.toAbsolutePath().normalize(), staged, StandardCopyOption.REPLACE_EXISTING);
            var stagedSnapshot = SqliteDatabase.readAndVerify(staged);
            if (!SqliteDatabase.equivalent(verifiedData, stagedSnapshot.data())) {
                throw new IOException("Restored backup staging verification failed.");
            }
            if (Files.isRegularFile(dbFile)) {
                try {
                    SqliteDatabase.readAndVerify(dbFile);
                    writeBackup(BackupEntry.Kind.SAFETY, "safety");
                } catch (IOException ignoredCurrentCorrupt) {
                    // When recovering from a corrupt active DB, preserve it untouched only if atomic move isn't needed?
                    // Wait: replacing corrupt dbFile with the verified backup is the explicit recovery action.
                }
            }
            Files.move(staged, dbFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return SqliteDatabase.readAndVerify(dbFile).data();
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

    private GymData migrateLegacyArchive() throws IOException {
        GymData legacyData = LegacySerializer.read(legacyFile);
        if (legacyData == null) return null;
        SqliteDatabase.validateDomainIntegrity(legacyData);

        String legacyHash = sha256Hex(legacyFile);
        Files.createDirectories(directory);
        Path staged = Files.createTempFile(directory, (demo ? "demo" : "gym") + "-migrating-", ".tmp");
        try {
            Map<String, String> meta = new LinkedHashMap<>();
            meta.put("created_at", Instant.now().toString());
            meta.put("migrated_from_legacy", legacyFile.getFileName().toString());
            meta.put("legacy_sha256", legacyHash);
            meta.put("migrated_at", Instant.now().toString());
            SqliteDatabase.stageCopyVerified(legacyData, demo, staged, meta);

            if (Files.exists(dbFile)) {
                throw new IOException("Target database appeared concurrently during legacy migration.");
            }
            Files.move(staged, dbFile, StandardCopyOption.ATOMIC_MOVE);
            return SqliteDatabase.readAndVerify(dbFile).data();
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    private BackupEntry writeBackup(BackupEntry.Kind kind, String prefix) throws IOException {
        Files.createDirectories(backupDir);
        String name = prefix + "-" + BACKUP_STAMP.format(Instant.now()) + ".db";
        Path target = backupDir.resolve(name);
        Path shaTarget = backupDir.resolve(name + ".sha256");
        Path staged = Files.createTempFile(backupDir, "backup-", ".tmp");
        Path stagedSha = backupDir.resolve(staged.getFileName() + ".sha256");
        try {
            SqliteDatabase.vacuumInto(dbFile, staged);
            SqliteDatabase.readAndVerify(staged);
            String hash = sha256Hex(staged);
            Files.writeString(stagedSha, hash + "  " + name + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            Files.move(stagedSha, shaTarget, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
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
                                || name.startsWith("gymdb-") || name.contains("-restore-")) && name.endsWith(".tmp")) {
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
}
