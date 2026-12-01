import java.util.Objects;

public final class Resource {
    private final String resourceId;
    private final String name;
    private final String resourceType;

    public Resource(String resourceId, String name, String resourceType) {
        if (resourceId == null || resourceId.isBlank()
                || name == null || name.isBlank()
                || resourceType == null || resourceType.isBlank()) {
            throw new IllegalArgumentException("Resource ID, name, and type are required.");
        }
        this.resourceId = resourceId.trim();
        this.name = name.trim();
        this.resourceType = resourceType.trim();
    }

    public String getResourceId() {
        return resourceId;
    }

    public String getName() {
        return name;
    }

    public String getResourceType() {
        return resourceType;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Resource resource)) return false;
        return resourceId.equals(resource.resourceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(resourceId);
    }
}
