package fr.kawamind.domain.exploration;

/** Seuils d'un modèle qualifié pour l'exploration (025, FR-017) : rappel, fidélité, inventions. */
public record QualificationThresholds(double recall, double fidelity, int inventions) {

    public static final QualificationThresholds DEFAULT = new QualificationThresholds(0.95, 1.0, 0);

    public boolean met(double measuredRecall, double measuredFidelity, int measuredInventions) {
        return measuredRecall >= recall && measuredFidelity >= fidelity && measuredInventions <= inventions;
    }
}
