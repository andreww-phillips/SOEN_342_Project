import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;

public class ReferralController {
    private final ReferralRepository referralRepository;

    public ReferralController(ReferralRepository referralRepository) {
        this.referralRepository = referralRepository;
    }

    // Creates a new referral with status "pending" 
    public Referral createReferral(Map<String, Schedule> schedules, Map<String, User> users, String patientId,
            String referrerProfessionalId, String externalReferrerName, String specialtyId,
            String requestedProfessionalId, String reason, String priority) throws SQLException {
        if (blank(patientId) || !users.containsKey(patientId.trim())) {
            throw new IllegalArgumentException("Patient not found.");
        }
        HealthcareProfessional referrer = blank(referrerProfessionalId) ? null
                : findProfessional(schedules, referrerProfessionalId, "Referring professional");
        ExternalPhysician external = blank(externalReferrerName) ? null : new ExternalPhysician(externalReferrerName);
        HealthcareProfessional receiver = blank(requestedProfessionalId) ? null
                : findProfessional(schedules, requestedProfessionalId, "Requested professional");
        Specialty specialty = blank(specialtyId) ? null : findSpecialty(schedules, specialtyId.trim());
        if (receiver != null && referrer != null && receiver == referrer) {
            throw new IllegalArgumentException("A professional cannot refer a patient to themselves.");
        }

        Referral referral = new Referral(referralRepository.nextReferralId(), patientId, referrer, external,
                specialty, receiver, reason, priority, "pending", LocalDateTime.now());
        referralRepository.save(referral);
        return referral;
    }

    // Verify that a referral exists for the patient if required
    public void checkReferralForBooking(Map<String, Schedule> schedules, String referralId, String patientId,
            String serviceName) throws SQLException {
        if (blank(referralId)) {
            if (referralRepository.serviceRequiresReferral(serviceName)) {
                throw new IllegalArgumentException("This service requires a referral.");
            }
            return;
        }
        Referral referral = referralRepository.loadAll(schedules).get(referralId.trim());
        if (referral == null || !referral.getPatientId().equals(patientId)) {
            throw new IllegalArgumentException("Referral not found for this patient.");
        }
    }

    // Records which referral a booked appointment fulfils (if required)
    public void linkToAppointment(String appointmentId, String referralId) throws SQLException {
        if (!blank(referralId)) referralRepository.linkAppointment(appointmentId, referralId.trim());
    }

    private static Set<Specialty> allSpecialties(Map<String, Schedule> schedules) {
        Map<String, Specialty> specialties = new LinkedHashMap<>();
        for (Schedule schedule : schedules.values()) {
            for (Specialty s : schedule.getProfessional().getSpecialties()) specialties.putIfAbsent(s.getSpecialtyId(), s);
        }
        return new LinkedHashSet<>(specialties.values());
    }

    private static HealthcareProfessional findProfessional(Map<String, Schedule> schedules, String id, String role) {
        Schedule schedule = schedules.get(id.trim());
        if (schedule == null) throw new IllegalArgumentException(role + " not found.");
        return schedule.getProfessional();
    }

    private static Specialty findSpecialty(Map<String, Schedule> schedules, String idOrName) {
        for (Specialty s : allSpecialties(schedules)) {
            if (s.getSpecialtyId().equalsIgnoreCase(idOrName) || s.getName().equalsIgnoreCase(idOrName)) return s;
        }
        throw new IllegalArgumentException("Specialty not found.");
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
