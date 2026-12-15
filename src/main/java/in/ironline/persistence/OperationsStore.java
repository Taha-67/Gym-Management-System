package in.ironline.persistence;

import in.ironline.model.GymException;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

public final class OperationsStore {
    public enum Role {
        OWNER("Owner"), FRONT_DESK("Front desk"), TRAINER("Trainer");

        private final String label;
        Role(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public enum Availability { AVAILABLE, UNAVAILABLE }
    public record Staff(String id, String username, String name, Role role, String trainerId, boolean enabled) {}
    public record Visit(String id, String member, Instant checkedIn, Instant checkedOut) {}
    public record Slot(String id, String trainer, Instant starts, Instant ends, Availability availability) {}
    public record Audit(Instant at, String actor, String action, String subject) {}

    public static final long IDLE_TIMEOUT_MILLIS = 30L * 60_000L;
    public static final long MAX_SESSION_MILLIS = 12L * 3600_000L;

    public static final class Session {
        private final OperationsStore workspace;
        private final Staff staff;
        private final long issuedAt;
        private long lastActiveAt;
        private byte[] credentialSalt;
        private boolean valid = true;

        private Session(OperationsStore workspace, Staff staff, byte[] credentialSalt, long now) {
            this.workspace = workspace;
            this.staff = staff;
            this.credentialSalt = credentialSalt == null ? new byte[0] : credentialSalt.clone();
            this.issuedAt = now;
            this.lastActiveAt = now;
        }

        public Staff staff() { return staff; }
        public Instant issuedAt() { return Instant.ofEpochMilli(issuedAt); }
        public Instant lastActiveAt() { return Instant.ofEpochMilli(lastActiveAt); }

        private boolean isExpired(long now) {
            return now - lastActiveAt > IDLE_TIMEOUT_MILLIS || now - issuedAt > MAX_SESSION_MILLIS;
        }

        private void touch(long now) {
            if (now > lastActiveAt) lastActiveAt = now;
        }
    }

    private static final int WORK_FACTOR = 600_000;
    public static final long INITIAL_LOCKOUT_MILLIS = 30_000L;
    public static final long ELEVATED_LOCKOUT_MILLIS = 300_000L;
    public static final long MAX_LOCKOUT_MILLIS = 900_000L;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final FileGymStore store;
    private final Clock clock;
    private final String kind;

    public OperationsStore(FileGymStore store, Clock clock, boolean demo) {
        this.store = Objects.requireNonNull(store);
        this.clock = Objects.requireNonNull(clock);
        this.kind = demo ? "demo" : "live";
    }


    public void initializeDemo(LocalDate day, ZoneId zone) throws IOException, GymException {
        if (!kind.equals("demo")) throw new GymException("Sample accounts are available only in Demo.");
        write(connection -> {
            if (exists(connection, "SELECT 1 FROM operations_staff LIMIT 1")) return null;
            char[] secret = "gymstack-demo-operations".toCharArray();
            try {
                Staff owner = addStaff(connection, "demo.owner", "Demo owner", Role.OWNER, null, secret);
                Staff desk = addStaff(connection, "demo.desk", "Demo front desk", Role.FRONT_DESK, null, secret);
                addStaff(connection, "evening.desk", "Evening front desk", Role.FRONT_DESK, null, secret);
                List<UUID> trainerIds = new ArrayList<>();
                try (var query = command(connection, "SELECT id FROM trainers ORDER BY sort_order LIMIT 4");
                     var rows = query.executeQuery()) {
                    while (rows.next()) trainerIds.add(UUID.fromString(rows.getString(1)));
                }
                if (!trainerIds.isEmpty()) {
                    UUID primary = trainerIds.get(0);
                    addStaff(connection, "demo.trainer", "Demo trainer", Role.TRAINER, primary, secret);
                    String primaryName = entityName(connection, "trainers", primary);
                    execute(connection, "INSERT INTO operations_schedule VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
                            primary, primaryName, demoTime(day, 9, 0, zone), demoTime(day, 11, 0, zone), Availability.AVAILABLE.name());
                    execute(connection, "INSERT INTO operations_schedule VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
                            primary, primaryName, demoTime(day, 14, 0, zone), demoTime(day, 16, 0, zone), Availability.UNAVAILABLE.name());
                }
                if (trainerIds.size() > 2) {
                    UUID third = trainerIds.get(2);
                    String thirdName = entityName(connection, "trainers", third);
                    execute(connection, "INSERT INTO operations_schedule VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
                            third, thirdName, demoTime(day, 10, 0, zone), demoTime(day, 12, 0, zone), Availability.AVAILABLE.name());
                    execute(connection, "INSERT INTO operations_schedule VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
                            third, thirdName, demoTime(day.plusDays(1), 16, 0, zone), demoTime(day.plusDays(1), 18, 0, zone), Availability.AVAILABLE.name());
                }
                if (trainerIds.size() > 3) {
                    UUID fourth = trainerIds.get(3);
                    addStaff(connection, "leena.coach", "Leena Iyer (Coach)", Role.TRAINER, fourth, secret);
                    String fourthName = entityName(connection, "trainers", fourth);
                    execute(connection, "INSERT INTO operations_schedule VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
                            fourth, fourthName, demoTime(day, 15, 0, zone), demoTime(day, 17, 0, zone), Availability.AVAILABLE.name());
                    execute(connection, "INSERT INTO operations_schedule VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
                            fourth, fourthName, demoTime(day.plusDays(1), 8, 0, zone), demoTime(day.plusDays(1), 10, 0, zone), Availability.UNAVAILABLE.name());
                }
                try (var members = command(connection, "SELECT id, name FROM members ORDER BY sort_order LIMIT 8");
                     var rows = members.executeQuery()) {
                    int index = 0;
                    while (rows.next()) {
                        String id = rows.getString(1);
                        String name = rows.getString(2);
                        switch (index++) {
                            case 0 -> insertCompletedVisit(connection, id, name, demoTime(day.minusDays(1), 9, 0, zone), demoTime(day.minusDays(1), 10, 15, zone), desk.id());
                            case 1 -> insertOpenVisit(connection, id, name, demoTime(day, 8, 0, zone), desk.id());
                            case 2 -> insertOpenVisit(connection, id, name, demoTime(day, 8, 25, zone), desk.id());
                            case 3 -> insertCompletedVisit(connection, id, name, demoTime(day.minusDays(2), 17, 30, zone), demoTime(day.minusDays(2), 18, 45, zone), desk.id());
                            case 4 -> insertOpenVisit(connection, id, name, demoTime(day, 9, 10, zone), desk.id());
                            case 5 -> insertCompletedVisit(connection, id, name, demoTime(day.minusDays(3), 7, 15, zone), demoTime(day.minusDays(3), 8, 30, zone), desk.id());
                            case 6 -> insertCompletedVisit(connection, id, name, demoTime(day.minusDays(4), 18, 0, zone), demoTime(day.minusDays(4), 19, 10, zone), desk.id());
                            case 7 -> insertCompletedVisit(connection, id, name, demoTime(day.minusDays(5), 6, 45, zone), demoTime(day.minusDays(5), 7, 55, zone), desk.id());
                        }
                    }
                }
                audit(connection, owner, "Demo operations initialized", "Sample workspace");
                audit(connection, desk, "Morning shift opened", "Front desk · Demo front desk");
                audit(connection, owner, "Trainer schedule published", "Vikram Rao, Aditya Mehta, Leena Iyer");
                audit(connection, desk, "Active floor check-ins synced", "Maya Dutta, Rohan Das, Kabir Saha");
            } finally {
                Arrays.fill(secret, '\0');
            }
            return null;
        });
    }

    private static void insertCompletedVisit(Connection connection, String memberId, String memberName,
                                             long checkedIn, long checkedOut, String staffId) throws SQLException {
        execute(connection, "INSERT INTO operations_visits VALUES (?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), memberId, memberName, checkedIn, checkedOut, staffId, staffId);
    }

    private static void insertOpenVisit(Connection connection, String memberId, String memberName,
                                        long checkedIn, String staffId) throws SQLException {
        execute(connection, """
                INSERT INTO operations_visits(id, member_id, member_name, checked_in, entered_by)
                VALUES (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), memberId, memberName, checkedIn, staffId);
    }

    public Session demoSession(Role role) throws IOException, GymException {
        if (!kind.equals("demo")) throw new GymException("Sample accounts are available only in Demo.");
        return read(connection -> {
            String username = switch (role) {
                case OWNER -> "demo.owner";
                case FRONT_DESK -> "demo.desk";
                case TRAINER -> "demo.trainer";
            };
            try (var query = command(connection, "SELECT * FROM operations_staff WHERE username = ? AND enabled = 1", username);
                 var row = query.executeQuery()) {
                if (!row.next()) throw new GymException("This sample role is unavailable.");
                return new Session(this, staff(row), row.getBytes("salt"), clock.millis());
            }
        });
    }

    private static long demoTime(LocalDate date, int hour, int minute, ZoneId zone) {
        return date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli();
    }

    public boolean needsOwner() throws IOException, GymException {
        return read(connection -> !exists(connection, "SELECT 1 FROM operations_staff LIMIT 1"));
    }

    public Session createOwner(String username, String name, char[] password) throws IOException, GymException {
        return write(connection -> {
            if (exists(connection, "SELECT 1 FROM operations_staff LIMIT 1")) {
                throw new GymException("An owner account already exists.");
            }
            Staff owner = addStaff(connection, username, name, Role.OWNER, null, password);
            audit(connection, owner, "Owner account created", owner.name());
            return new Session(this, owner, staffSalt(connection, owner.id()), clock.millis());
        });
    }

    public synchronized Session signIn(String username, char[] password) throws IOException, GymException {
        long now = clock.millis();
        long[] state = read(connection -> new long[]{
                readMetaLong(connection, "auth_failed_attempts"),
                readMetaLong(connection, "auth_locked_until")
        });
        int failures = (int) Math.max(0, Math.min(Integer.MAX_VALUE, state[0]));
        long lockedUntil = state[1];
        if (lockedUntil > now + MAX_LOCKOUT_MILLIS) {
            lockedUntil = now + MAX_LOCKOUT_MILLIS;
        }
        if (now < lockedUntil) throw new GymException("Wait before trying to sign in again.");
        if (password == null || password.length > 256) throw new GymException("Incorrect username or password.");
        String key = username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
        record Authenticated(Staff staff, byte[] salt) {}
        Authenticated verified = read(connection -> {
            try (var query = command(connection, "SELECT * FROM operations_staff WHERE username = ?", key);
                 var row = query.executeQuery()) {
                boolean present = row.next();
                byte[] salt = present ? row.getBytes("salt") : new byte[16];
                byte[] expected = present ? row.getBytes("password_hash") : new byte[32];
                int iterations = present ? row.getInt("iterations") : WORK_FACTOR;
                boolean matches = MessageDigest.isEqual(expected, hash(password, salt, iterations));
                return present && matches && row.getBoolean("enabled")
                        ? new Authenticated(staff(row), salt)
                        : null;
            }
        });
        if (verified == null) {
            int nextFailures = failures < Integer.MAX_VALUE ? failures + 1 : Integer.MAX_VALUE;
            long cooldown = cooldownMillis(nextFailures);
            long nextLockedUntil = cooldown > 0 ? now + cooldown : 0L;
            write(connection -> {
                writeMetaLong(connection, "auth_failed_attempts", nextFailures);
                writeMetaLong(connection, "auth_locked_until", nextLockedUntil);
                return null;
            });
            throw new GymException("Incorrect username or password.");
        }
        if (failures > 0 || lockedUntil > 0) {
            write(connection -> {
                writeMetaLong(connection, "auth_failed_attempts", 0L);
                writeMetaLong(connection, "auth_locked_until", 0L);
                return null;
            });
        }
        return new Session(this, verified.staff(), verified.salt(), now);
    }

    static long cooldownMillis(int failedAttempts) {
        if (failedAttempts < 5) return 0L;
        if (failedAttempts < 10) return INITIAL_LOCKOUT_MILLIS;
        if (failedAttempts < 15) return ELEVATED_LOCKOUT_MILLIS;
        return MAX_LOCKOUT_MILLIS;
    }

    private static long readMetaLong(Connection connection, String key) throws SQLException {
        try (var query = command(connection, "SELECT value FROM metadata WHERE key = ?", key);
             var row = query.executeQuery()) {
            if (!row.next()) return 0L;
            try {
                return Long.parseLong(row.getString(1));
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
    }

    private static void writeMetaLong(Connection connection, String key, long value) throws SQLException {
        execute(connection, """
                INSERT INTO metadata(key, value) VALUES (?, ?)
                ON CONFLICT(key) DO UPDATE SET value = excluded.value
                """, key, Long.toString(value));
    }

    public void signOut(Session session) {
        if (session != null && session.workspace == this) session.valid = false;
    }

    public List<Staff> staff(Session session) throws IOException, GymException {
        return read(connection -> {
            authorize(connection, session, Role.OWNER);
            try (var query = command(connection, "SELECT * FROM operations_staff ORDER BY display_name, username");
                 var rows = query.executeQuery()) {
                List<Staff> result = new ArrayList<>();
                while (rows.next()) result.add(staff(rows));
                return List.copyOf(result);
            }
        });
    }

    public void addStaff(Session session, String username, String name, Role role, UUID trainer, char[] password)
            throws IOException, GymException {
        if (role == null || role == Role.OWNER) throw new GymException("Choose a staff role.");
        write(connection -> {
            Staff actor = authorize(connection, session, Role.OWNER);
            if (role == Role.TRAINER) entityName(connection, "trainers", trainer);
            if (role != Role.TRAINER && trainer != null) throw new GymException("Only trainer accounts link to a trainer.");
            var added = addStaff(connection, username, name, role, trainer, password);
            audit(connection, actor, "Staff account created", added.name());
            return null;
        });
    }

    public void changePassword(Session session, char[] currentPassword, char[] newPassword)
            throws IOException, GymException {
        validatePassword(newPassword);
        if (currentPassword == null || currentPassword.length == 0 || currentPassword.length > 256) {
            throw new GymException("Enter your current password.");
        }
        write(connection -> {
            Staff actor = authorize(connection, session, Role.OWNER, Role.FRONT_DESK, Role.TRAINER);
            try (var query = command(connection,
                    "SELECT salt, password_hash, iterations FROM operations_staff WHERE id = ? AND enabled = 1",
                    actor.id()); var row = query.executeQuery()) {
                if (!row.next()) throw new GymException("You do not have permission for this operation.");
                byte[] salt = row.getBytes("salt");
                byte[] expected = row.getBytes("password_hash");
                int iterations = row.getInt("iterations");
                if (!MessageDigest.isEqual(expected, hash(currentPassword, salt, iterations))) {
                    throw new GymException("Current password is incorrect.");
                }
            }
            byte[] nextSalt = new byte[16];
            RANDOM.nextBytes(nextSalt);
            execute(connection,
                    "UPDATE operations_staff SET salt = ?, password_hash = ?, iterations = ? WHERE id = ?",
                    nextSalt, hash(newPassword, nextSalt, WORK_FACTOR), WORK_FACTOR, actor.id());
            session.credentialSalt = nextSalt.clone();
            audit(connection, actor, "Password changed", actor.username());
            return null;
        });
    }

    public void resetStaffPassword(Session ownerSession, String staffId, char[] newPassword)
            throws IOException, GymException {
        validatePassword(newPassword);
        write(connection -> {
            Staff actor = authorize(connection, ownerSession, Role.OWNER);
            try (var select = command(connection, "SELECT * FROM operations_staff WHERE id = ?", staffId);
                 var row = select.executeQuery()) {
                if (!row.next() || Role.OWNER.name().equals(row.getString("role"))) {
                    throw new GymException("Choose a staff account.");
                }
                Staff target = staff(row);
                byte[] nextSalt = new byte[16];
                RANDOM.nextBytes(nextSalt);
                execute(connection,
                        "UPDATE operations_staff SET salt = ?, password_hash = ?, iterations = ? WHERE id = ?",
                        nextSalt, hash(newPassword, nextSalt, WORK_FACTOR), WORK_FACTOR, target.id());
                writeMetaLong(connection, "auth_failed_attempts", 0L);
                writeMetaLong(connection, "auth_locked_until", 0L);
                audit(connection, actor, "Staff password reset", target.name());
            }
            return null;
        });
    }

    public boolean isSessionValid(Session session) {
        return session != null && session.workspace == this && session.valid && !session.isExpired(clock.millis());
    }

    public void setStaffEnabled(Session session, String id, boolean enabled) throws IOException, GymException {
        write(connection -> {
            Staff actor = authorize(connection, session, Role.OWNER);
            try (var select = command(connection, "SELECT * FROM operations_staff WHERE id = ?", id);
                 var row = select.executeQuery()) {
                if (!row.next()) {
                    throw new GymException("Choose a staff account.");
                }
                if (Role.OWNER.name().equals(row.getString("role"))) {
                    if (!enabled && countActiveOwners(connection) <= 1) {
                        throw new GymException("The active owner account cannot be disabled.");
                    }
                    throw new GymException("Choose a staff account.");
                }
                Staff account = staff(row);
                if (account.enabled() != enabled) {
                    execute(connection, "UPDATE operations_staff SET enabled = ? WHERE id = ?", enabled ? 1 : 0, id);
                    audit(connection, actor, enabled ? "Staff account enabled" : "Staff account disabled", account.name());
                }
            }
            return null;
        });
    }

    public void checkIn(Session session, UUID member) throws IOException, GymException {
        write(connection -> {
            Staff actor = authorize(connection, session, Role.OWNER, Role.FRONT_DESK);
            String name = entityName(connection, "members", member);
            requireMembershipAccess(connection, member);
            int inserted = execute(connection, """
                    INSERT OR IGNORE INTO operations_visits(id, member_id, member_name, checked_in, entered_by)
                    VALUES (?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), member, name, clock.millis(), actor.id());
            if (inserted == 0) throw new GymException("This member is already checked in.");
            audit(connection, actor, "Member checked in", name);
            return null;
        });
    }

    private void requireMembershipAccess(Connection connection, UUID member) throws SQLException, GymException {
        LocalDate day;
        try (var query = command(connection, "SELECT time_zone_id FROM workspace_settings WHERE id = 1");
             var row = query.executeQuery()) {
            ZoneId zone = row.next() ? ZoneId.of(row.getString(1)) : clock.getZone();
            day = LocalDate.now(clock.withZone(zone));
        }
        boolean frozen = false;
        boolean cancelled = false;
        try (var query = command(connection, """
                SELECT freeze_windows, cancelled_on
                FROM memberships WHERE member_id = ? AND start_date <= ? AND end_date >= ?
                """, member, day.toString(), day.toString());
             var row = query.executeQuery()) {
            while (row.next()) {
                String cancellation = row.getString(2);
                if (cancellation != null && !day.isBefore(LocalDate.parse(cancellation))) {
                    cancelled = true;
                } else if (SqliteDatabase.decodeHolds(row.getString(1)).stream().anyMatch(hold -> hold.includes(day))) {
                    frozen = true;
                } else {
                    return;
                }
            }
        }
        if (frozen) throw new GymException("This subscription is frozen today.");
        if (cancelled) throw new GymException("This subscription was cancelled.");
    }

    public void checkOut(Session session, String visit) throws IOException, GymException {
        write(connection -> {
            Staff actor = authorize(connection, session, Role.OWNER, Role.FRONT_DESK);
            try (var query = command(connection,
                    "SELECT member_name FROM operations_visits WHERE id = ? AND checked_out IS NULL", visit);
                 var row = query.executeQuery()) {
                if (!row.next()) throw new GymException("This visit is already closed or unavailable.");
                String member = row.getString(1);
                execute(connection, """
                        UPDATE operations_visits SET checked_out = max(checked_in, ?), closed_by = ?
                        WHERE id = ? AND checked_out IS NULL
                        """, clock.millis(), actor.id(), visit);
                audit(connection, actor, "Member checked out", member);
            }
            return null;
        });
    }

    public List<Visit> visits(Session session, Instant start, Instant end, boolean openOnly) throws IOException, GymException {
        if (!openOnly) requireRange(start, end);
        return read(connection -> {
            authorize(connection, session, Role.OWNER, Role.FRONT_DESK);
            String sql = "SELECT id, member_name, checked_in, checked_out FROM operations_visits WHERE ";
            try (var query = openOnly
                    ? command(connection, sql + "checked_out IS NULL ORDER BY checked_in DESC")
                    : command(connection, sql + "checked_in >= ? AND checked_in < ? ORDER BY checked_in DESC, id",
                        start.toEpochMilli(), end.toEpochMilli());
                 var rows = query.executeQuery()) {
                List<Visit> result = new ArrayList<>();
                while (rows.next()) {
                    long out = rows.getLong(4);
                    Instant checkedOut = rows.wasNull() ? null : Instant.ofEpochMilli(out);
                    result.add(new Visit(rows.getString(1), rows.getString(2), Instant.ofEpochMilli(rows.getLong(3)),
                            checkedOut));
                }
                return List.copyOf(result);
            }
        });
    }

    public List<Slot> schedule(Session session, Instant start, Instant end) throws IOException, GymException {
        requireRange(start, end);
        return read(connection -> {
            Staff actor = authorize(connection, session, Role.OWNER, Role.FRONT_DESK, Role.TRAINER);
            String sql = """
                    SELECT id, trainer_name, starts_at, ends_at, availability FROM operations_schedule
                    WHERE starts_at < ? AND ends_at > ?
                    """;
            try (var query = actor.role() == Role.TRAINER
                    ? command(connection, sql + " AND trainer_id = ? ORDER BY starts_at", end.toEpochMilli(),
                        start.toEpochMilli(), actor.trainerId())
                    : command(connection, sql + " ORDER BY starts_at, trainer_name", end.toEpochMilli(), start.toEpochMilli());
                 var rows = query.executeQuery()) {
                List<Slot> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(new Slot(rows.getString(1), rows.getString(2), Instant.ofEpochMilli(rows.getLong(3)),
                            Instant.ofEpochMilli(rows.getLong(4)), Availability.valueOf(rows.getString(5))));
                }
                return List.copyOf(result);
            }
        });
    }

    public void schedule(Session session, UUID trainer, Instant start, Instant end, Availability availability)
            throws IOException, GymException {
        requireRange(start, end);
        Objects.requireNonNull(availability);
        write(connection -> {
            Staff actor = authorize(connection, session, Role.OWNER, Role.FRONT_DESK);
            String name = entityName(connection, "trainers", trainer);
            if (exists(connection, """
                    SELECT 1 FROM operations_schedule WHERE trainer_id = ? AND starts_at < ? AND ends_at > ?
                    """, trainer, end.toEpochMilli(), start.toEpochMilli())) {
                throw new GymException("The trainer already has a schedule entry in that period.");
            }
            execute(connection, "INSERT INTO operations_schedule VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
                    trainer, name, start.toEpochMilli(), end.toEpochMilli(), availability.name());
            audit(connection, actor, "Trainer schedule added", name);
            return null;
        });
    }

    public void removeSlot(Session session, String id) throws IOException, GymException {
        write(connection -> {
            Staff actor = authorize(connection, session, Role.OWNER, Role.FRONT_DESK);
            try (var query = command(connection, "SELECT trainer_name FROM operations_schedule WHERE id = ?", id);
                 var row = query.executeQuery()) {
                if (!row.next()) throw new GymException("The schedule entry is unavailable.");
                String trainer = row.getString(1);
                execute(connection, "DELETE FROM operations_schedule WHERE id = ?", id);
                audit(connection, actor, "Trainer schedule removed", trainer);
            }
            return null;
        });
    }

    public List<Audit> activity(Session session, Instant start, Instant end) throws IOException, GymException {
        requireRange(start, end);
        return read(connection -> {
            authorize(connection, session, Role.OWNER);
            try (var query = command(connection, """
                    SELECT occurred_at, actor, action, subject FROM operations_audit
                    WHERE occurred_at >= ? AND occurred_at < ? ORDER BY seq DESC
                    """, start.toEpochMilli(), end.toEpochMilli()); var rows = query.executeQuery()) {
                List<Audit> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(new Audit(Instant.ofEpochMilli(rows.getLong(1)), rows.getString(2),
                            rows.getString(3), rows.getString(4)));
                }
                return List.copyOf(result);
            }
        });
    }

    public void requireScope(Session session, boolean ownerOnly) throws IOException, GymException {
        if (kind.equals("demo")) return;
        read(connection -> {
            if (!exists(connection, "SELECT 1 FROM operations_staff LIMIT 1")) return null;
            return authorize(connection, session, ownerOnly
                    ? new Role[]{Role.OWNER}
                    : new Role[]{Role.OWNER, Role.FRONT_DESK});
        });
    }

    public void auditIfProtected(Session session, String event, String subject) throws IOException, GymException {
        if (kind.equals("demo")) return;
        write(connection -> {
            if (!exists(connection, "SELECT 1 FROM operations_staff LIMIT 1")) return null;
            Staff actor = authorize(connection, session, Role.OWNER, Role.FRONT_DESK);
            audit(connection, actor, event, subject);
            return null;
        });
    }

    public void requireOwnerAccess(Session session) throws IOException, GymException {
        read(connection -> authorize(connection, session, Role.OWNER));
    }

    public void requireRenewalAccess(Session session) throws IOException, GymException {
        renewalActor(session);
    }

    public String renewalActor(Session session) throws IOException, GymException {
        Staff actor = read(connection -> authorize(connection, session, Role.OWNER, Role.FRONT_DESK));
        return actor.name() + " (" + actor.username() + ")";
    }

    private Staff addStaff(Connection connection, String username, String name, Role role, UUID trainer, char[] password)
            throws SQLException, GymException {
        String key = username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
        String display = name == null ? "" : name.strip();
        if (!key.matches("[a-z0-9][a-z0-9._-]{2,47}") || display.isBlank() || display.length() > 60) {
            throw new GymException("Use a display name and a 3–48 character username with letters, numbers, dots, underscores or hyphens.");
        }
        validatePassword(password);
        if (exists(connection, "SELECT 1 FROM operations_staff WHERE username = ?", key)) {
            throw new GymException("That username is already in use.");
        }
        String id = UUID.randomUUID().toString();
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        execute(connection, """
                INSERT INTO operations_staff(id, username, display_name, role, trainer_id, salt, password_hash, iterations)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, key, display, role.name(), trainer, salt, hash(password, salt, WORK_FACTOR), WORK_FACTOR);
        return new Staff(id, key, display, role, trainer == null ? null : trainer.toString(), true);
    }

    private static void validatePassword(char[] password) throws GymException {
        if (password == null || password.length < 12 || password.length > 256) {
            throw new GymException("Choose a password with 12–256 characters.");
        }
    }

    private Staff authorize(Connection connection, Session session, Role... allowed) throws SQLException, GymException {
        if (session != null && session.workspace == this && session.valid) {
            long now = clock.millis();
            if (session.isExpired(now)) {
                session.valid = false;
                throw new GymException("Your session has expired. Sign in again.");
            }
            try (var query = command(connection, "SELECT * FROM operations_staff WHERE id = ? AND enabled = 1",
                    session.staff.id()); var row = query.executeQuery()) {
                if (row.next()) {
                    if (!Arrays.equals(session.credentialSalt, row.getBytes("salt"))) {
                        session.valid = false;
                        throw new GymException("Your session is no longer valid. Sign in again.");
                    }
                    Staff account = staff(row);
                    if (List.of(allowed).contains(account.role())) {
                        session.touch(now);
                        return account;
                    }
                }
            }
        }
        throw new GymException("You do not have permission for this operation.");
    }

    private static byte[] staffSalt(Connection connection, String id) throws SQLException {
        try (var query = command(connection, "SELECT salt FROM operations_staff WHERE id = ?", id);
             var row = query.executeQuery()) {
            return row.next() ? row.getBytes(1) : new byte[0];
        }
    }

    private static Staff staff(ResultSet row) throws SQLException {
        return new Staff(row.getString("id"), row.getString("username"), row.getString("display_name"),
                Role.valueOf(row.getString("role")), row.getString("trainer_id"), row.getBoolean("enabled"));
    }

    private void audit(Connection connection, Staff actor, String event, String subject) throws SQLException {
        execute(connection, "INSERT INTO operations_audit(occurred_at, actor, action, subject) VALUES (?, ?, ?, ?)",
                clock.millis(), actor.name() + " (" + actor.username() + ")", event, subject);
        execute(connection, """
                INSERT INTO metadata(key, value) VALUES ('operations_revision', ?)
                ON CONFLICT(key) DO UPDATE SET value = excluded.value
                """, UUID.randomUUID());
    }

    private static String entityName(Connection connection, String table, UUID id) throws SQLException, GymException {
        String sql = switch (table) {
            case "members" -> "SELECT name FROM members WHERE id = ?";
            case "trainers" -> "SELECT name FROM trainers WHERE id = ?";
            default -> throw new IllegalArgumentException(table);
        };
        try (var query = command(connection, sql, id); var row = query.executeQuery()) {
            if (row.next()) return row.getString(1);
        }
        throw new GymException("Select a record from this workspace.");
    }

    private static void requireRange(Instant start, Instant end) throws GymException {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new GymException("The end must be later than the start.");
        }
    }

    private static byte[] hash(char[] password, byte[] salt, int iterations) {
        var specification = new PBEKeySpec(password, salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(specification).getEncoded();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Password verification is unavailable.", failure);
        } finally {
            specification.clearPassword();
        }
    }

    @FunctionalInterface
    private interface Query<T> { T run(Connection connection) throws SQLException, GymException; }

    private <T> T read(Query<T> query) throws IOException, GymException { return within(true, query); }
    private <T> T write(Query<T> query) throws IOException, GymException { return within(false, query); }

    private <T> T within(boolean readOnly, Query<T> query) throws IOException, GymException {
        synchronized (store) {
            var file = store.databaseFile();
            if (!Files.isRegularFile(file)) throw new IOException("The workspace database is unavailable.");
            try (Connection connection = store.openDatabase(readOnly)) {
                if (!exists(connection, "SELECT 1 FROM metadata WHERE key = 'workspace_kind' AND value = ?", kind)) {
                    throw new IOException("The selected workspace database does not match.");
                }
                if (readOnly) return query.run(connection);
                connection.setAutoCommit(false);
                try {
                    T result = query.run(connection);
                    connection.commit();
                    return result;
                } catch (SQLException | GymException | RuntimeException failure) {
                    SqliteDatabase.rollbackQuietly(connection);
                    throw failure;
                }
            } catch (SQLException failure) {
                throw new IOException("Could not read or update operations data.", failure);
            }
        }
    }

    private static int countActiveOwners(Connection connection) throws SQLException {
        try (var query = command(connection, "SELECT COUNT(*) FROM operations_staff WHERE role = ? AND enabled = 1",
                Role.OWNER.name());
             var rows = query.executeQuery()) {
            return rows.next() ? rows.getInt(1) : 0;
        }
    }

    private static boolean exists(Connection connection, String sql, Object... values) throws SQLException {
        try (var query = command(connection, sql, values); var rows = query.executeQuery()) {
            return rows.next();
        }
    }

    private static int execute(Connection connection, String sql, Object... values) throws SQLException {
        try (var query = command(connection, sql, values)) { return query.executeUpdate(); }
    }

    private static PreparedStatement command(Connection connection, String sql, Object... values) throws SQLException {
        var query = connection.prepareStatement(sql);
        for (int i = 0; i < values.length; i++) {
            Object value = values[i];
            query.setObject(i + 1, value instanceof UUID ? value.toString() : value);
        }
        return query;
    }
}
