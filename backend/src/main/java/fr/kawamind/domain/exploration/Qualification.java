package fr.kawamind.domain.exploration;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Qualification d'un modèle pour l'exploration (025, data-model, research.md R12) : mesures sur un
 * corpus, date, empreinte de l'exploration et origine (livrée avec l'outil ou faite sur ce poste).
 * {@code missed} : identifiants des faits manqués, jamais leur texte.
 */
public record Qualification(String model, double recall, double fidelity, double anchors, int inventions, int cases,
        List<String> missed, Instant date, String fingerprint, Origin origin) {

    public enum Origin {
        SHIPPED, LOCAL
    }

    public enum Verdict {
        QUALIFIED, NOT_RELIABLE, STALE
    }

    public Qualification {
        missed = missed == null ? List.of() : List.copyOf(missed);
    }

    public Verdict verdict(String currentFingerprint) {
        if (!fingerprint.equals(currentFingerprint)) {
            return Verdict.STALE;
        }
        return QualificationThresholds.DEFAULT.met(recall, fidelity, inventions) ? Verdict.QUALIFIED
                : Verdict.NOT_RELIABLE;
    }

    /**
     * La qualification qui fait foi parmi celles d'un modèle : la plus récente sur l'empreinte en
     * vigueur, sinon la plus récente (à requalifier).
     */
    public static Optional<Qualification> best(List<Qualification> all, String currentFingerprint) {
        Comparator<Qualification> recent = Comparator.comparing(Qualification::date);
        Optional<Qualification> current = all.stream().filter(q -> q.fingerprint().equals(currentFingerprint))
                .max(recent);
        return current.isPresent() ? current : all.stream().max(recent);
    }
}
