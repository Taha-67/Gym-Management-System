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
        assertEquals(1, operations.visits(session, null, null, true).size());
        store.reset(DemoData.create(LocalDate.of(2026, 12, 14)));
        assertTrue(operations.needsOwner());
        assertThrows(GymException.class, () -> operations.visits(session, null, null, true));
    }

    @Test
    void operationsStayScopedToWorkspaceAndRespectRolesAndBackups() throws Exception {
        var demo = new FileGymStore(temp, true);
        var live = new FileGymStore(temp, false);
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
}
