package in.ironline.persistence;

import java.sql.SQLException;
import java.sql.Statement;

final class OperationsSchema {
    private OperationsSchema() {}

    static void create(Statement sql) throws SQLException {
        sql.execute("""
                CREATE TABLE operations_staff (
                    id TEXT PRIMARY KEY NOT NULL,
                    username TEXT UNIQUE NOT NULL,
                    display_name TEXT NOT NULL,
                    role TEXT NOT NULL CHECK (role IN ('OWNER', 'FRONT_DESK', 'TRAINER')),
                    trainer_id TEXT,
                    salt BLOB NOT NULL CHECK (length(salt) = 16),
                    password_hash BLOB NOT NULL CHECK (length(password_hash) = 32),
                    iterations INTEGER NOT NULL CHECK (iterations BETWEEN 600000 AND 2000000),
                    enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
                    CHECK ((role = 'TRAINER') = (trainer_id IS NOT NULL))
                )
                """);
        sql.execute("""
                CREATE TABLE operations_visits (
                    id TEXT PRIMARY KEY NOT NULL,
                    member_id TEXT NOT NULL,
                    member_name TEXT NOT NULL,
                    checked_in INTEGER NOT NULL,
                    checked_out INTEGER CHECK (checked_out >= checked_in),
                    entered_by TEXT NOT NULL REFERENCES operations_staff(id),
                    closed_by TEXT REFERENCES operations_staff(id)
                )
                """);
        sql.execute("""
                CREATE UNIQUE INDEX operations_one_open_visit
                ON operations_visits(member_id) WHERE checked_out IS NULL
                """);
        sql.execute("CREATE INDEX operations_visit_history ON operations_visits(checked_in DESC)");
        sql.execute("""
                CREATE TABLE operations_schedule (
                    id TEXT PRIMARY KEY NOT NULL,
                    trainer_id TEXT NOT NULL,
                    trainer_name TEXT NOT NULL,
                    starts_at INTEGER NOT NULL,
                    ends_at INTEGER NOT NULL CHECK (ends_at > starts_at),
                    availability TEXT NOT NULL CHECK (availability IN ('AVAILABLE', 'UNAVAILABLE')),
                    UNIQUE (trainer_id, starts_at, ends_at)
                )
                """);
        sql.execute("CREATE INDEX operations_schedule_trainer ON operations_schedule(trainer_id, starts_at)");
        sql.execute("CREATE INDEX operations_schedule_window ON operations_schedule(starts_at, ends_at)");
        sql.execute("""
                CREATE TABLE operations_audit (
                    seq INTEGER PRIMARY KEY AUTOINCREMENT,
                    occurred_at INTEGER NOT NULL,
                    actor TEXT NOT NULL,
                    action TEXT NOT NULL,
                    subject TEXT NOT NULL
                )
                """);
        sql.execute("CREATE INDEX operations_audit_occurred ON operations_audit(occurred_at DESC, seq DESC)");
    }
}
