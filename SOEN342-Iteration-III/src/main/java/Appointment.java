import java.time.LocalDateTime;
import java.util.*;

public class Appointment {
    String appointmentId;
    String userId;
    String status;
    String serviceName;
    LocalDateTime requestedStart;
    LocalDateTime requestedEnd;
    LocalDateTime bookedAt;
    LocalDateTime arrivedAt;
    private String additionalNotes;
    private boolean scheduleUpdated;
    private TimeSlot timeSlot;
    private MedicalService medicalService;
    private final Set<Resource> allocatedResources = new LinkedHashSet<>();
    private WaitingListEntry waitingListEntry;

    public Appointment(String appointmentId,String userId, String status, String serviceName, LocalDateTime requestedStart, LocalDateTime requestedEnd) {
        this.appointmentId = appointmentId;
        this.userId = userId;
        this.status = status;
        this.serviceName = serviceName;
        this.requestedStart = requestedStart;
        this.requestedEnd = requestedEnd;
        this.bookedAt = null;
        this.arrivedAt = null;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getBookedAt() {
        return bookedAt;
    }

    public String getAdditionalNotes() {
        return additionalNotes;
    }

    public void setAdditionalNotes(String additionalNotes) {
        this.additionalNotes = additionalNotes;
    }

    public void complete(String additionalNotes) {
        if (!"confirmed".equals(status)) {
            throw new IllegalArgumentException("Only confirmed appointments can be completed.");
        }
        this.additionalNotes = additionalNotes;
        status = "completed";
    }

    void setBookedAt(LocalDateTime bookedAt) {
        this.bookedAt = bookedAt;
    }

    boolean isScheduleUpdated() {
        return scheduleUpdated;
    }

    TimeSlot getTimeSlot() {
        return timeSlot;
    }

    void setTimeSlot(TimeSlot timeSlot) {
        this.timeSlot = timeSlot;
    }

    void clearScheduleAllocation() {
        if (timeSlot != null) timeSlot.setIsAvailable(true);
        timeSlot = null;
        scheduleUpdated = false;
    }

    void markScheduleUpdated() {
        this.scheduleUpdated = true;
    }

    public MedicalService getMedicalService() {
        return medicalService;
    }

    void setMedicalService(MedicalService medicalService) {
        this.medicalService = medicalService;
    }

    public Set<Resource> getAllocatedResources() {
        return Collections.unmodifiableSet(allocatedResources);
    }

    void setAllocatedResources(Collection<Resource> resources) {
        allocatedResources.clear();
        allocatedResources.addAll(resources);
    }

    public WaitingListEntry getWaitingListEntry() {
        return waitingListEntry;
    }

    void setWaitingListEntry(WaitingListEntry waitingListEntry) {
        this.waitingListEntry = waitingListEntry;
    }
}
