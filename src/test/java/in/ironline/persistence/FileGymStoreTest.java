package in.ironline.persistence;

import in.ironline.model.*;
import in.ironline.service.DemoData;
import in.ironline.service.GymService;
import in.ironline.service.Reports;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FileGymStoreTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-13T08:00:00Z"), ZoneId.of("Asia/Kolkata"));

    @TempDir Path dir;

    private static void writeLegacySer(Path target, GymData data) throws Exception {
        try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(target))) {
            out.writeInt(1);
            out.writeObject(data);
        }
    }

    @Test
    void migratesLegacySerPreservingIdsRelationshipsOriginalFileAndWorkspaceIsolation() throws Exception {
        GymData demoLegacy = DemoData.create(TODAY);
        Trainer coach = new Trainer("Vikram", "9000000001", "Strength", 4);
        Member activeMember = new Member("Asha", "9111111111", "asha@example.invalid", TODAY.minusMonths(2))
                .withTrainer(coach.id());
        Plan plan = new Plan(UUID.randomUUID(), "Pro", Plan.Term.QUARTERLY, new BigDecimal("4250.75"), true);
        Membership liveTerm = new Membership(UUID.randomUUID(), activeMember.id(), activeMember.name(),
                plan.id(), plan.name(), plan.term(), plan.fee(), TODAY.minusDays(10), TODAY.plusDays(79));
        UUID removedMemberId = UUID.randomUUID();
        Membership historicalTerm = new Membership(UUID.randomUUID(), removedMemberId, "Rohan (past)",
                plan.id(), plan.name(), plan.term(), new BigDecimal("3900.00"), TODAY.minusMonths(6), TODAY.minusMonths(3));
        Payment payment = new Payment(UUID.randomUUID(), historicalTerm.id(), "Rohan (past)", plan.name(),
                new BigDecimal("3900.00"), TODAY.minusMonths(6), Payment.Method.CARD);
        Activity event = new Activity(TODAY, Activity.Kind.PAYMENT, "Payment recorded", "Rohan · Pro", payment.id());
        GymData liveLegacy = new GymData(List.of(activeMember), List.of(coach), List.of(plan),
                List.of(liveTerm, historicalTerm), List.of(payment), List.of(event));

        Path demoSer = dir.resolve("demo.ser");
        Path liveSer = dir.resolve("gym.ser");
        writeLegacySer(demoSer, demoLegacy);
        writeLegacySer(liveSer, liveLegacy);
        byte[] demoSerOriginal = Files.readAllBytes(demoSer);
        byte[] liveSerOriginal = Files.readAllBytes(liveSer);

        // Simulated leftover temp file from an interrupted prior migration attempt.
        Path staleTmp = dir.resolve("gym-migrating-interrupted.tmp");
        Files.writeString(staleTmp, "incomplete", StandardCharsets.UTF_8);

        // Migrated legacy .ser is moved to legacy/ with .sha256 verification so downgraded builds cannot silently reopen stale .ser data.
        FileGymStore liveStore = TestWorkspaces.live(dir);
        GymData migratedLive = liveStore.load();
        assertNotNull(migratedLive);
        assertTrue(SqliteDatabase.equivalent(liveLegacy, migratedLive));
        assertFalse(Files.exists(liveSer), "Top-level gym.ser must be archived to legacy/ to prevent silent downgrades");
        Path archivedLiveSer = liveStore.legacyArchiveDirectory().resolve("gym.ser");
        assertTrue(Files.isRegularFile(archivedLiveSer));
        assertTrue(Files.isRegularFile(archivedLiveSer.resolveSibling("gym.ser.sha256")));
        assertArrayEquals(liveSerOriginal, Files.readAllBytes(archivedLiveSer), "Archived gym.ser bytes must match original");
        assertTrue(liveStore.hasLegacyArchive());
        assertFalse(Files.exists(staleTmp), "Stale migration temp files should be cleaned up cleanly");
        assertTrue(Files.isRegularFile(dir.resolve("gym.db")));
        assertFalse(Files.exists(dir.resolve("demo.db")), "Live migration must not touch Demo database");

        FileGymStore demoStore = new FileGymStore(dir, true);
        GymData migratedDemo = demoStore.load();
        assertNotNull(migratedDemo);
        assertTrue(SqliteDatabase.equivalent(demoLegacy, migratedDemo));
        assertFalse(Files.exists(demoSer), "Top-level demo.ser must be archived to legacy/");
        Path archivedDemoSer = demoStore.legacyArchiveDirectory().resolve("demo.ser");
        assertArrayEquals(demoSerOriginal, Files.readAllBytes(archivedDemoSer), "Archived demo.ser bytes must match original");
        assertTrue(Files.isRegularFile(dir.resolve("demo.db")));

        // Subsequent opens load cleanly from SQLite with archive preserved in legacy/.
        assertTrue(SqliteDatabase.equivalent(liveLegacy, TestWorkspaces.live(dir).load()));
    }

    @Test
    void failedLegacyMigrationCreatesNoEmptyDatabaseAndAllowsSafeRetry() throws Exception {
        Path legacy = dir.resolve("gym.ser");
        Files.writeString(legacy, "corrupt-legacy-bytes", StandardCharsets.UTF_8);
        byte[] before = Files.readAllBytes(legacy);

        FileGymStore store = TestWorkspaces.live(dir);
        IOException failure = assertThrows(IOException.class, store::load);
        assertTrue(failure.getMessage().contains("preserved"));
        assertArrayEquals(before, Files.readAllBytes(legacy));
        assertFalse(Files.exists(dir.resolve("gym.db")), "Failed migration must never create empty gym.db");

        // Replacing with valid legacy data allows retry without leftover locks/temp files.
        GymData valid = DemoData.create(TODAY);
        writeLegacySer(legacy, valid);
        assertTrue(SqliteDatabase.equivalent(valid, store.load()));
        assertTrue(Files.isRegularFile(dir.resolve("gym.db")));
    }

    @Test
    void corruptOrEmptyDatabaseIsPreservedAndNeverOverwrittenWithEmptyWorkspace() throws Exception {
        FileGymStore store = TestWorkspaces.live(dir);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Asha", "9000000001", "");
        store.createBackup(BackupEntry.Kind.MANUAL);

        Path db = store.databaseFile();
        Files.write(db, new byte[0]);
        assertThrows(IOException.class, store::load);
        assertEquals(0, Files.size(db), "0-byte DB must not be overwritten on load");

        Files.writeString(db, "not-sqlite-data", StandardCharsets.UTF_8);
        byte[] corruptBytes = Files.readAllBytes(db);
        assertThrows(IOException.class, store::load);
        assertArrayEquals(corruptBytes, Files.readAllBytes(db));

        // Corrupt DB bytes must be preserved in preserved-corrupt/ before recovery replaces dbFile.
        BackupEntry latest = store.listBackups().getFirst();
        FileGymStore.WorkspaceState restoredState = store.restoreBackup(latest.file());
        GymData restored = restoredState.data();
        assertEquals(1, restored.members().size());
        assertEquals("Asha", restored.members().getFirst().name());
        assertEquals("Asha", TestWorkspaces.live(dir).load().members().getFirst().name());
        try (var preserved = Files.list(store.preservedCorruptDirectory())) {
            List<Path> preservedFiles = preserved.toList();
            assertTrue(preservedFiles.stream().anyMatch(p -> p.getFileName().toString().endsWith(".db")));
            assertTrue(preservedFiles.stream().anyMatch(p -> p.getFileName().toString().endsWith(".db.sha256")));
        }
    }

    @Test
    void rollingBackupsPruneAutoSnapshotsWhilePreservingManualAndSafetyBackups() throws Exception {
        FileGymStore store = TestWorkspaces.live(dir);
        GymService service = new GymService(store, CLOCK, new GymData());

        service.saveMember("Manual Owner", "9000000000", "");
        BackupEntry manual = store.createBackup(BackupEntry.Kind.MANUAL);
        assertEquals(BackupEntry.ChecksumStatus.VERIFIED, manual.checksum());

        for (int i = 1; i <= FileGymStore.MAX_AUTO_BACKUPS + 4; i++) {
            service.saveMember("Member " + i, String.format("900000%04d", i), "");
            Thread.sleep(5);
            store.ensureRollingBackup();
        }
        // Duplicate call without changes should not create extra auto backup.
        int countBeforeNoOp = store.listBackups().size();
        store.ensureRollingBackup();
        assertEquals(countBeforeNoOp, store.listBackups().size());

        List<BackupEntry> entries = store.listBackups();
        long autoCount = entries.stream().filter(e -> e.kind() == BackupEntry.Kind.AUTO).count();
        long manualCount = entries.stream().filter(e -> e.kind() == BackupEntry.Kind.MANUAL).count();
        assertEquals(FileGymStore.MAX_AUTO_BACKUPS, autoCount);
        assertEquals(1, manualCount);
        assertTrue(entries.stream().allMatch(e -> e.checksum() == BackupEntry.ChecksumStatus.VERIFIED));
        // Newest backup must be first and retain the latest 14-member snapshot after pruning.
        assertFalse(entries.getFirst().createdAt().isBefore(entries.getLast().createdAt()));
        assertEquals(FileGymStore.MAX_AUTO_BACKUPS + 5,
                store.validateBackup(entries.stream().filter(e -> e.kind() == BackupEntry.Kind.AUTO).findFirst().orElseThrow().file())
                        .data().members().size());
    }

    @Test
    void backupRestoreValidatesChecksumsPreventsCrossWorkspaceMixupAndTakesSafetySnapshot() throws Exception {
        FileGymStore liveStore = TestWorkspaces.live(dir);
        GymService live = new GymService(liveStore, CLOCK, new GymData());
        live.saveMember("First Member", "9100000001", "");
        Path exported = dir.resolve("usb-export").resolve("live-copy.db");
        BackupEntry copy = liveStore.exportBackupCopy(exported);
        assertTrue(Files.isRegularFile(exported.resolveSibling("live-copy.db.sha256")));
        assertEquals(BackupEntry.ChecksumStatus.VERIFIED, copy.checksum());

        live.saveMember("Second Member", "9100000002", "");
        assertEquals(2, liveStore.load().members().size());

        // Cross-workspace restore (Live -> Demo) must be rejected cleanly.
        FileGymStore demoStore = new FileGymStore(dir, true);
        new GymService(demoStore, CLOCK, DemoData.create(TODAY));
        IOException crossWorkspace = assertThrows(IOException.class, () -> demoStore.restoreBackup(exported));
        assertTrue(crossWorkspace.getMessage().contains("cannot be loaded or restored"));

        // Tampered backup or checksum must be rejected without changing active workspace.
        Path tampered = dir.resolve("usb-export").resolve("tampered.db");
        Files.copy(exported, tampered);
        Files.writeString(tampered.resolveSibling("tampered.db.sha256"),
                "0000000000000000000000000000000000000000000000000000000000000000  tampered.db\n");
        assertThrows(IOException.class, () -> liveStore.restoreBackup(tampered));
        assertEquals(2, liveStore.load().members().size());

        // Valid restore reverts to 1 member while saving a safety backup of the 2-member state.
        GymData restored = liveStore.restoreBackup(exported).data();
        assertEquals(1, restored.members().size());
        assertEquals("First Member", restored.members().getFirst().name());
        List<BackupEntry> afterRestore = liveStore.listBackups();
        assertTrue(afterRestore.stream().anyMatch(e -> e.kind() == BackupEntry.Kind.SAFETY));
        BackupEntry preRestoreSafety = afterRestore.stream()
                .filter(e -> e.kind() == BackupEntry.Kind.SAFETY).findFirst().orElseThrow();
        assertEquals(2, liveStore.validateBackup(preRestoreSafety.file()).data().members().size());
    }

    @Test
    void migratesGenuineV120FixtureWithLegacySettingsAndDetectsModifiedLegacyResurgence() throws Exception {
        Path liveSer = dir.resolve("gym.ser");
        Path liveProps = dir.resolve("live-settings.properties");
        try (InputStream serIn = FileGymStoreTest.class.getResourceAsStream("v1_2_0_gym.ser");
             InputStream propsIn = FileGymStoreTest.class.getResourceAsStream("v1_2_0_live-settings.properties")) {
            assertNotNull(serIn, "Genuine v1.2.0 .ser fixture must exist");
            assertNotNull(propsIn, "Genuine v1.2.0 .properties fixture must exist");
            Files.copy(serIn, liveSer);
            Files.copy(propsIn, liveProps);
        }
        byte[] originalSerBytes = Files.readAllBytes(liveSer);

        FileGymStore store = TestWorkspaces.live(dir);
        FileGymStore.WorkspaceState migrated = store.loadWorkspace();
        assertNotNull(migrated);
        assertFalse(migrated.settingsFallbackWarning());
        assertEquals(2, migrated.data().members().size());
        assertEquals(1, migrated.data().trainers().size());
        assertEquals(1, migrated.data().plans().size());
        assertEquals(1, migrated.data().memberships().size());
        assertEquals(1, migrated.data().payments().size());
        assertEquals("Ironline Studio", migrated.settings().gymName());
        assertEquals("South Branch", migrated.settings().branch());
        assertEquals(Payment.Method.CARD, migrated.settings().paymentMethod());
        assertFalse(migrated.settings().renewalBadge());
        assertArrayEquals(originalSerBytes, Files.readAllBytes(store.legacyArchiveDirectory().resolve("gym.ser")));
        assertFalse(Files.exists(liveSer));

        // Simulate downgrade/resurgence: unexpected modified gym.ser alongside existing gym.db must fail loudly.
        writeLegacySer(liveSer, DemoData.create(TODAY));
        IOException conflict = assertThrows(IOException.class, store::loadWorkspace);
        assertTrue(conflict.getMessage().contains("unexpected or modified legacy file"));
        assertTrue(Files.exists(liveSer), "Conflicting gym.ser must be preserved for manual review");
        assertTrue(Files.exists(store.databaseFile()), "Active gym.db must remain preserved");
    }

    @Test
    void failedSafetyBackupAbortsRestoreWhenActiveDatabaseIsValid() throws Exception {
        FileGymStore store = TestWorkspaces.live(dir);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Original Member", "9300000001", "");
        Path exported = dir.resolve("external").resolve("older.db");
        store.exportBackupCopy(exported);

        service.saveMember("Current Critical Member", "9300000002", "");

        // Block safety backup directory by placing a regular file at backups/live.
        Files.createDirectories(store.backupDirectory().getParent());
        Files.writeString(store.backupDirectory(), "blocker-file", StandardCharsets.UTF_8);

        IOException aborted = assertThrows(IOException.class, () -> store.restoreBackup(exported));
        assertTrue(aborted.getMessage().toLowerCase(Locale.ROOT).contains("safety backup"));
        GymData untouched = store.load();
        assertEquals(2, untouched.members().size(), "Valid active DB must never be overwritten when safety backup fails");
    }

    @Test
    void workspaceSettingsIncludedInBackupsRestoresAndAutoBackupDigest() throws Exception {
        FileGymStore store = TestWorkspaces.live(dir);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Settings Owner", "9400000001", "");
        WorkspaceSettings initialSettings = new WorkspaceSettings(
                "Peak Barbell", "Main Branch", "101 Oak Street",
                LocalTime.of(6, 0), LocalTime.of(22, 0),
                EnumSet.allOf(DayOfWeek.class), Payment.Method.UPI, true);
        store.saveSettings(initialSettings);
        BackupEntry before = store.ensureRollingBackup();
        assertNotNull(before);

        WorkspaceSettings editedSettings = new WorkspaceSettings(
                "Peak Barbell", "East Annex", "202 Pine Road",
                LocalTime.of(7, 0), LocalTime.of(21, 0),
                EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                Payment.Method.CASH, false);
        store.saveSettings(editedSettings);

        // Changing settings alone must trigger a new rolling auto backup (content digest includes settings).
        Thread.sleep(5);
        BackupEntry afterSettingChange = store.ensureRollingBackup();
        assertNotEquals(before.file(), afterSettingChange.file());

        FileGymStore.WorkspaceState restored = store.restoreBackup(before.file());
        assertEquals("Main Branch", restored.settings().branch());
        assertEquals(Payment.Method.UPI, restored.settings().paymentMethod());
        assertTrue(restored.settings().renewalBadge());
        assertFalse(Files.exists(store.settingsFile()), "Live workspace must not leave plaintext settings mirror on disk");
    }

    @Test
    void exportRejectsProtectedFilesAliasesAndInternalDirectories() throws Exception {
        FileGymStore store = TestWorkspaces.live(dir);
        new GymService(store, CLOCK, new GymData()).saveMember("Export Guard", "9500000001", "");

        assertThrows(IOException.class, () -> store.exportBackupCopy(store.databaseFile()));
        assertThrows(IOException.class, () -> store.exportBackupCopy(dir.resolve("demo.db")));
        assertThrows(IOException.class, () -> store.exportBackupCopy(dir.resolve("gym.ser")));
        assertThrows(IOException.class, () -> store.exportBackupCopy(dir.resolve("live-settings.properties")));
        assertThrows(IOException.class, () -> store.exportBackupCopy(dir.resolve("workspace.txt")));
        assertThrows(IOException.class, () -> store.exportBackupCopy(dir.resolve("window.properties")));
        assertThrows(IOException.class, () -> store.exportBackupCopy(dir.resolve("application.lock")));
        assertThrows(IOException.class, () -> store.exportBackupCopy(dir.resolve("nested").resolve("..").resolve("GYM.DB")));
        assertThrows(IOException.class, () -> store.exportBackupCopy(store.backupDirectory().resolve("sneaky.db")));
        assertThrows(IOException.class, () -> store.exportBackupCopy(store.legacyArchiveDirectory().resolve("sneaky.db")));

        // Verify symlink alias targeting a protected workspace file cannot bypass export protection.
        Path symlinkAlias = dir.resolve("exports").resolve("alias-to-gym.db");
        Files.createDirectories(symlinkAlias.getParent());
        try {
            Files.createSymbolicLink(symlinkAlias, store.databaseFile());
            assertThrows(IOException.class, () -> store.exportBackupCopy(symlinkAlias));
        } catch (UnsupportedOperationException | IOException ignoredWithoutSymlinkPriv) {
            // Unprivileged Windows accounts without Developer Mode cannot create symlinks; path-alias checks still run above.
        }

        // Verify export works cleanly outside protected workspace directories.
        Path safeTarget = dir.resolve("exports").resolve("safe-backup.db");
        BackupEntry exported = store.exportBackupCopy(safeTarget);
        assertTrue(Files.isRegularFile(exported.file()));
    }

    @Test
    void strictWorkspaceMetadataPreventsSwappedOrMissingIdentityAndSupportsV1ToV2Upgrade() throws Exception {
        FileGymStore liveStore = TestWorkspaces.live(dir);
        new GymService(liveStore, CLOCK, new GymData()).saveMember("Identity Check", "9600000001", "");

        // Missing/tampered workspace_kind metadata must be rejected.
        try (Connection conn = liveStore.openDatabase(false);
             Statement st = conn.createStatement()) {
            st.execute("UPDATE metadata SET value = 'staging' WHERE key = 'workspace_kind'");
        }
        assertThrows(IOException.class, liveStore::loadWorkspace);

        try (Connection conn = liveStore.openDatabase(false);
             Statement st = conn.createStatement()) {
            st.execute("DELETE FROM metadata WHERE key = 'workspace_kind'");
        }
        assertThrows(IOException.class, liveStore::loadWorkspace);

        // Simulate Schema v1 database + sibling live-settings.properties upgrading safely to Schema v2.
        Path v1Dir = dir.resolve("v1-upgrade");
        FileGymStore v1Store = TestWorkspaces.live(v1Dir);
        new GymService(v1Store, CLOCK, new GymData()).saveMember("Legacy Sqlite User", "9700000001", "");
        WorkspaceSettings savedProps = new WorkspaceSettings(
                "V1 Gym", "Old Town", "Main Rd",
                LocalTime.of(6, 0), LocalTime.of(22, 0),
                EnumSet.allOf(DayOfWeek.class), Payment.Method.CASH, false);
        savedProps.save(v1Store.settingsFile());
        try (Connection conn = v1Store.openDatabase(false);
             Statement st = conn.createStatement()) {
            st.execute("DROP TABLE operations_schedule");
            st.execute("DROP TABLE operations_visits");
            st.execute("DROP TABLE operations_audit");
            st.execute("DROP TABLE operations_staff");
            st.execute("DROP TABLE workspace_settings");
            st.execute("UPDATE metadata SET value = '1' WHERE key = 'schema_version'");
            st.execute("PRAGMA user_version = 1");
        }

        FileGymStore.WorkspaceState upgraded = TestWorkspaces.live(v1Dir).loadWorkspace();
        assertEquals("Legacy Sqlite User", upgraded.data().members().getFirst().name());
        assertEquals("V1 Gym", upgraded.settings().gymName());
        assertEquals(Payment.Method.CASH, upgraded.settings().paymentMethod());
        try (Connection conn = TestWorkspaces.live(v1Dir).openDatabase(true);
             Statement st = conn.createStatement();
             var rs = st.executeQuery("PRAGMA user_version")) {
            assertTrue(rs.next());
            assertEquals(FileGymStore.SCHEMA_VERSION, rs.getInt(1));
        }
        assertTrue(v1Store.listBackups().stream().anyMatch(e -> e.kind() == BackupEntry.Kind.SAFETY),
                "Upgrading v1 DB to v2 must create a pre-upgrade safety backup");
    }

    @Test
    void directoryLockBlocksSecondConcurrentWriterAndAllowsReacquireAfterClose() throws Exception {
        try (AutoCloseable firstLock = FileGymStore.lockDirectory(dir)) {
            assertThrows(IOException.class, () -> FileGymStore.lockDirectory(dir));
        }
        try (AutoCloseable reacquired = FileGymStore.lockDirectory(dir)) {
            assertNotNull(reacquired);
        }
    }

    @Test
    void schemaVersioningRejectsNewerVersionsAndFailedBackupDestinationLeavesDbIntact() throws Exception {
        FileGymStore store = TestWorkspaces.live(dir);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Schema Guard", "9200000001", "");

        // Simulate export/backup targeting an impossible destination (file instead of parent directory).
        Path blockerFile = dir.resolve("not-a-directory");
        Files.writeString(blockerFile, "file", StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> store.exportBackupCopy(blockerFile.resolve("out.db")));
        assertEquals(1, store.load().members().size());

        // Simulate a database written by a future GymStack release (schema v99).
        try (Connection conn = store.openDatabase(false);
             Statement st = conn.createStatement()) {
            st.execute("PRAGMA user_version = 99");
        }
        IOException newerVersion = assertThrows(IOException.class, store::load);
        assertTrue(newerVersion.getMessage().contains("schema v99"));
        assertThrows(IOException.class, () -> store.save(new GymData()));
    }

    @Test
    void settingsMirrorFailureDoesNotAbortCommittedSqliteSaveOrRestore() throws Exception {
        // Live workspace does not write a plaintext live-settings.properties mirror at all.
        FileGymStore liveStore = TestWorkspaces.live(dir.resolve("live-no-mirror"));
        new GymService(liveStore, CLOCK, new GymData()).saveMember("Live No Mirror", "9800000002", "");
        assertNull(liveStore.saveSettings(WorkspaceSettings.defaults(false)));
        assertFalse(Files.exists(liveStore.settingsFile()));

        // Demo workspace still keeps its non-secret demo-settings.properties mirror resilient to write failures.
        FileGymStore store = new FileGymStore(dir, true);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Mirror Test", "9800000001", "");
        WorkspaceSettings initial = new WorkspaceSettings("Original Studio", "West", "",
                LocalTime.of(6, 0), LocalTime.of(22, 0), EnumSet.allOf(DayOfWeek.class), Payment.Method.CASH, true);
        assertNull(store.saveSettings(initial));
        BackupEntry snapshot = store.createBackup(BackupEntry.Kind.MANUAL);

        // Replace demo-settings.properties with a directory so mirror file write fails after SQLite commit.
        Files.deleteIfExists(store.settingsFile());
        Files.createDirectory(store.settingsFile());

        WorkspaceSettings updated = new WorkspaceSettings("Updated Studio", "North", "",
                LocalTime.of(5, 30), LocalTime.of(21, 30), EnumSet.allOf(DayOfWeek.class), Payment.Method.UPI, false);
        String saveWarning = store.saveSettings(updated);
        assertNotNull(saveWarning);
        assertEquals("Updated Studio", new FileGymStore(dir, true).loadWorkspace().settings().gymName());

        FileGymStore.WorkspaceState restored = store.restoreBackup(snapshot.file());
        assertNotNull(restored.statusWarning());
        assertEquals("Original Studio", restored.settings().gymName());
        assertEquals("Original Studio", new FileGymStore(dir, true).loadWorkspace().settings().gymName());
    }

    @Test
    void interruptedCorruptionRecoveryKeepsCorruptFileIntactAndCleansStaleTempFiles() throws Exception {
        FileGymStore store = TestWorkspaces.live(dir);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Recovery Guard", "9810000001", "");
        BackupEntry goodBackup = store.createBackup(BackupEntry.Kind.MANUAL);

        // Disrupt corrupt database + place stale interrupted temp artifacts.
        Files.writeString(store.databaseFile(), "corrupt-bytes-v1", StandardCharsets.UTF_8);
        Files.createDirectories(store.preservedCorruptDirectory());
        Path staleCorruptTmp = store.preservedCorruptDirectory().resolve("gym-corrupt-123.tmp");
        Path staleSettingsTmp = dir.resolve("settings-999.tmp");
        Files.writeString(staleCorruptTmp, "partial", StandardCharsets.UTF_8);
        Files.writeString(staleSettingsTmp, "partial", StandardCharsets.UTF_8);

        // If validation of chosen backup fails, active corrupt DB stays on disk (never silently cleared).
        Path badBackup = dir.resolve("external").resolve("empty.db");
        Files.createDirectories(badBackup.getParent());
        Files.write(badBackup, new byte[0]);
        assertThrows(IOException.class, () -> store.restoreBackup(badBackup));
        assertEquals("corrupt-bytes-v1", Files.readString(store.databaseFile()));

        // Valid recovery preserves corrupt copy with SHA-256, restores verified DB, and loadWorkspace cleans stale .tmp.
        FileGymStore.WorkspaceState recovered = store.restoreBackup(goodBackup.file());
        assertEquals("Recovery Guard", recovered.data().members().getFirst().name());
        TestWorkspaces.live(dir).loadWorkspace();
        assertFalse(Files.exists(staleCorruptTmp));
        assertFalse(Files.exists(staleSettingsTmp));
        try (var preserved = Files.list(store.preservedCorruptDirectory())) {
            List<Path> dbCopies = preserved.filter(p -> p.getFileName().toString().endsWith(".db")).toList();
            assertEquals(1, dbCopies.size());
        }
    }

    @Test
    void downgradeSafeHandlingForEmptyV120LiveResurgenceAndDemoResurgence() throws Exception {
        FileGymStore liveStore = TestWorkspaces.live(dir);
        new GymService(liveStore, CLOCK, new GymData()).saveMember("Existing Live Member", "9820000001", "");

        // Simulate accidental v1.2.0 launch writing an empty gym.ser alongside non-empty gym.db.
        writeLegacySer(liveStore.legacyFile(), new GymData());
        FileGymStore.WorkspaceState recoveredLive = liveStore.loadWorkspace();
        assertNotNull(recoveredLive.statusWarning());
        assertEquals(1, recoveredLive.data().members().size());
        assertFalse(Files.exists(liveStore.legacyFile()));
        try (var archived = Files.list(liveStore.legacyArchiveDirectory())) {
            assertTrue(archived.anyMatch(p -> p.getFileName().toString().startsWith("gym-downgrade-")
                    && p.getFileName().toString().endsWith(".ser")));
        }

        // Simulate accidental v1.2.0 Demo launch writing demo.ser alongside existing demo.db.
        FileGymStore demoStore = new FileGymStore(dir, true);
        new GymService(demoStore, CLOCK, DemoData.create(TODAY));
        writeLegacySer(demoStore.legacyFile(), DemoData.create(TODAY.plusDays(1)));
        FileGymStore.WorkspaceState recoveredDemo = demoStore.loadWorkspace();
        assertNotNull(recoveredDemo.statusWarning());
        assertFalse(Files.exists(demoStore.legacyFile()));
    }

    @Test
    void reportsWriteProtectsWorkspaceFiles() {
        assertThrows(IOException.class, () -> Reports.write(dir.resolve("gym.db"), "overwrite"));
        assertThrows(IOException.class, () -> Reports.write(dir.resolve("live-settings.properties"), "overwrite"));
        assertThrows(IOException.class, () -> Reports.write(dir.resolve("application.lock"), "overwrite"));
    }

    @Test
    void restrictOwnerOnlyAppliesPosixPermissionsSafelyAcrossPlatforms() throws Exception {
        Path sub = dir.resolve("restricted");
        Files.createDirectories(sub);
        Path file = sub.resolve("secret.db");
        Files.writeString(file, "sqlite");
        SqliteDatabase.restrictOwnerOnly(sub);
        SqliteDatabase.restrictOwnerOnly(file);
        FileGymStore secured = TestWorkspaces.live(dir.resolve("secured-ws"));
        new GymService(secured, CLOCK, new GymData()).saveMember("Protected User", "9711111111", "");
        var backup = secured.createBackup(BackupEntry.Kind.MANUAL);
        var exported = secured.exportBackupCopy(dir.resolve("exported-copy.db"));
        if (java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rwx------", java.nio.file.attribute.PosixFilePermissions.toString(
                    Files.getPosixFilePermissions(sub)));
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(
                    Files.getPosixFilePermissions(file)));
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(
                    Files.getPosixFilePermissions(secured.databaseFile())));
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(
                    Files.getPosixFilePermissions(backup.file())));
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(
                    Files.getPosixFilePermissions(exported.file())));
        }
    }
}
