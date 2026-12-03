package fr.kawamind.application.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.feature.StoryFeatures;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.exploration.ExplorationRequest;
import fr.kawamind.domain.knowledge.ArchitectureModel;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.knowledge.ProjectKnowledge;
import fr.kawamind.domain.knowledge.Provenance;
import fr.kawamind.domain.knowledge.Reliability;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.port.EmbeddingPort;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.project.ProjectContext;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.support.FakeEmbedding;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 029 (R6, FR-013, FR-016) : la page de la feature, en place réservée avant les documents. */
class SelectKnowledgeFeatureTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-10-01T08:00:00Z");
    static final String PAGE = "https://wiki.example/pages/viewpage.action?pageId=42";

    final JiraWorld w = new JiraWorld().grant(ConsentService.COPILOT);
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    final FakeEmbedding embedding = new FakeEmbedding();
    SelectKnowledge select;
    Session session;
    boolean truncated;
    int askedRoom;

    StoryFeatures feature = (projectId, sessionId, room) -> {
        askedRoom = room;
        String text = "La réservation est annulable 24 h avant le comité.";
        return Optional.of(new StoryFeatures.FeatureText(PAGE, "Réservation de salles", truncated ? text
                + "\n\n[document tronqué]" : text, truncated, text + "\n\n## Annexe\n\nTout le reste.",
                new Provenance(SourceOrigin.FEATURE, T, Reliability.REFERENCE), true));
    };

    @BeforeEach
    void setUp() {
        embedding.state = EmbeddingPort.State.READY;
        // la même page, aussi indexée sous une racine Confluence
        index.save(KnowledgeItem.docSection(P, PAGE + "#regles", 0, "Règles",
                "La réservation est annulable 24 h avant le comité de salle.", null, T, T), null, null);
        index.replaceArchitecture(P, ArchitectureModel.EMPTY);
        select = new SelectKnowledge(w.projects, index, embedding, new AnalyzeArchitecture(index, w.llm, w.policy))
                .withFeatures(feature);
        session = Session.start(UUID.randomUUID(), P,
                Need.of("Les assistantes doivent pouvoir réserver une salle de réunion pour un comité."), null,
                w.clock.now());
    }

    @Test
    void laFeaturePartEnTeteAvecSaSourceEtSaFiabiliteSansDoublon() {
        ProjectKnowledge k = select.forQuestions(session, List.of());
        ProjectKnowledge.Entry first = k.entries().getFirst();
        assertThat(first.ref()).isEqualTo(PAGE);
        assertThat(first.title()).isEqualTo("Feature : Réservation de salles");
        assertThat(first.provenance().origin()).isEqualTo(SourceOrigin.FEATURE);
        assertThat(first.provenance().level()).isEqualTo(Reliability.REFERENCE);
        assertThat(k.entries()).filteredOn(e -> e.ref().startsWith(PAGE)).hasSize(1);
        assertThat(askedRoom).isPositive();
    }

    @Test
    void laFeatureResteQuandLaFicheGeneraleRemplitLaPlace() {
        w.projects.save(w.projects.find(P).orElseThrow()
                .withContext(ProjectContext.edited("## Fiche\n" + "x ".repeat(9_000), T)));
        ProjectKnowledge k = select.forSpecification(session, List.of());
        assertThat(k.entries()).anyMatch(e -> e.ref().equals(PAGE));
        assertThat(askedRoom).isPositive();
    }

    @Test
    void unePageCoupeeEstExploreeEntiere() {
        truncated = true;
        ProjectKnowledge k = select.forSpecification(session, List.of());
        assertThat(k.toExplore()).filteredOn(r -> r.ref().equals(PAGE)).singleElement().satisfies(r -> {
            assertThat(r.kind()).isEqualTo(ExplorationRequest.Kind.FOUND);
            assertThat(r.text()).contains("Tout le reste.");
            assertThat(r.provenance().origin()).isEqualTo(SourceOrigin.FEATURE);
        });
    }

    @Test
    void sansFeatureRienNeChange() {
        select.withFeatures(StoryFeatures.NONE);
        assertThat(select.forQuestions(session, List.of()).entries()).noneMatch(e -> e.title().startsWith("Feature"));
    }
}
