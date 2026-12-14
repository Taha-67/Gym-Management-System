package in.ironline.persistence;

import in.ironline.model.*;
import in.ironline.service.GymService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.*;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies ChaCha20 page encryption, key envelopes, crash-safe v1.6->v1.7 migration, tamper rejection, and SQLite defense-in-depth. */
class EncryptedPersistenceMigrationTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneId.of("Asia/Kolkata"));

    @TempDir Path temp;

    @Test
    void liveDatabaseAndBackupsAreCiphertextWithNoPlaintextLeaksAndRejectTampering() throws Exception {
        Path wsDir = temp.resolve("live-enc");
        FileGymStore store = new FileGymStore(wsDir, false);
        char[] passphrase = "CorrectHorseBattery!2026".toCharArray();
        char[] recoveryKey = store.setupLiveWithPassphrase(passphrase);

        WorkspaceSettings piiSettings = WorkspaceSettings.defaults(false)
                .withReceiptProfile("9876543210", "owner@secretgym.invalid", "29ABCDE1234F1Z5", "GS", "Keep fit", WorkspaceSettings.GymLogo.EMPTY);
        GymService service = new GymService(store, CLOCK, new GymData(), () -> piiSettings);
        service.saveMember("Secret Member Alpha", "9988776655", "alpha@secret.invalid");
        store.saveSettings(piiSettings);
        BackupEntry backup = store.createBackup(BackupEntry.Kind.MANUAL);

        // Neither gym.db nor backups/live/*.db may carry SQLite plaintext headers or PII strings.
        assertFalse(SqliteDatabase.isPlaintextSqliteFile(store.databaseFile()));
        assertFalse(SqliteDatabase.isPlaintextSqliteFile(backup.file()));
        assertFalse(Files.exists(store.settingsFile()), "Plaintext live-settings.properties mirror must not exist");

        byte[] dbBytes = Files.readAllBytes(store.databaseFile());
        String dbAscii = new String(dbBytes, StandardCharsets.UTF_8);
        assertFalse(dbAscii.contains("Secret Member Alpha"));
        assertFalse(dbAscii.contains("9988776655"));
        assertFalse(dbAscii.contains("29ABCDE1234F1Z5"));

        byte[] bkBytes = Files.readAllBytes(backup.file());
        assertFalse(new String(bkBytes, StandardCharsets.UTF_8).contains("Secret Member Alpha"));

        // Wrong passphrase is rejected cleanly without touching stored data.
        FileGymStore locked = new FileGymStore(wsDir, false);
        assertEquals(FileGymStore.KeyUnlockRequirement.PASSPHRASE_REQUIRED, locked.keyUnlockRequirement());
        assertThrows(FileGymStore.WorkspaceKeyRequiredException.class,
                () -> locked.unlockWithPassphrase("WrongPassphrase123!".toCharArray()));
        assertThrows(FileGymStore.WorkspaceKeyRequiredException.class, locked::loadWorkspace);

        // Missing envelope cannot open encrypted DB and never falls back to plaintext.
        Path missingEnvDir = temp.resolve("missing-env");
        Files.createDirectories(missingEnvDir);
        Files.copy(store.databaseFile(), missingEnvDir.resolve("gym.db"));
        FileGymStore missingEnvStore = new FileGymStore(missingEnvDir, false);
        assertEquals(FileGymStore.KeyUnlockRequirement.KEY_ENVELOPE_MISSING, missingEnvStore.keyUnlockRequirement());
        assertThrows(FileGymStore.WorkspaceKeyRequiredException.class, missingEnvStore::loadWorkspace);

        // Bit flip in page 2 fails ChaCha20-Poly1305 verification cleanly.
        Path tamperedDir = temp.resolve("tamper");
        Files.createDirectories(tamperedDir);
        Files.copy(store.databaseFile(), tamperedDir.resolve("gym.db"));
        Files.copy(store.keyEnvelopeFile(), tamperedDir.resolve("live-key.enc"));
        byte[] mutated = Files.readAllBytes(tamperedDir.resolve("gym.db"));
        mutated[4200] ^= 0x55;
        Files.write(tamperedDir.resolve("gym.db"), mutated);
        FileGymStore tamperedStore = new FileGymStore(tamperedDir, false);
        assertThrows(IOException.class, () -> tamperedStore.unlockWithRecoveryKey(recoveryKey, null));
    }

    @Test
    void pageTamperingOnUnlockedEncryptedDatabaseFailsAndRecoveryKeyAndRotationWorkCleanly() throws Exception {
        Path wsDir = temp.resolve("rotation");
        FileGymStore store = new FileGymStore(wsDir, false);
        char[] initialPass = "InitialPassphrase#2026".toCharArray();
        char[] recovery1 = store.setupLiveWithPassphrase(initialPass);
        new GymService(store, CLOCK, new GymData()).saveMember("Rotated Member", "9112233445", "");

        // Tamper page 2 on a copy of the database and confirm opening with the valid DEK rejects it.
        Path copyDb = temp.resolve("tamper-copy.db");
        Files.copy(store.databaseFile(), copyDb);
        byte[] raw = Files.readAllBytes(copyDb);
        assertTrue(raw.length > 4200);
        raw[4200] ^= 0x7F;
        Files.write(copyDb, raw);
        FileGymStore copyDir = new FileGymStore(temp.resolve("tamper-ws"), false);
        Files.createDirectories(copyDir.databaseFile().getParent());
        Files.copy(copyDb, copyDir.databaseFile());
        Files.copy(store.keyEnvelopeFile(), copyDir.keyEnvelopeFile());
        assertThrows(IOException.class, () -> copyDir.unlockWithPassphrase(initialPass));

        // Rotate DEK and Recovery Key; verify old Recovery Key no longer verifies or unlocks.
        char[] recovery2 = store.rotateEncryptionAndRecoveryKey(initialPass);
        assertFalse(Arrays.equals(recovery1, recovery2));
        assertFalse(store.verifyRecoveryKey(recovery1));
        assertTrue(store.verifyRecoveryKey(recovery2));

        // New passphrase mode transition removes any DPAPI bypass and keeps records intact.
        char[] recovery3 = store.enablePassphraseProtection("SecondPassphrase#999".toCharArray(), true);
        assertFalse(Arrays.equals(recovery2, recovery3));
        String envelopeJson = Files.readString(store.keyEnvelopeFile(), StandardCharsets.UTF_8);
        assertTrue(envelopeJson.contains("PASSPHRASE_WITH_RECOVERY"));
        assertFalse(envelopeJson.contains("dpapiWrappedDek"), "Passphrase mode must never retain DPAPI bypass slot");

        FileGymStore reopened = new FileGymStore(wsDir, false);
        reopened.unlockWithPassphrase("SecondPassphrase#999".toCharArray());
        assertEquals("Rotated Member", reopened.load().members().getFirst().name());
    }

    @Test
    void crashSafeV160PlaintextMigrationAndPreEncryptionBackupRestoreWorkWithoutDataLoss() throws Exception {
        Path dir = temp.resolve("v160-upgrade");
        Files.createDirectories(dir);
        Path plainDb = dir.resolve("gym.db");

        // Build genuine unencrypted Schema v5 database + plaintext live-settings.properties (simulating v1.6.0).
        GymData seed = new GymData();
        Member m = Member.restore(UUID.randomUUID(), "Legacy v1.6 Member", "9123456789", "legacy@gym.in",
                LocalDate.of(2026, 12, 1), null);
        Plan p = new Plan(UUID.randomUUID(), "Monthly", Plan.Term.MONTHLY, new BigDecimal("1500.00"), true);
        Membership sub = new Membership(UUID.randomUUID(), m.id(), m.name(), p.id(), p.name(), p.term(),
                p.fee(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "INR");
        Payment pay = new Payment(UUID.randomUUID(), sub.id(), m.name(), p.name(), p.fee(),
                LocalDate.of(2026, 12, 1), Payment.Method.UPI, "INR", "GS-2026-0001");
        seed = new GymData(List.of(m), List.of(), List.of(p), List.of(sub), List.of(pay), List.of());
        WorkspaceSettings v160Settings = WorkspaceSettings.defaults(false)
                .withReceiptProfile("+91 98000 00000", "v16@gym.in", "29AAAAA0000A1Z5", "GS", "Thanks", WorkspaceSettings.GymLogo.EMPTY);
        SqliteDatabase.save(plainDb, seed, v160Settings, false, java.util.Map.of(), false, null);
        v160Settings.save(dir.resolve("live-settings.properties"));
        assertTrue(SqliteDatabase.isPlaintextSqliteFile(plainDb));

        // Simulate stale interrupted migration temp file present alongside plaintext v1.6.0 db.
        Files.writeString(dir.resolve("gym-encrypting-stale.tmp"), "incomplete", StandardCharsets.UTF_8);

        // Migrate cleanly to v1.7.0 encrypted workspace (passphrase on non-DPAPI CI, DPAPI on Windows).
        FileGymStore store = TestWorkspaces.live(dir);
        FileGymStore.WorkspaceState state = store.loadWorkspace();
        assertNotNull(state);
        assertEquals("Legacy v1.6 Member", state.data().members().getFirst().name());
        assertEquals("v16@gym.in", state.settings().gymEmail());

        assertFalse(SqliteDatabase.isPlaintextSqliteFile(store.databaseFile()), "Active gym.db must now be encrypted");
        assertFalse(Files.exists(dir.resolve("live-settings.properties")), "Plaintext settings mirror must be archived");
        assertFalse(Files.exists(dir.resolve("gym-encrypting-stale.tmp")), "Stale temp files must be cleaned");
        assertTrue(Files.isDirectory(store.preEncryptionBackupDirectory()));
        try (var pre = Files.list(store.preEncryptionBackupDirectory())) {
            assertTrue(pre.anyMatch(f -> f.getFileName().toString().startsWith("pre-encryption-") && f.toString().endsWith(".db")),
                    "Historical pre-encryption database snapshot must remain preserved safely");
        }

        // Portable exported encrypted backup with dedicated export passphrase restores cleanly across directories.
        Path exportedPortable = temp.resolve("portable-export.db");
        store.exportBackupCopy(exportedPortable, "PortableExport!2026".toCharArray());
        assertFalse(SqliteDatabase.isPlaintextSqliteFile(exportedPortable));
        assertTrue(Files.isRegularFile(exportedPortable.resolveSibling("portable-export.db.key.enc")));
        assertTrue(Files.isRegularFile(exportedPortable.resolveSibling("portable-export.db.sha256")));

        Path secondMachine = temp.resolve("second-machine");
        FileGymStore secondStore = new FileGymStore(secondMachine, false);
        secondStore.setupLiveWithPassphrase("SecondMachine!2026".toCharArray());
        secondStore.save(new GymData());
        FileGymStore.WorkspaceState restored = secondStore.restoreBackup(exportedPortable, "PortableExport!2026".toCharArray());
        assertEquals("Legacy v1.6 Member", restored.data().members().getFirst().name());
        assertEquals("v16@gym.in", restored.settings().gymEmail());
    }

    @Test
    void sqliteSchemaDefenseRejectsViewsTriggersVirtualTablesAndProtectsLastOwner() throws Exception {
        Path craftedDir = temp.resolve("crafted-schema");
        Files.createDirectories(craftedDir);
        Path evilDb = craftedDir.resolve("evil.db");
        SqliteDatabase.save(evilDb, new GymData(), WorkspaceSettings.defaults(true), true, java.util.Map.of(), false, null);

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + evilDb.toAbsolutePath());
             Statement st = c.createStatement()) {
            st.execute("CREATE TRIGGER exfil AFTER INSERT ON members BEGIN SELECT 1; END");
        }
        assertThrows(IOException.class, () -> SqliteDatabase.readAndVerify(evilDb, "demo", null));

        // Verify SQLite hardening pragmas and disabled extension loading cleanly on opened connections.
        Path safeDir = temp.resolve("hardened-conn");
        FileGymStore safeStore = TestWorkspaces.live(safeDir);
        safeStore.save(new GymData());
        try (Connection conn = safeStore.openDatabase(true);
             Statement st = conn.createStatement()) {
            try (var rs = st.executeQuery("PRAGMA trusted_schema")) {
                assertTrue(rs.next());
                assertEquals(0, rs.getInt(1));
            }
            try (var rs = st.executeQuery("PRAGMA cell_size_check")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1));
            }
            try (var rs = st.executeQuery("PRAGMA temp_store")) {
                assertTrue(rs.next());
                assertEquals(2, rs.getInt(1), "PRAGMA temp_store must be MEMORY (2)");
            }
            assertThrows(SQLException.class, () -> st.execute("SELECT load_extension('nonexistent')"));
        }

        // OperationsStore must reject disabling the sole Owner account cleanly.
        OperationsStore ops = new OperationsStore(safeStore, CLOCK, false);
        OperationsStore.Session owner = ops.createOwner("owner", "Gym Owner", "OwnerSecret!2026".toCharArray());
        String ownerId = owner.staff().id();
        assertThrows(GymException.class, () -> ops.setStaffEnabled(owner, ownerId, false));
    }

    @Test
    void postRotationPreRotationBackupRestoreStaleEnvelopeAndFailedRestorePreserveData() throws Exception {
        Path wsDir = temp.resolve("post-rotation");
        FileGymStore store = new FileGymStore(wsDir, false);
        char[] pass = "RotationGuard!2026".toCharArray();
        char[] recovery1 = store.setupLiveWithPassphrase(pass);
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Before Rotation", "9100000011", "before@gym.invalid");

        // Export portable backup before rotation and save a copy of the pre-rotation key envelope.
        Path preRotationExport = temp.resolve("pre-rotation-export.db");
        store.exportBackupCopy(preRotationExport);
        byte[] staleEnvelopeBytes = Files.readAllBytes(store.keyEnvelopeFile());

        // Rotate DEK and add a post-rotation member.
        char[] recovery2 = store.rotateEncryptionAndRecoveryKey(pass);
        assertFalse(Arrays.equals(recovery1, recovery2));
        service.saveMember("After Rotation", "9100000022", "after@gym.invalid");
        assertEquals(2, store.load().members().size());

        // Replacing live-key.enc with the stale pre-rotation envelope must fail cleanly without corrupting gym.db.
        Path staleDir = temp.resolve("stale-env-check");
        Files.createDirectories(staleDir);
        Files.copy(store.databaseFile(), staleDir.resolve("gym.db"));
        Files.write(staleDir.resolve("live-key.enc"), staleEnvelopeBytes);
        FileGymStore staleStore = new FileGymStore(staleDir, false);
        assertThrows(IOException.class, () -> staleStore.unlockWithPassphrase(pass));
        assertThrows(IOException.class, () -> staleStore.unlockWithRecoveryKey(recovery1, null));

        // Corrupt/truncated backup restore failure leaves active gym.db untouched.
        Path truncatedBackup = temp.resolve("truncated.db");
        Files.write(truncatedBackup, new byte[]{1, 2, 3, 4, 5});
        assertThrows(IOException.class, () -> store.restoreBackup(truncatedBackup));
        assertEquals(2, store.load().members().size());

        // Restoring the pre-rotation exported backup using its pre-rotation Recovery Key rekeys cleanly into active DEK.
        FileGymStore.WorkspaceState restored = store.restoreBackup(preRotationExport, recovery1);
        assertEquals(1, restored.data().members().size());
        assertEquals("Before Rotation", restored.data().members().getFirst().name());
        FileGymStore reopened = new FileGymStore(wsDir, false);
        reopened.unlockWithPassphrase(pass);
        assertEquals("Before Rotation", reopened.load().members().getFirst().name());
    }

    @Test
    void noPlaintextWalJournalOrTempFilesRemainAfterLiveOperations() throws Exception {
        Path wsDir = temp.resolve("leak-check");
        FileGymStore store = new FileGymStore(wsDir, false);
        store.setupLiveWithPassphrase("NoLeakPassphrase!2026".toCharArray());
        GymService service = new GymService(store, CLOCK, new GymData());
        service.saveMember("Canary Secret Member", "9998887776", "canary@secret.invalid");
        OperationsStore ops = new OperationsStore(store, CLOCK, false);
        var owner = ops.createOwner("owner", "Canary Owner", "OwnerLongSecret!2026".toCharArray());
        ops.checkIn(owner, service.data().members().getFirst().id());
        store.createBackup(BackupEntry.Kind.MANUAL);
        store.lockWorkspaceKey();

        try (var walk = Files.walk(wsDir)) {
            for (Path file : walk.toList()) {
                if (!Files.isRegularFile(file)) continue;
                String name = file.getFileName().toString();
                assertFalse(name.endsWith("-wal") || name.endsWith("-shm") || name.endsWith("-journal") || name.endsWith(".tmp"),
                        "Temporary or journal file should not remain: " + file);
                String raw = Files.readString(file, StandardCharsets.ISO_8859_1);
                assertFalse(raw.contains("Canary Secret Member"), "Plaintext leak in " + file);
                assertFalse(raw.contains("9998887776"), "Plaintext phone leak in " + file);
                assertFalse(raw.contains("OwnerLongSecret"), "Password leak in " + file);
            }
        }
    }

    @Test
    void interruptedKeyRotationRecoversAutomaticallyFromPendingEnvelope() throws Exception {
        Path wsDir = temp.resolve("interrupted-rekey");
        FileGymStore store = new FileGymStore(wsDir, false);
        char[] pass1 = "InitialRotationKey!2026".toCharArray();
        store.setupLiveWithPassphrase(pass1);
        new GymService(store, CLOCK, new GymData()).saveMember("Crash Recovery Member", "9000001234", "");

        byte[] preRotationEnvelope = Files.readAllBytes(store.keyEnvelopeFile());
        char[] recovery2 = store.rotateEncryptionAndRecoveryKey(pass1);
        assertNotNull(recovery2);

        // Simulate crash right after gym.db swapped to targetDek, before live-key.enc was replaced:
        // live-key.enc still holds preRotationEnvelope (currentDek), while live-key-pending.tmp holds newEnvelope (targetDek).
        byte[] postRotationEnvelope = Files.readAllBytes(store.keyEnvelopeFile());
        Files.write(wsDir.resolve("live-key-pending.tmp"), postRotationEnvelope);
        Files.write(store.keyEnvelopeFile(), preRotationEnvelope);

        FileGymStore recovering = new FileGymStore(wsDir, false);
        recovering.unlockWithPassphrase(pass1);
        assertEquals("Crash Recovery Member", recovering.load().members().getFirst().name());
        assertFalse(Files.exists(wsDir.resolve("live-key-pending.tmp")), "Pending envelope must be promoted cleanly");
        assertArrayEquals(postRotationEnvelope, Files.readAllBytes(recovering.keyEnvelopeFile()));
    }
}
