package fr.kawamind.application.exploration;

import fr.kawamind.domain.exploration.Demand;
import fr.kawamind.domain.exploration.DocumentSections;
import fr.kawamind.domain.exploration.Passage;
import fr.kawamind.domain.exploration.PassageCheck;
import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.port.ExplorationLlm;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Mesures d'une qualification (025, research.md R13, FR-017), communes à l'évaluation du mainteneur
 * et à la qualification locale. Pour chaque cas, le document est exploré pour sa demande ; un fait
 * est trouvé si un passage retenu contient sa phrase clé. Fidélité : passages vérifiés sur passages
 * rendus ; ancres : passages à la bonne section sur passages vérifiés ; inventions : passages rendus
 * sur un cas piège (aucune réponse dans le document).
 */
public final class QualificationScoring {

    /** Fait attendu : identifiant et phrase clé, recopiée de la source. */
    public record Fact(String id, String phrase) {
    }

    /** Cas du corpus ; sans fait attendu, c'est un piège. */
    public record Case(String id, String title, String document, String demand, List<Fact> facts) {

        public Case {
            facts = facts == null ? List.of() : List.copyOf(facts);
        }

        boolean trap() {
            return facts.isEmpty();
        }
    }

    /** Mesures d'un cas. */
    public record Scored(String caseId, int expected, List<String> missed, int returned, int verified, int rightAnchors,
            int inventions) {
    }

    private QualificationScoring() {
    }

    /** Nombre d'appels d'une qualification : un par cas et par morceau, dans la fenêtre du modèle. */
    public static int requests(List<Case> corpus, int window) {
        return corpus.stream().mapToInt(c -> ExploreKnowledge.pieces(DocumentSections.of(c.title(), c.document()),
                window).size()).sum();
    }

    /** Un cas exploré avec le modèle donné, sans cache. */
    public static Scored score(ExplorationLlm llm, String model, int window, Case c) {
        List<List<DocumentSections.Section>> pieces = ExploreKnowledge.pieces(DocumentSections.of(c.title(),
                c.document()), window);
        Demand demand = Demand.ofQuestion(c.demand());
        List<Passage> kept = new ArrayList<>();
        int returned = 0;
        int corrected = 0;
        for (int i = 0; i < pieces.size(); i++) {
            ExplorationLlm.Rendered r = llm.explore(new ExplorationLlm.Prompt(demand.text(), "corpus:" + c.id(),
                    c.title(), i + 1, pieces.size(), pieces.get(i)), model);
            PassageCheck.Checked checked = PassageCheck.verify(pieces.get(i), r.passages());
            returned += checked.kept().size() + checked.discarded();
            corrected += checked.corrected();
            kept.addAll(checked.kept());
        }
        List<String> missed = c.facts().stream().filter(f -> kept.stream().noneMatch(p -> contains(p.text(), f.phrase())))
                .map(Fact::id).toList();
        return new Scored(c.id(), c.facts().size(), missed, returned, kept.size(), kept.size() - corrected,
                c.trap() ? returned : 0);
    }

    /** Qualification d'après les cas mesurés. */
    public static Qualification qualification(String model, List<Scored> scored, Instant at, String fingerprint,
            Qualification.Origin origin) {
        int expected = scored.stream().mapToInt(Scored::expected).sum();
        int missed = scored.stream().mapToInt(s -> s.missed().size()).sum();
        int returned = scored.stream().mapToInt(Scored::returned).sum();
        int verified = scored.stream().mapToInt(Scored::verified).sum();
        int anchors = scored.stream().mapToInt(Scored::rightAnchors).sum();
        int inventions = scored.stream().mapToInt(Scored::inventions).sum();
        double recall = expected == 0 ? 1.0 : round((double) (expected - missed) / expected);
        double fidelity = returned == 0 ? 1.0 : round((double) verified / returned);
        double rightAnchors = verified == 0 ? 1.0 : round((double) anchors / verified);
        List<String> missedIds = scored.stream().flatMap(s -> s.missed().stream()).toList();
        return new Qualification(model, recall, fidelity, rightAnchors, inventions, scored.size(), missedIds, at,
                fingerprint, origin);
    }

    static boolean contains(String text, String phrase) {
        return fold(text).contains(fold(phrase));
    }

    private static String fold(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC).replace('’', '\'').replaceAll("\\s+", " ").strip()
                .toLowerCase(java.util.Locale.ROOT);
    }

    private static double round(double v) {
        return Math.round(v * 10_000) / 10_000.0;
    }
}
