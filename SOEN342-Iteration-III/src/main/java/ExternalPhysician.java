// A physician outside the clinic who can refer patients (UC-03 extension 3a).
public class ExternalPhysician {
    private final String name;

    public ExternalPhysician(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("External physician name is required.");
        }
        this.name = name.trim();
    }

    public String getName() {
        return name;
    }
}
