import java.time.LocalDateTime;

public class FollowUpRequest {
    private final String followUpRef;
    private final String details;
    private final LocalDateTime requestedAt;

    public FollowUpRequest(String followUpRef, String details, LocalDateTime requestedAt) {
        if (followUpRef == null || followUpRef.isBlank() || details == null || details.isBlank() || requestedAt == null) {
            throw new IllegalArgumentException("Valid follow-up request details are required.");
        }
        this.followUpRef = followUpRef;
        this.details = details;
        this.requestedAt = requestedAt;
    }

    public String getFollowUpRef() { return followUpRef; }
    public String getDetails() { return details; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
}
