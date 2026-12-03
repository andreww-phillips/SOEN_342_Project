import java.math.BigDecimal;
import java.util.*;

public class MedicalService {
    String name;
    BigDecimal fee;
    Boolean requiredReferral;
    private final Map<Resource, Integer> requiredResources = new LinkedHashMap<>();

    public MedicalService(String name, BigDecimal fee, Boolean requiredReferral) {
        this.name = name;
        this.fee = fee;
        this.requiredReferral = requiredReferral;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public Boolean isRequiredReferral() {
        return requiredReferral;
    }

    public Map<Resource, Integer> getRequiredResources() {
        return Collections.unmodifiableMap(requiredResources);
    }

    public void addRequiredResource(Resource resource, int quantity) {
        if (resource == null || quantity < 1) {
            throw new IllegalArgumentException("A resource and positive quantity are required.");
        }
        requiredResources.merge(resource, quantity, Integer::sum);
    }
}
