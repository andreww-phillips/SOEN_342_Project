import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.logging.Logger;

public class ConsultationRepository {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS");
    private static final Logger LOG = Logger.getLogger(ConsultationRepository.class.getName());
    private final Database database;

    public ConsultationRepository(Database database) {
        this.database = database;
    }

    public Appointment getAppointment(String appointmentId, String professionalId) throws SQLException {
        try (Connection connection = database.connect()) {
            Appointment appointment = getAppointment(connection, appointmentId, professionalId);
            LOG.info("Appointment " + appointmentId + " accessed by " + professionalId);
            return appointment;
        }
    }

    public Consultation getConsultation(String consultationId, String professionalId) throws SQLException {
        try (Connection connection = database.connect()) {
            Consultation consultation = loadConsultation(connection, consultationId, professionalId);
            LOG.info("Consultation " + consultationId + " accessed by " + professionalId);
            return consultation;
        }
    }

    public List<Consultation> findByAppointment(String appointmentId, String professionalId) throws SQLException {
        try (Connection connection = database.connect()) {
            getAppointment(connection, appointmentId, professionalId);
            List<String> ids = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT consultation_id FROM consultation WHERE appointment_id = ? ORDER BY started_at")) {
                statement.setString(1, appointmentId);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) ids.add(rows.getString(1));
                }
            }
            List<Consultation> consultations = new ArrayList<>();
            for (String id : ids) consultations.add(loadConsultation(connection, id, professionalId));
            LOG.info("Consultations for appointment " + appointmentId + " accessed by " + professionalId);
            return consultations;
        }
    }

    public Consultation startConsultation(String appointmentId, String professionalId) throws SQLException {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                Appointment appointment = getAppointment(connection, appointmentId, professionalId);
                if (!"confirmed".equals(appointment.getStatus())) {
                    throw new IllegalArgumentException("Only confirmed appointments can start a consultation.");
                }
                String id = UUID.randomUUID().toString();
                LocalDateTime now = LocalDateTime.now();
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO consultation (consultation_id, appointment_id, professional_id, status, started_at)
                        VALUES (?, ?, ?, 'InProgress', ?)
                        """)) {
                    statement.setString(1, id);
                    statement.setString(2, appointmentId);
                    statement.setString(3, professionalId);
                    statement.setString(4, now.format(TIME_FORMAT));
                    statement.executeUpdate();
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO clinical_record (consultation_id) VALUES (?)")) {
                    statement.setString(1, id);
                    statement.executeUpdate();
                }
                Consultation consultation = loadConsultation(connection, id, professionalId);
                connection.commit();
                LOG.info("Consultation " + id + " started by " + professionalId);
                return consultation;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    public void recordClinicalDetails(String consultationId, String professionalId, String observations,
            String diagnoses, String treatmentRecommendations, String followUpRequirements) throws SQLException {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                Consultation consultation = loadConsultation(connection, consultationId, professionalId);
                requireEditable(connection, consultation, professionalId);
                consultation.getClinicalRecord().updateClinicalDetails(
                        observations, diagnoses, treatmentRecommendations, followUpRequirements);
                try (PreparedStatement statement = connection.prepareStatement("""
                        UPDATE clinical_record SET observations = ?, diagnoses = ?,
                            treatment_recommendations = ?, follow_up_requirements = ?
                        WHERE consultation_id = ?
                        """)) {
                    statement.setString(1, observations);
                    statement.setString(2, diagnoses);
                    statement.setString(3, treatmentRecommendations);
                    statement.setString(4, followUpRequirements);
                    statement.setString(5, consultationId);
                    if (statement.executeUpdate() != 1) throw new SQLException("Clinical record not found.");
                }
                connection.commit();
                LOG.info("Clinical record for consultation " + consultationId + " updated by " + professionalId);
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    public String requestFollowUp(String consultationId, String professionalId, String details) throws SQLException {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                Consultation consultation = loadConsultation(connection, consultationId, professionalId);
                requireEditable(connection, consultation, professionalId);
                FollowUpRequest request = new FollowUpRequest(UUID.randomUUID().toString(), details, LocalDateTime.now());
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO follow_up_request (follow_up_ref, consultation_id, details, requested_at)
                        VALUES (?, ?, ?, ?)
                        """)) {
                    statement.setString(1, request.getFollowUpRef());
                    statement.setString(2, consultationId);
                    statement.setString(3, request.getDetails());
                    statement.setString(4, request.getRequestedAt().format(TIME_FORMAT));
                    statement.executeUpdate();
                }
                connection.commit();
                LOG.info("Follow-up requested for consultation " + consultationId + " by " + professionalId);
                return request.getFollowUpRef();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    public void completeConsultation(String consultationId, String professionalId, String additionalNotes) throws SQLException {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try {
                Consultation consultation = loadConsultation(connection, consultationId, professionalId);
                requireEditable(connection, consultation, professionalId);
                consultation.complete(LocalDateTime.now());
                try (PreparedStatement statement = connection.prepareStatement("""
                        UPDATE consultation SET status = 'Completed', ended_at = ?
                        WHERE consultation_id = ? AND status = 'InProgress'
                        """)) {
                    statement.setString(1, consultation.getEndedAt().format(TIME_FORMAT));
                    statement.setString(2, consultationId);
                    if (statement.executeUpdate() != 1) throw new SQLException("Consultation is no longer open.");
                }
                try (PreparedStatement statement = connection.prepareStatement("""
                        UPDATE appointment SET status = 'completed', additional_notes = ?
                        WHERE appointment_id = ? AND professional_id = ? AND status = 'confirmed'
                        """)) {
                    statement.setString(1, additionalNotes);
                    statement.setString(2, consultation.getAppointmentId());
                    statement.setString(3, professionalId);
                    if (statement.executeUpdate() != 1) throw new SQLException("Appointment is no longer confirmed.");
                }
                connection.commit();
                LOG.info("Consultation " + consultationId + " completed by " + professionalId);
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private Appointment getAppointment(Connection connection, String appointmentId, String professionalId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM appointment WHERE appointment_id = ?")) {
            statement.setString(1, appointmentId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Appointment not found.");
                requireAssigned(rows.getString("professional_id"), professionalId, appointmentId);
                Appointment appointment = new Appointment(rows.getString("appointment_id"), rows.getString("user_id"),
                        rows.getString("status"), rows.getString("service_name"),
                        LocalDateTime.parse(rows.getString("requested_start"), TIME_FORMAT),
                        LocalDateTime.parse(rows.getString("requested_end"), TIME_FORMAT));
                appointment.bookedAt = parseTime(rows.getString("booked_at"));
                appointment.arrivedAt = parseTime(rows.getString("arrived_at"));
                appointment.setAdditionalNotes(rows.getString("additional_notes"));
                return appointment;
            }
        }
    }

    private Consultation loadConsultation(Connection connection, String consultationId, String professionalId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT c.*, r.consultation_id AS record_id, r.observations, r.diagnoses,
                    r.treatment_recommendations, r.follow_up_requirements
                FROM consultation c LEFT JOIN clinical_record r ON r.consultation_id = c.consultation_id
                WHERE c.consultation_id = ?
                """)) {
            statement.setString(1, consultationId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Consultation not found.");
                requireAssigned(rows.getString("professional_id"), professionalId, consultationId);
                if (rows.getString("record_id") == null) throw new SQLException("Clinical record not found.");
                ClinicalRecord record = new ClinicalRecord(rows.getString("observations"), rows.getString("diagnoses"),
                        rows.getString("treatment_recommendations"), rows.getString("follow_up_requirements"));
                List<FollowUpRequest> followUps = new ArrayList<>();
                try (PreparedStatement followUpStatement = connection.prepareStatement(
                        "SELECT * FROM follow_up_request WHERE consultation_id = ? ORDER BY requested_at")) {
                    followUpStatement.setString(1, consultationId);
                    try (ResultSet followUpRows = followUpStatement.executeQuery()) {
                        while (followUpRows.next()) {
                            followUps.add(new FollowUpRequest(followUpRows.getString("follow_up_ref"),
                                    followUpRows.getString("details"), parseTime(followUpRows.getString("requested_at"))));
                        }
                    }
                }
                return new Consultation(rows.getString("consultation_id"), rows.getString("appointment_id"),
                        rows.getString("professional_id"), rows.getString("status"),
                        parseTime(rows.getString("started_at")), parseTime(rows.getString("ended_at")), record, followUps);
            }
        }
    }

    private void requireEditable(Connection connection, Consultation consultation, String professionalId) throws SQLException {
        if (!consultation.canEdit(professionalId)
                || !"confirmed".equals(getAppointment(connection, consultation.getAppointmentId(), professionalId).getStatus())) {
            throw new IllegalArgumentException("Only an open consultation for a confirmed appointment can be edited.");
        }
    }

    private void requireAssigned(String assignedId, String professionalId, String recordId) {
        if (!assignedId.equals(professionalId)) {
            LOG.warning("Access denied to " + professionalId + " for record " + recordId);
            throw new IllegalArgumentException("Access denied: only the assigned professional can access this record.");
        }
    }

    private LocalDateTime parseTime(String time) {
        return time == null ? null : LocalDateTime.parse(time, TIME_FORMAT);
    }
}
