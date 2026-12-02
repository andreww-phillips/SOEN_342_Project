import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

// Data mapper for Referral and for the link between an appointment and the referral it fulfils.
public class ReferralRepository {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS");
    private final Database database;

    public ReferralRepository(Database database) {
        this.database = database;
    }

    public void save(Referral referral) throws SQLException {
        try (Connection connection = database.connect(); PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO referral (referral_id, patient_id, internal_referrer_id, external_referrer_name,
                    requested_specialty_id, requested_professional_id, clinical_reason, priority, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(referral_id) DO UPDATE SET status = excluded.status
                """)) {
            statement.setString(1, referral.getReferralId());
            statement.setString(2, referral.getPatientId());
            statement.setString(3, referral.getInternalReferrer() == null ? null
                    : referral.getInternalReferrer().getProfessionalId());
            statement.setString(4, referral.getExternalReferrer() == null ? null
                    : referral.getExternalReferrer().getName());
            statement.setString(5, referral.getRequestedSpecialty() == null ? null
                    : referral.getRequestedSpecialty().getSpecialtyId());
            statement.setString(6, referral.getRequestedProfessional() == null ? null
                    : referral.getRequestedProfessional().getProfessionalId());
            statement.setString(7, referral.getClinicalReason());
            statement.setString(8, referral.getPriority());
            statement.setString(9, referral.getStatus());
            statement.setString(10, referral.getCreatedAt().format(TIME_FORMAT));
            statement.executeUpdate();
        }
    }

    // Loads every referral from pre-loaded schedules
    public Map<String, Referral> loadAll(Map<String, Schedule> schedules) throws SQLException {
        Map<String, Referral> referrals = new LinkedHashMap<>();
        try (Connection connection = database.connect(); PreparedStatement statement = connection.prepareStatement("""
                SELECT r.*, s.name AS specialty_name FROM referral r
                LEFT JOIN specialty s ON s.specialty_id = r.requested_specialty_id
                ORDER BY r.rowid
                """); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                String externalName = rows.getString("external_referrer_name");
                String specialtyId = rows.getString("requested_specialty_id");
                Specialty specialty = specialtyId == null ? null
                        : findSpecialty(schedules, specialtyId, rows.getString("specialty_name"));
                Referral referral = new Referral(rows.getString("referral_id"), rows.getString("patient_id"),
                        professional(schedules, rows.getString("internal_referrer_id")),
                        externalName == null ? null : new ExternalPhysician(externalName),
                        specialty,
                        professional(schedules, rows.getString("requested_professional_id")),
                        rows.getString("clinical_reason"), rows.getString("priority"), rows.getString("status"),
                        LocalDateTime.parse(rows.getString("created_at"), TIME_FORMAT));
                referrals.put(referral.getReferralId(), referral);
            }
        }
        return referrals;
    }

    // Maps appointmentId to referralId
    public Map<String, String> loadAppointmentLinks() throws SQLException {
        Map<String, String> links = new HashMap<>();
        try (Connection connection = database.connect(); PreparedStatement statement = connection.prepareStatement(
                "SELECT appointment_id, referral_id FROM appointment_referral");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) links.put(rows.getString("appointment_id"), rows.getString("referral_id"));
        }
        return links;
    }

    public void linkAppointment(String appointmentId, String referralId) throws SQLException {
        try (Connection connection = database.connect(); PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO appointment_referral (appointment_id, referral_id) VALUES (?, ?)
                ON CONFLICT(appointment_id) DO UPDATE SET referral_id = excluded.referral_id
                """)) {
            statement.setString(1, appointmentId);
            statement.setString(2, referralId);
            statement.executeUpdate();
        }
    }

    public boolean serviceRequiresReferral(String serviceName) throws SQLException {
        try (Connection connection = database.connect(); PreparedStatement statement = connection.prepareStatement(
                "SELECT required_referral FROM medical_service WHERE name = ?")) {
            statement.setString(1, serviceName);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() && rows.getInt("required_referral") == 1;
            }
        }
    }

    public String nextReferralId() throws SQLException {
        try (Connection connection = database.connect(); PreparedStatement statement = connection.prepareStatement(
                "SELECT referral_id FROM referral"); ResultSet rows = statement.executeQuery()) {
            Set<String> used = new HashSet<>();
            while (rows.next()) used.add(rows.getString(1));
            int n = used.size() + 1;
            while (used.contains(String.format("RF-%03d", n))) n++;
            return String.format("RF-%03d", n);
        }
    }

    private static HealthcareProfessional professional(Map<String, Schedule> schedules, String id) {
        if (id == null) return null;
        Schedule schedule = schedules.get(id);
        if (schedule == null) throw new IllegalArgumentException("Referral refers to unknown professional " + id + ".");
        return schedule.getProfessional();
    }

    private static Specialty findSpecialty(Map<String, Schedule> schedules, String id, String name) {
        for (Schedule schedule : schedules.values()) {
            for (Specialty specialty : schedule.getProfessional().getSpecialties()) {
                if (specialty.getSpecialtyId().equals(id)) return specialty;
            }
        }
        return new Specialty(id, name);
    }
}
