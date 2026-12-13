package in.ironline.persistence;

import in.ironline.model.*;
import in.ironline.service.DemoData;
import in.ironline.service.GymService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.ObjectOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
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

        FileGymStore liveStore = new FileGymStore(dir, false);
        GymData migratedLive = liveStore.load();
        assertNotNull(migratedLive);
        assertTrue(SqliteDatabase.equivalent(liveLegacy, migratedLive));
        assertArrayEquals(liveSerOriginal, Files.readAllBytes(liveSer), "Original gym.ser must remain untouched");
        assertFalse(Files.exists(staleTmp), "Stale migration temp files should be cleaned up cleanly");
        assertTrue(Files.isRegularFile(dir.resolve("gym.db")));
        assertFalse(Files.exists(dir.resolve("demo.db")), "Live migration must not touch Demo database");

        FileGymStore demoStore = new FileGymStore(dir, true);
        GymData migratedDemo = demoStore.load();
        assertNotNull(migratedDemo);
        assertTrue(SqliteDatabase.equivalent(demoLegacy, migratedDemo));
        assertArrayEquals(demoSerOriginal, Files.readAllBytes(demoSer), "Original demo.ser must remain untouched");
        assertTrue(Files.isRegularFile(dir.resolve("demo.db")));

        // Subsequent opens load cleanly from SQLite even with legacy archives intact.
        assertTrue(SqliteDatabase.equivalent(liveLegacy, new FileGymStore(dir, false).load()));
    }

    @Test
    void failedLegacyMigrationCreatesNoEmptyDatabaseAndAllowsSafeRetry() throws Exception {
        Path legacy = dir.resolve("gym.ser");
        Files.writeString(legacy, "corrupt-legacy-bytes", StandardCharsets.UTF_8);
        byte[] before = Files.readAllBytes(legacy);

        FileGymStore store = new FileGymStore(dir, false);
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
        FileGymStore store = new FileGymStore(dir, false);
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

        // Recover cleanly from verified local backup.
        BackupEntry latest = store.listBackups().getFirst();
        GymData restored = store.restoreBackup(latest.file());
        assertEquals(1, restored.members().size());
        assertEquals("Asha", restored.members().getFirst().name());
        assertEquals("Asha", new FileGymStore(dir, false).load().members().getFirst().name());
    }

    @Test
    void rollingBackupsPruneAutoSnapshotsWhilePreservingManualAndSafetyBackups() throws Exception {
        FileGymStore store = new FileGymStore(dir, false);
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
                        .members().size());
    }

    @Test
    void backupRestoreValidatesChecksumsPreventsCrossWorkspaceMixupAndTakesSafetySnapshot() throws Exception {
        FileGymStore liveStore = new FileGymStore(dir, false);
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
        assertTrue(crossWorkspace.getMessage().contains("cannot be restored"));

        // Tampered backup or checksum must be rejected without changing active workspace.
        Path tampered = dir.resolve("usb-export").resolve("tampered.db");
        Files.copy(exported, tampered);
        Files.writeString(tampered.resolveSibling("tampered.db.sha256"),
                "0000000000000000000000000000000000000000000000000000000000000000  tampered.db\n");
        assertThrows(IOException.class, () -> liveStore.restoreBackup(tampered));
        assertEquals(2, liveStore.load().members().size());

        // Valid restore reverts to 1 member while saving a safety backup of the 2-member state.
        GymData restored = liveStore.restoreBackup(exported);
        assertEquals(1, restored.members().size());
        assertEquals("First Member", restored.members().getFirst().name());
        List<BackupEntry> afterRestore = liveStore.listBackups();
        assertTrue(afterRestore.stream().anyMatch(e -> e.kind() == BackupEntry.Kind.SAFETY));
        BackupEntry preRestoreSafety = afterRestore.stream()
                .filter(e -> e.kind() == BackupEntry.Kind.SAFETY).findFirst().orElseThrow();
        assertEquals(2, liveStore.validateBackup(preRestoreSafety.file()).members().size());
    }

    @Test
    void schemaVersioningRejectsNewerVersionsAndFailedBackupDestinationLeavesDbIntact() throws Exception {
        FileGymStore store = new FileGymStore(dir, false);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Schema Guard", "9200000001", "");

        // Simulate export/backup targeting an impossible destination (file instead of parent directory).
        Path blockerFile = dir.resolve("not-a-directory");
        Files.writeString(blockerFile, "file", StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> store.exportBackupCopy(blockerFile.resolve("out.db")));
        assertEquals(1, store.load().members().size());

        // Simulate a database written by a future GymStack release (schema v99).
        try (Connection conn = SqliteDatabase.open(store.databaseFile(), false);
             Statement st = conn.createStatement()) {
            st.execute("PRAGMA user_version = 99");
        }
        IOException newerVersion = assertThrows(IOException.class, store::load);
        assertTrue(newerVersion.getMessage().contains("schema v99"));
        assertThrows(IOException.class, () -> store.save(new GymData()));
    }
}
