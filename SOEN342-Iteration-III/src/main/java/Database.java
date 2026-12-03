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
                            additional_notes TEXT,
                            FOREIGN KEY (slot_id, professional_id)
                                REFERENCES time_slot(slot_id, professional_id) ON DELETE RESTRICT,
                            CHECK (requested_start < requested_end),
                            CHECK (status <> 'confirmed' OR (slot_id IS NOT NULL AND booked_at IS NOT NULL))
                        )
                        """);
                boolean hasAdditionalNotes = false;
                try (ResultSet columns = statement.executeQuery("PRAGMA table_info(appointment)")) {
                    while (columns.next()) {
                        if ("additional_notes".equals(columns.getString("name"))) {
                            hasAdditionalNotes = true;
                            break;
                        }
                    }
                }
                if (!hasAdditionalNotes) {
                    statement.executeUpdate("ALTER TABLE appointment ADD COLUMN additional_notes TEXT");
                }
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS medical_service (
                            name TEXT PRIMARY KEY NOT NULL COLLATE NOCASE CHECK (trim(name) <> ''),
                            fee TEXT,
                            required_referral INTEGER CHECK (required_referral IN (0, 1))
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS resource_type (
                            resource_type TEXT PRIMARY KEY NOT NULL CHECK (trim(resource_type) <> ''),
                            display_name TEXT NOT NULL CHECK (trim(display_name) <> ''),
                            is_role INTEGER NOT NULL CHECK (is_role IN (0, 1))
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS resource (
                            resource_id TEXT PRIMARY KEY NOT NULL CHECK (trim(resource_id) <> ''),
                            resource_type TEXT NOT NULL REFERENCES resource_type(resource_type),
                            display_name TEXT NOT NULL CHECK (trim(display_name) <> ''),
                            UNIQUE (resource_type, display_name)
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS service_resource_requirement (
                            service_name TEXT NOT NULL COLLATE NOCASE CHECK (trim(service_name) <> ''),
                            resource_type TEXT NOT NULL REFERENCES resource_type(resource_type),
                            quantity INTEGER NOT NULL CHECK (quantity > 0),
                            PRIMARY KEY (service_name, resource_type)
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS resource_allocation (
                            appointment_id TEXT NOT NULL
                                REFERENCES appointment(appointment_id) ON DELETE CASCADE,
                            resource_id TEXT NOT NULL REFERENCES resource(resource_id),
                            PRIMARY KEY (appointment_id, resource_id)
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS waiting_list_entry (
                            entry_id TEXT PRIMARY KEY NOT NULL CHECK (trim(entry_id) <> ''),
                            appointment_id TEXT NOT NULL UNIQUE
                                REFERENCES appointment(appointment_id) ON DELETE CASCADE,
                            patient_id TEXT NOT NULL REFERENCES app_user(user_id),
                            preferred_professional_id TEXT NOT NULL REFERENCES schedule(professional_id),
                            service_name TEXT NOT NULL CHECK (trim(service_name) <> ''),
                            priority TEXT NOT NULL CHECK (trim(priority) <> ''),
                            preferred_start TEXT NOT NULL,
                            preferred_end TEXT NOT NULL,
                            status TEXT NOT NULL CHECK (trim(status) <> ''),
                            CHECK (preferred_start < preferred_end)
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS referral (
                            referral_id TEXT PRIMARY KEY NOT NULL CHECK (trim(referral_id) <> ''),
                            patient_id TEXT NOT NULL REFERENCES app_user(user_id),
                            internal_referrer_id TEXT REFERENCES healthcare_professional(professional_id),
                            external_referrer_name TEXT,
                            requested_specialty_id TEXT REFERENCES specialty(specialty_id),
                            requested_professional_id TEXT REFERENCES healthcare_professional(professional_id),
                            clinical_reason TEXT NOT NULL CHECK (trim(clinical_reason) <> ''),
                            priority TEXT NOT NULL CHECK (priority IN ('urgent', 'high', 'normal', 'low')),
                            status TEXT NOT NULL CHECK (trim(status) <> ''),
                            created_at TEXT NOT NULL,
                            CHECK ((internal_referrer_id IS NOT NULL)
                                   <> (external_referrer_name IS NOT NULL AND trim(external_referrer_name) <> '')),
                            CHECK (requested_specialty_id IS NOT NULL OR requested_professional_id IS NOT NULL)
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS appointment_referral (
                            appointment_id TEXT PRIMARY KEY NOT NULL
                                REFERENCES appointment(appointment_id) ON DELETE CASCADE,
                            referral_id TEXT NOT NULL REFERENCES referral(referral_id)
                        )
                        """);
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS appointment_user ON appointment(user_id)");
                statement.executeUpdate("CREATE UNIQUE INDEX IF NOT EXISTS appointment_owner ON appointment(appointment_id, professional_id)");
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS consultation (
                            consultation_id TEXT PRIMARY KEY NOT NULL CHECK (trim(consultation_id) <> ''),
                            appointment_id TEXT NOT NULL,
                            professional_id TEXT NOT NULL,
                            status TEXT NOT NULL CHECK (status IN ('InProgress', 'Completed')),
                            started_at TEXT NOT NULL,
                            ended_at TEXT,
                            FOREIGN KEY (appointment_id, professional_id)
                                REFERENCES appointment(appointment_id, professional_id) ON DELETE RESTRICT,
                            CHECK ((status = 'InProgress' AND ended_at IS NULL)
                                OR (status = 'Completed' AND ended_at IS NOT NULL)),
                            CHECK (ended_at IS NULL OR started_at <= ended_at)
                        )
                        """);
                statement.executeUpdate("""
                        CREATE UNIQUE INDEX IF NOT EXISTS consultation_in_progress
                        ON consultation(appointment_id) WHERE status = 'InProgress'
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS clinical_record (
                            consultation_id TEXT PRIMARY KEY NOT NULL
                                REFERENCES consultation(consultation_id) ON DELETE CASCADE,
                            observations TEXT,
                            diagnoses TEXT,
                            treatment_recommendations TEXT,
                            follow_up_requirements TEXT
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS follow_up_request (
                            follow_up_ref TEXT PRIMARY KEY NOT NULL CHECK (trim(follow_up_ref) <> ''),
                            consultation_id TEXT NOT NULL REFERENCES consultation(consultation_id) ON DELETE CASCADE,
                            details TEXT NOT NULL CHECK (trim(details) <> ''),
                            requested_at TEXT NOT NULL
                        )
                        """);
                statement.executeUpdate("""
                        CREATE TRIGGER IF NOT EXISTS appointment_open_consultation
                        BEFORE UPDATE OF status ON appointment WHEN NEW.status = 'completed'
                        BEGIN
                            SELECT RAISE(ABORT, 'Complete the open consultation before finalizing this appointment.')
                            WHERE EXISTS (SELECT 1 FROM consultation
                                WHERE appointment_id = OLD.appointment_id AND status = 'InProgress');
                        END
                        """);
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS appointment_schedule ON appointment(professional_id)");
                statement.executeUpdate("""
                        CREATE UNIQUE INDEX IF NOT EXISTS appointment_reserved_slot
                        ON appointment(slot_id) WHERE slot_id IS NOT NULL
                        """);
                statement.executeUpdate("CREATE INDEX IF NOT EXISTS resource_allocation_resource ON resource_allocation(resource_id)");
                statement.executeUpdate("""
                        INSERT OR IGNORE INTO resource_type (resource_type, display_name, is_role) VALUES
                            ('exam_room', 'Examination room', 0),
                            ('ultrasound_machine', 'Ultrasound machine', 0),
                            ('nurse_role', 'Nurse role', 1)
                        """);
                statement.executeUpdate("""
                        INSERT OR IGNORE INTO resource (resource_id, resource_type, display_name) VALUES
                            ('exam-room-1', 'exam_room', 'Examination room 1'),
                            ('exam-room-2', 'exam_room', 'Examination room 2'),
                            ('ultrasound-machine-1', 'ultrasound_machine', 'Ultrasound machine 1'),
                            ('nurse-role-1', 'nurse_role', 'Nurse role capacity 1'),
                            ('nurse-role-2', 'nurse_role', 'Nurse role capacity 2')
                        """);
                statement.executeUpdate("""
                        INSERT OR IGNORE INTO medical_service (name, fee, required_referral) VALUES
                            ('routine exam', NULL, NULL),
                            ('ultrasound', NULL, NULL),
                            ('specialist consultation', NULL, 1)
                        """);
                statement.executeUpdate("""
                        INSERT OR IGNORE INTO service_resource_requirement (service_name, resource_type, quantity) VALUES
                            ('routine exam', 'exam_room', 1),
                            ('routine exam', 'nurse_role', 1),
                            ('ultrasound', 'exam_room', 1),
                            ('ultrasound', 'ultrasound_machine', 1),
                            ('ultrasound', 'nurse_role', 1),
                            ('specialist consultation', 'exam_room', 1)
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
                statement.executeUpdate("DROP TRIGGER IF EXISTS resource_allocation_no_overlap_insert");
                statement.executeUpdate("DROP TRIGGER IF EXISTS resource_allocation_no_overlap_update");
                statement.executeUpdate("""
                        CREATE TRIGGER resource_allocation_no_overlap_insert
                        BEFORE INSERT ON resource_allocation
                        BEGIN
                            SELECT RAISE(ABORT, 'Resource is already allocated during this period.')
                            WHERE EXISTS (
                                SELECT 1
                                FROM appointment current_appointment
                                JOIN resource_allocation existing_allocation
                                    ON existing_allocation.resource_id = NEW.resource_id
                                JOIN appointment existing_appointment
                                    ON existing_appointment.appointment_id = existing_allocation.appointment_id
                                WHERE current_appointment.appointment_id = NEW.appointment_id
                                  AND existing_appointment.appointment_id <> current_appointment.appointment_id
                                  AND existing_appointment.requested_start < current_appointment.requested_end
                                  AND current_appointment.requested_start < existing_appointment.requested_end
                            );
                        END
                        """);
                statement.executeUpdate("""
                        CREATE TRIGGER resource_allocation_no_overlap_update
                        BEFORE UPDATE OF appointment_id, resource_id ON resource_allocation
                        BEGIN
                            SELECT RAISE(ABORT, 'Resource is already allocated during this period.')
                            WHERE EXISTS (
                                SELECT 1
                                FROM appointment current_appointment
                                JOIN resource_allocation existing_allocation
                                    ON existing_allocation.resource_id = NEW.resource_id
                                JOIN appointment existing_appointment
                                    ON existing_appointment.appointment_id = existing_allocation.appointment_id
                                WHERE current_appointment.appointment_id = NEW.appointment_id
                                  AND existing_appointment.appointment_id <> current_appointment.appointment_id
                                  AND NOT (existing_allocation.appointment_id = OLD.appointment_id
                                      AND existing_allocation.resource_id = OLD.resource_id)
                                  AND existing_appointment.requested_start < current_appointment.requested_end
                                  AND current_appointment.requested_start < existing_appointment.requested_end
                            );
                        END
                        """);
                statement.executeUpdate("""
                        CREATE TRIGGER IF NOT EXISTS appointment_resource_no_overlap_update
                        BEFORE UPDATE OF requested_start, requested_end ON appointment
                        BEGIN
                            SELECT RAISE(ABORT, 'Resource is already allocated during this period.')
                            WHERE EXISTS (
                                SELECT 1
                                FROM resource_allocation own_allocation
                                JOIN resource_allocation other_allocation
                                    ON other_allocation.resource_id = own_allocation.resource_id
                                JOIN appointment other_appointment
                                    ON other_appointment.appointment_id = other_allocation.appointment_id
                                WHERE own_allocation.appointment_id = OLD.appointment_id
                                  AND other_allocation.appointment_id <> OLD.appointment_id
                                  AND other_appointment.requested_start < NEW.requested_end
                                  AND NEW.requested_start < other_appointment.requested_end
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
