import java.nio.file.Path;
import java.sql.*;

public class Database {
    private final String url;

    public Database(Path file) {
        url = "jdbc:sqlite:" + file.toAbsolutePath();
    }

    public Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
        return connection;
    }

    public void initialize() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            try {
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS app_user (
                            user_id TEXT PRIMARY KEY NOT NULL CHECK (trim(user_id) <> '')
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS healthcare_professional (
                            professional_id TEXT PRIMARY KEY NOT NULL CHECK (trim(professional_id) <> ''),
                            name TEXT NOT NULL CHECK (trim(name) <> ''),
                            profession TEXT NOT NULL CHECK (trim(profession) <> '')
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS schedule (
                            professional_id TEXT PRIMARY KEY NOT NULL
                                REFERENCES healthcare_professional(professional_id) ON DELETE CASCADE
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS time_slot (
                            slot_id INTEGER PRIMARY KEY,
                            professional_id TEXT NOT NULL REFERENCES schedule(professional_id) ON DELETE CASCADE,
                            start_time TEXT NOT NULL,
                            end_time TEXT NOT NULL,
                            CHECK (start_time < end_time)
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS specialty (
                            specialty_id TEXT PRIMARY KEY NOT NULL CHECK (trim(specialty_id) <> ''),
                            name TEXT NOT NULL CHECK (trim(name) <> '')
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS professional_specialty (
                            professional_id TEXT NOT NULL
                                REFERENCES healthcare_professional(professional_id) ON DELETE CASCADE,
                            specialty_id TEXT NOT NULL REFERENCES specialty(specialty_id),
                            PRIMARY KEY (professional_id, specialty_id)
                        )
                        """);
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS time_slot_schedule ON time_slot(professional_id)");
                statement.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS time_slot_owner ON time_slot(slot_id, professional_id)");
                statement.executeUpdate("""
                        INSERT OR IGNORE INTO app_user (user_id)
                        SELECT professional_id FROM healthcare_professional
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS appointment (
                            appointment_id TEXT PRIMARY KEY NOT NULL CHECK (trim(appointment_id) <> ''),
                            professional_id TEXT NOT NULL REFERENCES schedule(professional_id) ON DELETE RESTRICT,
                            user_id TEXT NOT NULL REFERENCES app_user(user_id) ON DELETE RESTRICT,
                            status TEXT NOT NULL CHECK (trim(status) <> ''),
                            service_name TEXT NOT NULL CHECK (trim(service_name) <> ''),
                            requested_start TEXT NOT NULL,
                            requested_end TEXT NOT NULL,
                            booked_at TEXT,
                            arrived_at TEXT,
                            slot_id INTEGER,
                            FOREIGN KEY (slot_id, professional_id)
                                REFERENCES time_slot(slot_id, professional_id) ON DELETE RESTRICT,
                            CHECK (requested_start < requested_end),
                            CHECK (status <> 'confirmed' OR (slot_id IS NOT NULL AND booked_at IS NOT NULL))
                        )
                        """);
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS appointment_user ON appointment(user_id)");
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS appointment_schedule ON appointment(professional_id)");
                statement.executeUpdate("""
                        CREATE UNIQUE INDEX IF NOT EXISTS appointment_reserved_slot
                        ON appointment(slot_id) WHERE slot_id IS NOT NULL
                        """);
                statement.executeUpdate("""
                        CREATE TRIGGER IF NOT EXISTS appointment_no_overlap_insert
                        BEFORE INSERT ON appointment WHEN NEW.slot_id IS NOT NULL
                        BEGIN
                            SELECT RAISE(ABORT, 'Professional already has a reservation during this period.')
                            WHERE EXISTS (
                                SELECT 1 FROM appointment a
                                WHERE a.professional_id = NEW.professional_id
                                  AND a.appointment_id <> NEW.appointment_id AND a.slot_id IS NOT NULL
                                  AND a.requested_start < NEW.requested_end
                                  AND NEW.requested_start < a.requested_end
                            );
                        END
                        """);
                statement.executeUpdate("""
                        CREATE TRIGGER IF NOT EXISTS appointment_no_overlap_update
                        BEFORE UPDATE ON appointment WHEN NEW.slot_id IS NOT NULL
                        BEGIN
                            SELECT RAISE(ABORT, 'Professional already has a reservation during this period.')
                            WHERE EXISTS (
                                SELECT 1 FROM appointment a
                                WHERE a.professional_id = NEW.professional_id
                                  AND a.appointment_id <> OLD.appointment_id AND a.slot_id IS NOT NULL
                                  AND a.requested_start < NEW.requested_end
                                  AND NEW.requested_start < a.requested_end
                            );
                        END
                        """);
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
        }
    }
}
