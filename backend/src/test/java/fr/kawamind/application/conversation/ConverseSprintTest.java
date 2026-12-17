package fr.kawamind.application.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.specification.OperationRegistry;
import fr.kawamind.application.sprint.CurrentSprint.Availability;
import fr.kawamind.application.sprint.CurrentSprint.Group;
import fr.kawamind.application.sprint.CurrentSprint.Item;
import fr.kawamind.application.sprint.CurrentSprint.View;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.conversation.Conversation;
import fr.kawamind.domain.conversation.SearchStep;
import fr.kawamind.domain.conversation.SourceKind;
import fr.kawamind.domain.conversation.TurnSource;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.domain.port.TurnTools;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.StoryProgress;
import fr.kawamind.domain.session.StoryProgress.NextAction;
import fr.kawamind.domain.session.StoryProgress.StoryStage;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintRank;
import fr.kawamind.support.FakeEmbedding;
import fr.kawamind.support.FakeLocalSearch;
import fr.kawamind.support.InMemoryConversations;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.JiraWorld;
import fr.kawamind.support.ScriptedConversationLlm;
import fr.kawamind.support.ScriptedConversationLlm.Plan;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T038 (031, US3, research R10) : l'agent lit le sprint en cours à la demande. */
class ConverseSprintTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-12-14T08:00:00Z");
    static final Sprint SPRINT = new Sprint(412, 7, "Sprint 48", null, Instant.parse("2026-12-19T12:00:00Z"));

    final JiraWorld w = new JiraWorld().grant(ConsentService.COPILOT);
    final InMemoryConversations conversations = new InMemoryConversations();
    final ScriptedConversationLlm llm = new ScriptedConversationLlm();
    final List<UUID> read = new ArrayList<>();
    View view;
    Converse converse;

    static ListedIssue issue(String key, String title, UUID session) {
        return new ListedIssue(key, title, "À faire", "new", T, ListedIssue.Sync.of(null), session, null, List.of(),
                null);
    }

    @BeforeEach
    void setUp() {
        view = new View(Availability.AVAILABLE, T, List.of(new Group(SPRINT, List.of(
                new Item(issue("SPR-1", "Relances", null), null, SprintRank.TO_IMPORT),
                new Item(issue("SPR-2", "Tableau", UUID.randomUUID()),
                        new StoryProgress(StoryStage.NOT_WRITTEN, NextAction.WRITE), SprintRank.TO_WRITE)))));
        converse = new Converse(w.projects, conversations, llm,
                new ConversationSearch(new InMemoryKnowledgeIndex(), new FakeEmbedding(), new FakeLocalSearch()),
                ModelCapacities.UNKNOWN, w.policy, new OperationRegistry(), new TurnEvents(w.clock), w.clock, w.ids,
                Runnable::run).withSprint(projectId -> {
                    read.add(projectId);
                    return view;
                });
    }

    UUID ask(String question) {
        Conversation c = converse.create(P);
        return converse.send(c.id(), question).turnId();
    }

    @Test
    void lesTicketsDuSprintDeviennentDesSourcesDansLOrdreAvecUneEtape() {
        llm.plans.add(Plan.sprint());
        UUID turn = ask("Qu'est-ce qui reste à rédiger dans le sprint ?");

        assertThat(read).containsExactly(P);
        TurnTools.SprintRead r = llm.sprintReads.getFirst();
        assertThat(r.unavailable()).isNull();
        assertThat(r.tickets()).extracting(TurnSource::ref).containsExactly("SPR-1", "SPR-2");
        assertThat(r.tickets()).allSatisfy(s -> assertThat(s.kind()).isEqualTo(SourceKind.TICKET));
        assertThat(r.tickets().get(1).title()).isEqualTo("Sprint 48 · SPR-2 · Tableau");
        assertThat(r.tickets().get(1).text()).contains("Rédiger la spécification");
        assertThat(conversations.steps(turn)).singleElement().satisfies(step -> {
            assertThat(step.query()).isEqualTo("Sprint en cours");
            assertThat(step.hits()).isEqualTo(2);
        });
        assertThat(llm.answerRequests.getFirst().sources()).extracting(TurnSource::ref).contains("SPR-1", "SPR-2");
    }

    @Test
    void uneSeuleLectureParReponse() {
        llm.plans.add(Plan.sprint());
        llm.plans.add(Plan.sprint());
        UUID turn = ask("Le sprint ?");

        assertThat(read).hasSize(1);
        assertThat(llm.sprintReads.get(1).tickets()).isEmpty();
        assertThat(llm.sprintReads.get(1).unavailable()).contains("déjà");
        assertThat(conversations.steps(turn)).hasSize(1);
    }

    @Test
    void sansSprintLeMotifEstRenduEtLEtapeComptee() {
        view = new View(Availability.NO_AGILE, T, List.of());
        llm.plans.add(Plan.sprint());
        UUID turn = ask("Le sprint ?");

        assertThat(llm.sprintReads.getFirst().tickets()).isEmpty();
        assertThat(llm.sprintReads.getFirst().unavailable()).contains("ne gère pas les sprints");
        assertThat(conversations.steps(turn)).extracting(SearchStep::hits).containsExactly(0);
    }

    @Test
    void sansLectureDuSprintCableeLOutilEstIndisponible() {
        Converse bare = new Converse(w.projects, conversations, llm,
                new ConversationSearch(new InMemoryKnowledgeIndex(), new FakeEmbedding(), new FakeLocalSearch()),
                ModelCapacities.UNKNOWN, w.policy, new OperationRegistry(), new TurnEvents(w.clock), w.clock, w.ids,
                Runnable::run);
        llm.plans.add(Plan.sprint());
        bare.send(bare.create(P).id(), "Le sprint ?");
        assertThat(llm.sprintReads.getFirst().unavailable()).isNotBlank();
        assertThat(llm.sprintReads.getFirst().tickets()).isEmpty();
    }
}
