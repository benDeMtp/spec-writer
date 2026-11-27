package fr.kawamind.application.exploration;

import fr.kawamind.domain.port.ModelCapacities;
import java.util.OptionalInt;

/**
 * Modèle d'exploration (025, research.md R11). Sans réglage, ou sans modèle qualifié disponible,
 * c'est le modèle de la génération ({@code modelId} nul), avec le motif du repli. La fenêtre d'un
 * morceau de document se calcule sur la capacité du modèle retenu (R4).
 */
public class ExplorationModel {

    /** Consigne, demande et réponse : retirées de la fenêtre du modèle. */
    static final int RESERVE = 20_000;
    static final int CHARS_PER_TOKEN = 3;
    /** Fenêtre d'un modèle de capacité inconnue : celle d'un modèle de 32 000 tokens. */
    static final int DEFAULT_WINDOW = 32_000 * CHARS_PER_TOKEN - RESERVE;

    /** Modèle retenu ({@code null} : celui de la génération), sa limite de prompt et le motif d'un repli. */
    public record Resolved(String modelId, OptionalInt promptTokens, String fallback) {

        /** Caractères de document par appel. */
        public int window() {
            if (promptTokens.isEmpty() || promptTokens.getAsInt() <= 0) {
                return DEFAULT_WINDOW;
            }
            return (int) Math.max(DEFAULT_WINDOW,
                    Math.min(Integer.MAX_VALUE / 2, (long) promptTokens.getAsInt() * CHARS_PER_TOKEN - RESERVE));
        }

        /** Nom du modèle tel qu'il est montré : le modèle de la génération si c'est lui. */
        public String label(String generationModel) {
            return modelId != null ? modelId : generationModel == null ? "modèle de la génération" : generationModel;
        }
    }

    /** Aucun réglage. */
    public static final String NOT_SET = "NOT_SET";
    /** Le modèle choisi n'est plus dans les modèles du compte. */
    public static final String UNAVAILABLE = "UNAVAILABLE";
    /** Le modèle choisi n'est pas qualifié sur l'empreinte en vigueur. */
    public static final String NOT_QUALIFIED = "NOT_QUALIFIED";

    private final ModelCapacities capacities;
    private final java.util.function.Supplier<java.util.List<String>> available;
    private final fr.kawamind.domain.port.ExplorationModelSetting setting;
    private final fr.kawamind.domain.port.QualificationStore qualifications;
    private final String fingerprint;

    /** Sans réglage possible : toujours le modèle de la génération. */
    public ExplorationModel(ModelCapacities capacities) {
        this(capacities, java.util.List::of, null, null, null);
    }

    public ExplorationModel(ModelCapacities capacities, java.util.function.Supplier<java.util.List<String>> available,
            fr.kawamind.domain.port.ExplorationModelSetting setting,
            fr.kawamind.domain.port.QualificationStore qualifications, String fingerprint) {
        this.capacities = capacities == null ? ModelCapacities.UNKNOWN : capacities;
        this.available = available;
        this.setting = setting;
        this.qualifications = qualifications;
        this.fingerprint = fingerprint;
    }

    /**
     * Le modèle réglé s'il est disponible et qualifié sur l'empreinte en vigueur ; sinon celui de la
     * génération, avec le motif (FR-012 à FR-015). Un modèle non qualifié n'est jamais retenu.
     */
    public Resolved resolve() {
        java.util.Optional<String> chosen = setting == null ? java.util.Optional.empty() : setting.chosen();
        if (chosen.isEmpty()) {
            return generation(NOT_SET);
        }
        String model = chosen.get();
        if (!available.get().contains(model)) {
            return generation(UNAVAILABLE);
        }
        if (verdict(model) != fr.kawamind.domain.exploration.Qualification.Verdict.QUALIFIED) {
            return generation(NOT_QUALIFIED);
        }
        return new Resolved(model, promptTokens(model), null);
    }

    /** Verdict de la qualification qui fait foi pour ce modèle ; nul s'il n'en a aucune. */
    public fr.kawamind.domain.exploration.Qualification.Verdict verdict(String model) {
        return best(model).map(q -> q.verdict(fingerprint)).orElse(null);
    }

    /** La qualification qui fait foi pour ce modèle. */
    public java.util.Optional<fr.kawamind.domain.exploration.Qualification> best(String model) {
        if (qualifications == null) {
            return java.util.Optional.empty();
        }
        return fr.kawamind.domain.exploration.Qualification.best(
                qualifications.all().stream().filter(q -> q.model().equals(model)).toList(), fingerprint);
    }

    /** Limite de prompt d'un modèle autorisé ; vide si elle est inconnue. */
    public OptionalInt promptTokens(String model) {
        return capacities.all().stream().filter(c -> c.id().equals(model)).findFirst()
                .map(fr.kawamind.domain.settings.ModelCapacity::prompt).orElse(OptionalInt.empty());
    }

    public String fingerprint() {
        return fingerprint;
    }

    /** Le modèle de la génération, avec le motif du repli. */
    protected Resolved generation(String reason) {
        return new Resolved(null, capacities.promptTokens(), reason);
    }

    protected ModelCapacities capacities() {
        return capacities;
    }
}
