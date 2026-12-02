import java.time.LocalDateTime;
import java.util.*;

// A referral of a patient to a specialty and/or a receiving professional (UC-03).
public class Referral {
    public static final List<String> PRIORITIES = List.of("urgent", "high", "normal", "low");

    private final String referralId;
    private final String patientId;
    private final HealthcareProfessional internalReferrer;
    private final ExternalPhysician externalReferrer;
    private final Specialty requestedSpecialty;
    private final HealthcareProfessional requestedProfessional;
    private final String clinicalReason;
    private final String priority;
    private String status;
    private final LocalDateTime createdAt;

    public Referral(String referralId, String patientId, HealthcareProfessional internalReferrer,
            ExternalPhysician externalReferrer, Specialty requestedSpecialty,
            HealthcareProfessional requestedProfessional, String clinicalReason, String priority,
            String status, LocalDateTime createdAt) {
        if (referralId == null || referralId.isBlank() || patientId == null || patientId.isBlank()) {
            throw new IllegalArgumentException("Referral ID and patient are required.");
        }
        if ((internalReferrer == null) == (externalReferrer == null)) {
            throw new IllegalArgumentException("A referral must identify exactly one referring professional.");
        }
        if (requestedSpecialty == null && requestedProfessional == null) {
            throw new IllegalArgumentException("A referral must identify a requested specialty or professional.");
        }
        if (requestedSpecialty != null && requestedProfessional != null
                && requestedProfessional.getSpecialties().stream()
                        .noneMatch(s -> s.getSpecialtyId().equals(requestedSpecialty.getSpecialtyId()))) {
            throw new IllegalArgumentException("The requested professional does not practise the requested specialty.");
        }
        if (clinicalReason == null || clinicalReason.isBlank()) {
            throw new IllegalArgumentException("The clinical reason is required.");
        }
        if (priority == null || !PRIORITIES.contains(priority.trim().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Priority must be one of " + PRIORITIES + ".");
        }
        if (status == null || status.isBlank() || createdAt == null) {
            throw new IllegalArgumentException("Referral status and creation time are required.");
        }
        this.referralId = referralId.trim();
        this.patientId = patientId.trim();
        this.internalReferrer = internalReferrer;
        this.externalReferrer = externalReferrer;
        this.requestedSpecialty = requestedSpecialty;
        this.requestedProfessional = requestedProfessional;
        this.clinicalReason = clinicalReason.trim();
        this.priority = priority.trim().toLowerCase(Locale.ROOT);
        this.status = status.trim();
        this.createdAt = createdAt;
    }

    public String getReferralType() {
        if (requestedSpecialty != null) return requestedSpecialty.getName();
        if (!requestedProfessional.getSpecialties().isEmpty()) {
            return requestedProfessional.getSpecialties().get(0).getName();
        }
        return requestedProfessional.getProfession();
    }

    public String getReferrerName() {
        return internalReferrer != null ? internalReferrer.getName() : externalReferrer.getName();
    }

    public String getReferralId() {
        return referralId;
    }

    public String getPatientId() {
        return patientId;
    }

    public HealthcareProfessional getInternalReferrer() {
        return internalReferrer;
    }

    public ExternalPhysician getExternalReferrer() {
        return externalReferrer;
    }

    public Specialty getRequestedSpecialty() {
        return requestedSpecialty;
    }

    public HealthcareProfessional getRequestedProfessional() {
        return requestedProfessional;
    }

    public String getClinicalReason() {
        return clinicalReason;
    }

    public String getPriority() {
        return priority;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        if (status == null || status.isBlank()) throw new IllegalArgumentException("Referral status is required.");
        this.status = status.trim();
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
