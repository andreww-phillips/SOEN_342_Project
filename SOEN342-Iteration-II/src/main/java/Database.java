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
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
        }
    }
}
