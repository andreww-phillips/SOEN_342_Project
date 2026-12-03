public class ClinicalRecord {
    private String observations;
    private String diagnoses;
    private String treatmentRecommendations;
    private String followUpRequirements;

    public ClinicalRecord(String observations, String diagnoses, String treatmentRecommendations, String followUpRequirements) {
        this.observations = observations;
        this.diagnoses = diagnoses;
        this.treatmentRecommendations = treatmentRecommendations;
        this.followUpRequirements = followUpRequirements;
    }

    public String getObservations() {
        return observations;
    }
    public String getDiagnoses() {
        return diagnoses;
    }
    public String getTreatmentRecommendations() {
        return treatmentRecommendations;
    }
    public String getFollowUpRequirements() {
        return followUpRequirements;
    }

    public boolean hasSavedInformation() {
        return (observations != null && !observations.isBlank()) || (diagnoses != null && !diagnoses.isBlank()) || (treatmentRecommendations != null && !treatmentRecommendations.isBlank()) || (followUpRequirements != null && !followUpRequirements.isBlank());
    }

    public void updateClinicalDetails(String observations, String diagnoses, String treatmentRecommendations, String followUpRequirements) {
        ClinicalRecord updated = new ClinicalRecord(observations, diagnoses, treatmentRecommendations, followUpRequirements);
        if (!updated.hasSavedInformation()) {
            throw new IllegalArgumentException("Clinical information must not be empty.");
        }
        this.observations = observations;
        this.diagnoses = diagnoses;
        this.treatmentRecommendations = treatmentRecommendations;
        this.followUpRequirements = followUpRequirements;
    }
}
