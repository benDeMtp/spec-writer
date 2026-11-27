package fr.kawamind.domain.exploration;

/**
 * Empreinte de l'exploration (025, research.md R12) : consigne, version du schéma de sortie et
 * seuils. Une qualification faite sous une autre empreinte est « à requalifier » ; une exploration
 * gardée sous une autre empreinte n'est pas réutilisée.
 */
public final class ExplorationFingerprint {

    /** À incrémenter à chaque changement du schéma de sortie ou des règles de vérification. */
    public static final int SCHEMA_VERSION = 1;

    private ExplorationFingerprint() {
    }

    public static String of(String prompt, QualificationThresholds thresholds) {
        return Demand.sha256("schema=" + SCHEMA_VERSION + "\nrecall=" + thresholds.recall() + "\nfidelity="
                + thresholds.fidelity() + "\ninventions=" + thresholds.inventions() + "\nprompt=" + prompt);
    }
}
