package fr.kawamind.application.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.application.specification.OperationRegistry;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.conversation.ContextTrace;
import fr.kawamind.domain.conversation.Conversation;
import fr.kawamind.domain.conversation.ConversationMessage;
import fr.kawamind.domain.conversation.MessageState;
import fr.kawamind.domain.conversation.ScreenKind;
import fr.kawamind.domain.conversation.ScreenRef;
import fr.kawamind.domain.conversation.SourceKind;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.port.ConversationLlm;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.Session;
import fr.kawamind.support.FakeEmbedding;
import fr.kawamind.support.FakeLocalSearch;
import fr.kawamind.support.InMemoryConversations;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.InMemorySpecificationDiscussions;
import fr.kawamind.support.JiraWorld;
import fr.kawamind.support.ScriptedConversationLlm;
import fr.kawamind.support.ScriptedConversationLlm.Action;
import fr.kawamind.support.ScriptedConversationLlm.Plan;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 028, US2 : la question part avec ce que montre l'écran, l'agent le reçoit en tête des sources. */
class ConverseContextTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-11-30T09:00:00Z");

    final JiraWorld w = new JiraWorld().grant(ConsentService.COPILOT);
    final InMemoryKnowledgeIndex index = new InMemoryKnowledgeIndex();
    final InMemoryConversations conversations = new InMemoryConversations();
    final InMemorySpecificationDiscussions links = new InMemorySpecificationDiscussions();
    final ScriptedConversationLlm llm = new ScriptedConversationLlm();
    final FakeLocalSearch specs = new FakeLocalSearch();
    DiscussSpecification discussions;
    Converse converse;
    Session session;

    @BeforeEach
    void setUp() {
        discussions = new DiscussSpecification(w.sessions, w.versions, conversations, links, w.clock, w.ids);
        ResolveScreenContext screens = new ResolveScreenContext(w.sessions, w.versions, w.tickets, index,
                new JiraScope(w.jiraLabels, w.ticketLabels, w.tickets, w.sessions));
        converse = new Converse(w.projects, conversations, llm, new ConversationSearch(index, new FakeEmbedding(), specs),
                DesignatedDocuments.NONE, ModelCapacities.UNKNOWN, w.policy, new OperationRegistry(),
                new TurnEvents(w.clock), w.clock, w.ids, Runnable::run, discussions, null, null, null, screens);
        session = w.generatedSession();
        index.save(KnowledgeItem.ticket(P, "AUR-9", "Avoirs", "Émettre un avoir sous 48 h.", "À faire", "new", "Story", T,
                T), null, null);
    }

    @Test
    void versionEnTeteDesSourcesEtTraceSurLaQuestion() {
        Conversation c = converse.create(P);
        specs.specs.add(new fr.kawamind.domain.port.LocalSearch.SpecHit(session.id(), 1, session.name(),
                "Extrait de la même spécification", false));
        llm.plans.add(new Plan(Action.SEARCH, "paiement", Set.of(SourceKind.SPECIFICATION)));
        llm.answers.add(List.of("UC-01 [4]."));

        converse.send(c.id(), "Que dit cette version du paiement ?", ScreenRef.version(session.id(), 1));

        ConversationMessage question = conversations.messages(c.id()).getFirst();
        assertThat(question.context()).isEqualTo(new ContextTrace(ScreenKind.VERSION, session.id() + "@v1",
                session.name() + ", v1"));
        ConversationLlm.AgentRequest request = llm.agentRequests.getFirst();
        assertThat(request.screen()).isEqualTo(session.name() + ", v1");
        assertThat(request.discussed()).isNull();
        assertThat(request.sources()).isNotEmpty()
                .allSatisfy(s -> assertThat(s.ref()).startsWith("spec:" + session.id() + "@v1#"));
        // la recherche n'ajoute pas d'extrait de la spécification déjà là, entière
        assertThat(llm.answerRequests.getFirst().sources()).extracting(s -> s.ref())
                .noneMatch(r -> r.equals("spec:" + session.id() + "@v1"));
        ConversationMessage answer = conversations.messages(c.id()).getLast();
        assertThat(answer.state()).isEqualTo(MessageState.COMPLETE);
        assertThat(answer.context()).isNull();
        assertThat(answer.specificationVersion()).isEqualTo(1);
    }

    @Test
    void ticketJiraEtRelanceAvecLeMemeContexte() {
        Conversation c = converse.create(P);
        llm.failure = new DomainException(ErrorCode.LLM_UNAVAILABLE);

        Converse.Started started = converse.send(c.id(), "Ce ticket est-il clair ?", ScreenRef.issue("AUR-9"));

        assertThat(conversations.messages(c.id()).getLast().state()).isEqualTo(MessageState.INCOMPLETE);
        llm.failure = null;
        converse.retry(c.id(), started.userMessageId());
        assertThat(llm.agentRequests).hasSize(2).allSatisfy(r -> {
            assertThat(r.screen()).isEqualTo("Ticket AUR-9 · Avoirs");
            assertThat(r.sources()).singleElement().satisfies(s -> {
                assertThat(s.kind()).isEqualTo(SourceKind.TICKET);
                assertThat(s.ref()).isEqualTo("AUR-9");
            });
        });
    }

    @Test
    void referenceInvalideOuAbsenteRienNEstEnregistre() {
        Conversation c = converse.create(P);
        assertThatThrownBy(() -> converse.send(c.id(), "Et ça ?", ScreenRef.issue("AUR-404")))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThat(conversations.messages(c.id())).isEmpty();
    }

    @Test
    void dansLaConversationDUneStoryLEcranPrimeSurLaDerniereVersion() {
        w.versions.save(new fr.kawamind.domain.specification.SpecificationVersion(w.ids.next(), session.id(), 2,
                w.versions.find(session.id(), 1).orElseThrow().content(), "fp2",
                fr.kawamind.domain.specification.VersionOrigin.AI_EDIT,
                w.versions.find(session.id(), 1).orElseThrow().markdown(), T));
        UUID cid = discussions.open(session.id()).conversationId();

        converse.send(cid, "Et la v1 ?", ScreenRef.version(session.id(), 1));
        converse.send(cid, "Et sans contexte ?");

        ConversationLlm.AgentRequest withScreen = llm.agentRequests.getFirst();
        assertThat(withScreen.discussed()).isEqualTo(new ConversationLlm.Discussed(session.name(), 1));
        assertThat(withScreen.sources()).allSatisfy(s -> assertThat(s.ref()).startsWith("spec:" + session.id() + "@v1#"));
        ConversationLlm.AgentRequest without = llm.agentRequests.getLast();
        assertThat(without.screen()).isNull();
        assertThat(without.discussed()).isEqualTo(new ConversationLlm.Discussed(session.name(), 2));
        assertThat(without.sources()).allSatisfy(s -> assertThat(s.ref()).startsWith("spec:" + session.id() + "@v2#"));
    }

    @Test
    void objetSupprimeDepuisLaRelanceRepartSansContexte() {
        Conversation c = converse.create(P);
        llm.failure = new DomainException(ErrorCode.LLM_UNAVAILABLE);
        Converse.Started started = converse.send(c.id(), "Et ce ticket ?", ScreenRef.issue("AUR-9"));
        index.delete(P, new fr.kawamind.domain.port.KnowledgeIndex.Key(fr.kawamind.domain.knowledge.KnowledgeKind.TICKET,
                "AUR-9", 0));
        llm.failure = null;

        converse.retry(c.id(), started.userMessageId());

        assertThat(llm.agentRequests.getLast().screen()).isNull();
        assertThat(conversations.messages(c.id()).getFirst().context()).isNotNull();
    }
}
