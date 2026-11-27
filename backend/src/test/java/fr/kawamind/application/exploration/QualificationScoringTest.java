package fr.kawamind.application.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.exploration.RenderedPassage;
import fr.kawamind.support.FakeExplorationLlm;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** T032, T041 (025, research.md R13) : mesures d'une qualification. */
class QualificationScoringTest {

    static final String DOC = "# Objet\nLes règles des rendez-vous.\n\n# Conflits\n"
            + "Le commercial est alerté d'un chevauchement.\nLa tâche planifiée reste prioritaire.\n";
    static final QualificationScoring.Case CAS = new QualificationScoring.Case("C1", "Règles", DOC,
            "Que se passe-t-il en cas de conflit ?", List.of(new QualificationScoring.Fact("F-1", "le commercial est alerté"),
                    new QualificationScoring.Fact("F-2", "la tâche planifiée reste prioritaire")));
    static final QualificationScoring.Case PIEGE = new QualificationScoring.Case("P1", "Règles", DOC,
            "Quel est le tarif d'un abonnement ?", List.of());

    @Test
    void rappelFideliteAncresEtInventions() {
        FakeExplorationLlm llm = new FakeExplorationLlm();
        llm.passages("corpus:C1", new RenderedPassage(0, "Le commercial est alerté d'un chevauchement."),
                new RenderedPassage(1, "Une règle inventée par le modèle."));
        llm.passages("corpus:P1", new RenderedPassage(0, "Les règles des rendez-vous."));

        QualificationScoring.Scored c1 = QualificationScoring.score(llm, "m", 100_000, CAS);
        QualificationScoring.Scored p1 = QualificationScoring.score(llm, "m", 100_000, PIEGE);

        assertThat(c1.missed()).containsExactly("F-2");
        assertThat(c1.returned()).isEqualTo(2);
        assertThat(c1.verified()).isEqualTo(1);
        assertThat(c1.rightAnchors()).isZero();
        assertThat(p1.inventions()).isEqualTo(1);
        Qualification q = QualificationScoring.qualification("m", List.of(c1, p1), Instant.EPOCH, "f",
                Qualification.Origin.LOCAL);
        assertThat(q.recall()).isEqualTo(0.5);
        assertThat(q.fidelity()).isEqualTo(0.6667);
        assertThat(q.anchors()).isEqualTo(0.5);
        assertThat(q.inventions()).isEqualTo(1);
        assertThat(q.cases()).isEqualTo(2);
        assertThat(q.missed()).containsExactly("F-2");
        assertThat(q.verdict("f")).isEqualTo(Qualification.Verdict.NOT_RELIABLE);
        assertThat(llm.models).containsOnly("m");
    }

    @Test
    void nombreDeRequetes() {
        assertThat(QualificationScoring.requests(List.of(CAS, PIEGE), 100_000)).isEqualTo(2);
    }
}
