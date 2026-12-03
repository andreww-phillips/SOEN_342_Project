import java.time.LocalDateTime;

public class WaitingListEntry {
    private final String entryId;
    private final String appointmentId;
    private final String patientId;
    private final String preferredProfessionalId;
    private final String serviceName;
    private final String priority;
    private final LocalDateTime preferredStartDate;
    private final LocalDateTime preferredEndDate;
    private String status;

    public WaitingListEntry(String entryId, String appointmentId, String patientId,
            String preferredProfessionalId, String serviceName, String priority,
            LocalDateTime preferredStartDate, LocalDateTime preferredEndDate, String status) {
        if (entryId == null || entryId.isBlank() || appointmentId == null || appointmentId.isBlank()
                || patientId == null || patientId.isBlank()
                || preferredProfessionalId == null || preferredProfessionalId.isBlank()
                || serviceName == null || serviceName.isBlank()
                || priority == null || priority.isBlank()
                || preferredStartDate == null || preferredEndDate == null
                || !preferredStartDate.isBefore(preferredEndDate)
                || status == null || status.isBlank()) {
            throw new IllegalArgumentException("Valid waitlist entry details are required.");
        }
        this.entryId = entryId.trim();
        this.appointmentId = appointmentId.trim();
        this.patientId = patientId.trim();
        this.preferredProfessionalId = preferredProfessionalId.trim();
        this.serviceName = serviceName.trim();
        this.priority = priority.trim();
        this.preferredStartDate = preferredStartDate;
        this.preferredEndDate = preferredEndDate;
        this.status = status.trim();
    }

    public String getEntryId() {
        return entryId;
    }

    public String getAppointmentId() {
        return appointmentId;
    }

    public String getPatientId() {
        return patientId;
    }

    public String getPreferredProfessionalId() {
        return preferredProfessionalId;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getPriority() {
        return priority;
    }

    public LocalDateTime getPreferredStartDate() {
        return preferredStartDate;
    }

    public LocalDateTime getPreferredEndDate() {
        return preferredEndDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        if (status == null || status.isBlank()) {
            throw new IllegalArgumentException("Waitlist status is required.");
        }
        this.status = status.trim();
    }
}
