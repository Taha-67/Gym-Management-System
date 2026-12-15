package in.ironline.persistence;

import in.ironline.model.GymData;
import in.ironline.model.GymException;
import in.ironline.service.DemoData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class OperationsStoreTest {
    @TempDir Path temp;
    private static final Instant NOW = Instant.parse("2026-12-13T09:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void migratesV4WithSafetyCopyAndResetsDemoOperationsAtomically() throws Exception {
        var store = new FileGymStore(temp, true);
        GymData sample = DemoData.create(LocalDate.of(2026, 12, 13));
        store.save(sample);
        try (var connection = SqliteDatabase.open(store.databaseFile(), false); var sql = connection.createStatement()) {
            sql.execute("DROP TABLE operations_schedule");
            sql.execute("DROP TABLE operations_visits");
            sql.execute("DROP TABLE operations_audit");
            sql.execute("DROP TABLE operations_staff");
            sql.execute("PRAGMA user_version = 4");
            sql.execute("UPDATE metadata SET value = '4' WHERE key = 'schema_version'");
        }

        assertEquals(sample.members().stream().map(member -> member.id()).toList(),
                store.load().members().stream().map(member -> member.id()).toList());
        var safety = store.listBackups().stream().filter(entry -> entry.kind() == BackupEntry.Kind.SAFETY).findFirst().orElseThrow();
        assertEquals(4, SqliteDatabase.readAndVerify(safety.file(), "demo").schemaVersion());
        var operations = new OperationsStore(store, CLOCK, true);
        operations.initializeDemo(LocalDate.of(2026, 12, 13), ZoneOffset.UTC);
        var session = operations.demoSession(OperationsStore.Role.OWNER);
        assertEquals(3, operations.visits(session, null, null, true).size());
        store.reset(DemoData.create(LocalDate.of(2026, 12, 14)));
        assertTrue(operations.needsOwner());
        assertThrows(GymException.class, () -> operations.visits(session, null, null, true));
    }

    @Test
    void checkInHonorsFreezeAndCancellationWhileKeepingVisitHistory() throws Exception {
        var store = new FileGymStore(temp, true);
        var service = new in.ironline.service.GymService(store, CLOCK, new GymData());
        service.saveMember("Synthetic Member", "0000000001", "");
        var member = service.data().members().getFirst().id();
        service.savePlan(null, "Fixture", in.ironline.model.Plan.Term.MONTHLY, java.math.BigDecimal.TEN, true);
        var plan = service.data().plans().getFirst().id();
        service.startMembership(member, plan, service.today());
        var term = service.data().memberships().getFirst().id();
        var operations = new OperationsStore(store, CLOCK, true);
        var owner = operations.createOwner("owner", "Sample owner", "synthetic passphrase".toCharArray());
        operations.checkIn(owner, member);
        var visit = operations.visits(owner, null, null, true).getFirst();
        service.freezeMembership(term, service.today(), service.today());
        operations.checkOut(owner, visit.id());
        assertTrue(assertThrows(GymException.class, () -> operations.checkIn(owner, member))
                .getMessage().contains("frozen"));
        service.cancelMembership(term);
        assertTrue(assertThrows(GymException.class, () -> operations.checkIn(owner, member))
                .getMessage().contains("cancelled"));
        service.renewMembership(term, plan);
        operations.checkIn(owner, member);
        assertEquals(2, operations.visits(owner, NOW.minusSeconds(1), NOW.plusSeconds(1), false).size());
    }

    @Test
    void operationsStayScopedToWorkspaceAndRespectRolesAndBackups() throws Exception {
        var demo = new FileGymStore(temp, true);
        var live = TestWorkspaces.live(temp);
        GymData sample = DemoData.create(LocalDate.of(2026, 12, 13));
        demo.save(sample);
        live.save(new GymData());
        var operations = new OperationsStore(demo, CLOCK, true);
        var other = new OperationsStore(live, CLOCK, false);
        assertTrue(operations.needsOwner());
        var firstBackup = demo.ensureRollingBackup();
        char[] secret = "synthetic passphrase".toCharArray();
        var member = sample.members().getFirst().id();
        var trainer = sample.trainers().getFirst().id();
        try {
            var owner = operations.createOwner("owner", "Sample owner", secret);
            assertThrows(GymException.class, () -> operations.createOwner("other", "Second owner", secret));
            assertThrows(GymException.class, () -> operations.signIn("owner", "wrong password".toCharArray()));
            operations.addStaff(owner, "desk", "Sample desk", OperationsStore.Role.FRONT_DESK, null, secret);
            operations.addStaff(owner, "coach", "Sample coach", OperationsStore.Role.TRAINER, trainer, secret);
            var coach = operations.signIn("COACH", secret);
            var desk = operations.signIn("desk", secret);
            assertTrue(other.needsOwner());
            assertThrows(GymException.class, () -> other.checkIn(owner, member));
            assertThrows(GymException.class, () -> operations.checkIn(coach, member));
            assertThrows(GymException.class, () -> operations.staff(desk));
            assertThrows(GymException.class, () -> operations.requireRenewalAccess(coach));
            operations.requireRenewalAccess(desk);
            operations.checkIn(desk, member);
            assertThrows(GymException.class, () -> operations.checkIn(desk, member));
            var open = operations.visits(desk, null, null, true).getFirst();
            operations.checkOut(desk, open.id());
            assertThrows(GymException.class, () -> operations.checkOut(desk, open.id()));
            assertEquals(NOW, operations.visits(desk, NOW, NOW.plusSeconds(60), false).getFirst().checkedOut());
            operations.schedule(desk, trainer, NOW, NOW.plusSeconds(3600), OperationsStore.Availability.AVAILABLE);
            assertThrows(GymException.class, () -> operations.schedule(desk, trainer, NOW.plusSeconds(60),
                    NOW.plusSeconds(7200), OperationsStore.Availability.UNAVAILABLE));
            operations.schedule(desk, sample.trainers().get(1).id(), NOW, NOW.plusSeconds(3600),
                    OperationsStore.Availability.UNAVAILABLE);
            assertEquals(1, operations.schedule(coach, NOW, NOW.plusSeconds(1)).size());
            assertEquals(2, operations.schedule(desk, NOW, NOW.plusSeconds(1)).size());
            assertEquals(7, operations.activity(owner, NOW, NOW.plusSeconds(1)).size());
            operations.setStaffEnabled(owner, coach.staff().id(), false);
            assertThrows(GymException.class, () -> operations.schedule(coach, NOW, NOW.plusSeconds(1)));
            assertThrows(GymException.class, () -> operations.signIn("coach", secret));
            assertNotEquals(firstBackup.file(), demo.ensureRollingBackup().file());
            var reopened = new OperationsStore(demo, CLOCK, true);
            var signedBackIn = reopened.signIn("owner", secret);
            demo.save(demo.load());
            assertEquals(8, reopened.activity(signedBackIn, NOW, NOW.plusSeconds(1)).size());
            reopened.signOut(signedBackIn);
            assertThrows(GymException.class, () -> reopened.activity(signedBackIn, NOW, NOW.plusSeconds(1)));
        } finally {
            Arrays.fill(secret, '\0');
        }
    }

    @Test
    void expiresIdleAndMaxSessionsAndRotatesStaffPasswords() throws Exception {
        var live = TestWorkspaces.live(temp);
        live.save(new GymData());
        var now = new java.util.concurrent.atomic.AtomicReference<>(NOW);
        Clock mutableClock = new Clock() {
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        var operations = new OperationsStore(live, mutableClock, false);
        char[] initial = "initial passphrase".toCharArray();
        char[] rotated = "rotated passphrase".toCharArray();
        char[] reset = "reset desk passphrase".toCharArray();
        try {
            var owner = operations.createOwner("owner", "Sample owner", initial);
            operations.addStaff(owner, "desk", "Sample desk", OperationsStore.Role.FRONT_DESK, null, initial);
            var desk = operations.signIn("desk", initial);
            var deskConcurrent = operations.signIn("desk", initial);

            assertThrows(GymException.class, () -> operations.changePassword(desk, "wrong current pass".toCharArray(), rotated));
            operations.changePassword(desk, initial, rotated);
            // Active caller session stays valid after self-service rotation, while older session is revoked.
            operations.requireRenewalAccess(desk);
            assertThrows(GymException.class, () -> operations.requireRenewalAccess(deskConcurrent));
            assertThrows(GymException.class, () -> operations.signIn("desk", initial));
            var deskReauth = operations.signIn("desk", rotated);
            assertTrue(operations.isSessionValid(deskReauth));

            assertThrows(GymException.class, () -> operations.resetStaffPassword(deskReauth, desk.staff().id(), reset));
            operations.resetStaffPassword(owner, desk.staff().id(), reset);
            // Owner password reset immediately invalidates any prior active sessions for that staff member.
            assertThrows(GymException.class, () -> operations.requireRenewalAccess(deskReauth));
            assertThrows(GymException.class, () -> operations.requireRenewalAccess(desk));
            assertThrows(GymException.class, () -> operations.signIn("desk", rotated));
            var deskReset = operations.signIn("desk", reset);
            operations.auditIfProtected(owner, "Workspace audit check", "Live workspace");
            assertTrue(operations.isSessionValid(deskReset));

            // Keep owner active at 20-minute intervals, then expire idle desk session after 31 minutes.
            now.set(NOW.plusSeconds(20 * 60));
            operations.requireOwnerAccess(owner);
            now.set(NOW.plusSeconds(31 * 60));
            assertFalse(operations.isSessionValid(deskReset));
            assertThrows(GymException.class, () -> operations.requireRenewalAccess(deskReset));
            assertTrue(operations.isSessionValid(owner));

            // Exceed max 12-hour session lifetime even with activity.
            now.set(NOW.plusSeconds(12 * 3600 + 60));
            assertFalse(operations.isSessionValid(owner));
            assertThrows(GymException.class, () -> operations.requireOwnerAccess(owner));
        } finally {
            Arrays.fill(initial, '\0');
            Arrays.fill(rotated, '\0');
            Arrays.fill(reset, '\0');
        }
    }

    @Test
    void signInThrottlingPersistsAcrossRestartsWithBoundedCooldownAndResetsCleanly() throws Exception {
        var live = TestWorkspaces.live(temp.resolve("throttle"));
        live.save(new GymData());
        var now = new java.util.concurrent.atomic.AtomicReference<>(NOW);
        Clock mutableClock = new Clock() {
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        char[] validPass = "owner-strong-passphrase".toCharArray();
        char[] wrongPass = "wrong-passphrase-123".toCharArray();
        try {
            var ops1 = new OperationsStore(live, mutableClock, false);
            ops1.createOwner("owner", "Owner", validPass);

            for (int i = 0; i < 5; i++) {
                assertThrows(GymException.class, () -> ops1.signIn("owner", wrongPass));
            }
            // Recreate store (simulates restarting application): cooldown MUST still block immediate attempt.
            var restarted = new OperationsStore(live, mutableClock, false);
            GymException blocked = assertThrows(GymException.class, () -> restarted.signIn("owner", validPass));
            assertTrue(blocked.getMessage().contains("Wait"));

            // Wait out initial 30s cooldown -> succeeds and clears persisted failure state.
            now.set(NOW.plusSeconds(31));
            var authenticated = restarted.signIn("owner", validPass);
            assertNotNull(authenticated);

            // Push failure counter to max threshold (>=15) advancing past intermediate cooldowns -> capped at 15 min max.
            var ops2 = new OperationsStore(live, mutableClock, false);
            for (int i = 0; i < 15; i++) {
                now.set(now.get().plusSeconds(310));
                assertThrows(GymException.class, () -> ops2.signIn("owner", wrongPass));
            }
            assertThrows(GymException.class, () -> ops2.signIn("owner", validPass));
            now.set(now.get().plusSeconds(OperationsStore.MAX_LOCKOUT_MILLIS / 1000 + 1));
            assertNotNull(ops2.signIn("owner", validPass));
        } finally {
            Arrays.fill(validPass, '\0');
            Arrays.fill(wrongPass, '\0');
        }
    }
}
