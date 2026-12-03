package fr.kawamind.application.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.feature.StoryFeatures;
import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.application.specification.OperationRegistry;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.conversation.Conversation;
import fr.kawamind.domain.conversation.ScreenRef;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.feature.FeaturePageRef;
import fr.kawamind.domain.feature.StoryFeature;
import fr.kawamind.domain.knowledge.Provenance;
import fr.kawamind.domain.knowledge.Reliability;
import fr.kawamind.domain.knowledge.SourceOrigin;
import fr.kawamind.domain.port.ConversationLlm;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.Session;
import fr.kawamind.support.FakeEmbedding;
import fr.kawamind.support.FakeLocalSearch;
import fr.kawamind.support.InMemoryConversations;
import fr.kawamind.support.InMemoryFeatures;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.InMemorySpecificationDiscussions;
import fr.kawamind.support.JiraWorld;
import fr.kawamind.support.ScriptedConversationLlm;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 029 (R9, FR-011, FR-017) : la feature de la story de la question, juste après l'écran. */
class ConverseFeatureTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-12-02T09:00:00Z");
    static final String PAGE = "https://wiki.example/pages/viewpage.action?pageId=42";

    final JiraWorld w = new JiraWorld().grant(ConsentService.COPILOT);
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    final InMemoryConversations conversations = new InMemoryConversations();
    final InMemorySpecificationDiscussions links = new InMemorySpecificationDiscussions();
    final ScriptedConversationLlm llm = new ScriptedConversationLlm();
    final InMemoryFeatures store = new InMemoryFeatures();
    final List<UUID> asked = new ArrayList<>();
    DiscussSpecification discussions;
    Converse converse;
    Session session;

    final StoryFeatures features = (projectId, sessionId, room) -> {
        asked.add(sessionId);
        return Optional.of(new StoryFeatures.FeatureText(PAGE, "Réservation de salles",
                "Annulation 24 h avant le comité.", false, "Annulation 24 h avant le comité.",
                new Provenance(SourceOrigin.FEATURE, T, Reliability.REFERENCE), true));
    };

    @BeforeEach
    void setUp() {
        discussions = new DiscussSpecification(w.sessions, w.versions, conversations, links, w.clock, w.ids);
        ResolveScreenContext screens = new ResolveScreenContext(w.sessions, w.versions, w.tickets, index,
                new JiraScope(w.jiraLabels, w.ticketLabels, w.tickets, w.sessions)).withFeatures(store);
        converse = new Converse(w.projects, conversations, llm,
                new ConversationSearch(index, new FakeEmbedding(), new FakeLocalSearch()), DesignatedDocuments.NONE,
                ModelCapacities.UNKNOWN, w.policy, new OperationRegistry(), new TurnEvents(w.clock), w.clock, w.ids,
                Runnable::run, discussions, null, null, null, screens).withFeatures(features);
        session = w.generatedSession();
        store.save(StoryFeature.chosen(session.id(), new FeaturePageRef("42", "Réservation de salles"), T));
    }

    @Test
    void laFeatureSuitLEcranDeLaVersionEtLeLibelleLaNomme() {
        Conversation c = converse.create(P);
        converse.send(c.id(), "Quel délai d'annulation ?", ScreenRef.version(session.id(), 1));
        ConversationLlm.AgentRequest request = llm.agentRequests.getFirst();
        assertThat(request.sources()).anySatisfy(s -> {
            assertThat(s.ref()).isEqualTo(PAGE);
            assertThat(s.title()).isEqualTo("Feature : Réservation de salles");
        });
        assertThat(asked).containsExactly(session.id());
        assertThat(conversations.messages(c.id()).getFirst().context().label())
                .isEqualTo(session.name() + ", v1 · feature : Réservation de salles");
    }

    @Test
    void dansLaConversationDeLaStorySansEcranLaFeatureSuitLaStory() {
        UUID cid = discussions.open(session.id()).conversationId();
        converse.send(cid, "Et le délai ?");
        assertThat(llm.agentRequests.getFirst().sources()).anyMatch(s -> s.ref().equals(PAGE));
    }

    @Test
    void sansContexteNiEcranNiFeature() {
        UUID cid = discussions.open(session.id()).conversationId();
        converse.send(cid, "Question générale", null, true);
        assertThat(asked).isEmpty();
        assertThat(llm.agentRequests.getFirst().screen()).isNull();
        assertThat(conversations.messages(cid).getFirst().context().withdrawn()).isTrue();
        assertThatThrownBy(() -> converse.send(cid, "x", ScreenRef.story(session.id()), true))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void uneConversationLibreSansEcranNAPasDeFeature() {
        Conversation c = converse.create(P);
        converse.send(c.id(), "Bonjour");
        assertThat(asked).isEmpty();
    }
}
