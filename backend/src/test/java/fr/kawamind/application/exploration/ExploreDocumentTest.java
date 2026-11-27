package fr.kawamind.application.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.consent.ConsentPolicy;
import fr.kawamind.domain.consent.ConsentRecord;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.exploration.ExplorationRequest;
import fr.kawamind.domain.exploration.RenderedPassage;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.support.FakeExplorationLlm;
import fr.kawamind.support.InMemoryConsents;
import fr.kawamind.support.InMemoryExplorationCache;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** T025 (025, US2, research.md R9) : exploration d'un document à la demande de l'agent. */
class ExploreDocumentTest {

    static final UUID P = UUID.randomUUID();
    static final String DOC = "# Objet\nLes règles.\n\n# Conflits\nLe commercial est alerté d'un chevauchement.\n";

    final FakeExplorationLlm llm = new FakeExplorationLlm().passages("docs:s/Regles.docx",
            new RenderedPassage(1, "Le commercial est alerté d'un chevauchement."));
    final InMemoryConsents consents = new InMemoryConsents();
    final ExploreKnowledge explore = new ExploreKnowledge(llm, new InMemoryExplorationCache(),
            new ExplorationModel(ModelCapacities.UNKNOWN), () -> Instant.EPOCH, "f", 1);
    final ExploreDocument.Documents documents = (project, ref) -> ref.startsWith("docs:s/Regles.docx")
            ? Optional.of(new ExplorationRequest("docs:s/Regles.docx", "Règles", ExplorationRequest.Kind.FOUND, DOC,
                    null, 10_000, false))
            : Optional.empty();

    ExploreDocument tool() {
        return new ExploreDocument(documents, explore, new ConsentPolicy(consents));
    }

    @Test
    void lesPassagesVerifiesSontRendusEtLaQuestionEstLaDemande() {
        consents.record(new ConsentRecord(ConsentService.COPILOT, true, Instant.EPOCH));

        ExploreDocument.Result r = tool().run(P, "docs:s/Regles.docx#1", "Que dit-il des conflits ?");

        assertThat(r.refusal()).isNull();
        assertThat(r.request().title()).isEqualTo("Règles");
        assertThat(r.exploration().passages()).singleElement()
                .satisfies(p -> assertThat(p.text()).isEqualTo("Le commercial est alerté d'un chevauchement."));
        assertThat(llm.prompts.getFirst().demand()).isEqualTo("Que dit-il des conflits ?");
    }

    @Test
    void refusEnVocabulaireMetier() {
        assertThat(tool().run(P, "docs:s/Regles.docx", "Question ?").refusal()).contains("accord");
        consents.record(new ConsentRecord(ConsentService.COPILOT, true, Instant.EPOCH));
        assertThat(tool().run(P, "docs:s/Inconnu.docx", "Question ?").refusal()).isEqualTo("document introuvable");
        assertThat(tool().run(P, "docs:s/Regles.docx", "?").refusal()).contains("de 3 à 500 caractères");
        llm.failures.put("docs:s/Regles.docx", ErrorCode.LLM_UNAVAILABLE);
        ExploreDocument.Result failed = tool().run(P, "docs:s/Regles.docx", "Autre question ?");
        assertThat(failed.refusal()).isEqualTo("exploration impossible : le modèle d'exploration n'a pas répondu");
        assertThat(failed.request()).isNotNull();
        assertThat(llm.prompts).hasSize(1);
    }
}
