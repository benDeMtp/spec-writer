package fr.kawamind.application.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentRecord;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.exploration.ExplorationRequest;
import fr.kawamind.domain.exploration.RenderedPassage;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.llm.QuestionAndAnswer;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.support.FakeExplorationLlm;
import fr.kawamind.support.InMemoryConsents;
import fr.kawamind.support.InMemoryExplorationCache;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T017 (025, research.md R1, R8) : l'exploration des opérations qui rédigent, sous accord. */
class ExploringKnowledgeTest {

    static final String DOC = "# A\nLe délai est de 14 jours.\n";
    final FakeExplorationLlm llm = new FakeExplorationLlm().passages("joint:D.docx",
            new RenderedPassage(0, "Le délai est de 14 jours."));
    final InMemoryConsents consents = new InMemoryConsents();
    final Session session = Session.start(UUID.randomUUID(), UUID.randomUUID(),
            Need.of("Rétractation des abonnements par le client dans les quatorze jours suivant la souscription"),
            null, Instant.EPOCH);

    final SessionKnowledge select = new SessionKnowledge() {
        ProjectKnowledge k() {
            return new ProjectKnowledge("", null, List.of(), List.of(), List.of(), List.of()).withToExplore(List.of(
                    new ExplorationRequest("joint:D.docx", "D", ExplorationRequest.Kind.ATTACHED, DOC, null, 8_000,
                            false)));
        }

        @Override
        public ProjectKnowledge forQuestions(Session s, List<QuestionAndAnswer> answers) {
            return k();
        }

        @Override
        public ProjectKnowledge forSpecification(Session s, List<QuestionAndAnswer> answers) {
            return k();
        }

        @Override
        public ProjectKnowledge forEdit(Session s, List<QuestionAndAnswer> answers, String instruction, String md) {
            return k();
        }
    };

    ExploringKnowledge knowledge() {
        return new ExploringKnowledge(select, new ExploreKnowledge(llm, new InMemoryExplorationCache(),
                new ExplorationModel(ModelCapacities.UNKNOWN), () -> Instant.EPOCH, "f", 2), new ConsentPolicy(consents));
    }

    @Test
    void laGenerationEtLaModificationExplorentLesQuestionsNon() {
        consents.record(new ConsentRecord(ConsentService.COPILOT, true, Instant.EPOCH));

        assertThat(knowledge().forSpecification(session, List.of()).explorations()).hasSize(1);
        assertThat(knowledge().forEdit(session, List.of(), "Ajoute un cas.", "").explorations()).hasSize(1);
        assertThat(knowledge().forQuestions(session, List.of()).toExplore()).hasSize(1);
        assertThat(llm.prompts).hasSize(2);
    }

    @Test
    void lInstructionNeCompteQueSiElleDesigneUnDocument() {
        consents.record(new ConsentRecord(ConsentService.COPILOT, true, Instant.EPOCH));
        knowledge().forEdit(session, List.of(), "Ajoute un cas d'erreur.", "");
        knowledge().forEdit(session, List.of(), "Regarde @D les délais.", "");

        assertThat(llm.prompts.get(0).demand()).doesNotContain("Ajoute").contains("Rétractation");
        assertThat(llm.prompts.get(1).demand()).contains("Regarde @D les délais.");
    }

    @Test
    void sansAccordRienNEstExplore() {
        ProjectKnowledge k = knowledge().forSpecification(session, List.of());

        assertThat(k.toExplore()).hasSize(1);
        assertThat(llm.prompts).isEmpty();
    }
}
