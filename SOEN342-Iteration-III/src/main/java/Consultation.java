import java.time.LocalDateTime;
import java.util.*;

public class Consultation {
    private final String consultationId;
    private final String appointmentId;
    private final String professionalId;
    private String status;
    private final LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private final ClinicalRecord clinicalRecord;
    private final List<FollowUpRequest> followUpRequests;

    public Consultation(String consultationId, String appointmentId, String professionalId, String status, LocalDateTime startedAt, LocalDateTime endedAt, ClinicalRecord clinicalRecord,List<FollowUpRequest> followUpRequests) {
        this.consultationId = consultationId;
        this.appointmentId = appointmentId;
        this.professionalId = professionalId;
        this.status = status;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.clinicalRecord = clinicalRecord;
        this.followUpRequests = new ArrayList<>(followUpRequests);
    }

    public String getConsultationId() {
        return consultationId;
    }
    public String getAppointmentId() {
        return appointmentId;
    }
    public String getProfessionalId() {
        return professionalId;
    }
    public String getStatus() {
        return status;
    }
    public LocalDateTime getStartedAt() {
        return startedAt;
    }
    public LocalDateTime getEndedAt() {
        return endedAt;
    }
    public ClinicalRecord getClinicalRecord() {
        return clinicalRecord;
    }
    public List<FollowUpRequest> getFollowUpRequests() {
        return Collections.unmodifiableList(followUpRequests);
     }

    public boolean canEdit(String professionalId) {
        return this.professionalId.equals(professionalId) && "InProgress".equals(status);
    }

    public boolean hasSavedClinicalInformation() {
        return clinicalRecord.hasSavedInformation();
    }

    public void complete(LocalDateTime now) {
        if (!"InProgress".equals(status) || !hasSavedClinicalInformation()) {
            throw new IllegalArgumentException("Only an open consultation with saved clinical information can be completed.");
        }
        if (now == null || now.isBefore(startedAt)) {
            throw new IllegalArgumentException("Completion time cannot precede the consultation start.");
        }
        status = "Completed";
        endedAt = now;
    }
}
