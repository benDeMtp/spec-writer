package fr.kawamind.application.agent;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.application.jira.JiraScope;
import fr.kawamind.application.session.ChangeStatus;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.jira.IssueFilters;
import fr.kawamind.domain.jira.IssueSort;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.port.ListedIssues;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintOutcome;
import fr.kawamind.domain.sprint.SprintSnapshot;
import fr.kawamind.support.InMemoryAgentAccess;
import fr.kawamind.support.InMemoryKnowledgeIndex;
import fr.kawamind.support.InMemoryProjectSprints;
import fr.kawamind.support.InMemoryTrackerStatuses;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T006, T012 (034, US1, US2) : stories et tickets non repris servis aux agents, sprint d'abord. */
class ListFeaturesTicketsTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-12-18T09:00:00Z");

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA);
    final InMemoryAgentAccess access = new InMemoryAgentAccess();
    final AgentJournal journal = new AgentJournal(access, w.clock, w.ids);
    final InMemoryProjectSprints sprints = new InMemoryProjectSprints();
    final InMemoryTrackerStatuses trackers = new InMemoryTrackerStatuses();
    final List<ListedIssue> served = new ArrayList<>();
    final List<IssueFilters> asked = new ArrayList<>();
    final ListedIssues listed = new ListedIssues() {
        @Override
        public List<ListedIssue> page(UUID projectId, IssueSort sort, int offset, int limit) {
            return served;
        }

        @Override
        public List<ListedIssue> page(UUID projectId, IssueSort sort, IssueFilters filters, int offset, int limit) {
            asked.add(filters);
            return filters.sprint() ? served.stream().filter(i -> i.key().endsWith("1")).toList() : served;
        }

        @Override
        public int count(UUID projectId) {
            return served.size();
        }
    };
    ListFeatures list;
    Session story;

    @BeforeEach
    void setUp() {
        AgentFeatures features = new AgentFeatures(w.projects, w.jira, w.tickets, listed,
                new InMemoryKnowledgeIndex(), JiraScope.OPEN, p -> StatusMapping.NONE);
        list = new ListFeatures(w.projects, w.sessions, w.versions, journal)
                .withTickets(features, w.tickets, sprints, trackers);
        story = w.generatedSession();
        new ChangeStatus(w.sessions, w.clock).run(story.id(), ImplementationStatus.READY, false);
        w.link(story, "PROJ-20", "d");
        trackers.save(story.id(), new TrackerStatus("PROJ-20", "À faire", "new", T));
    }

    void ticket(String key, String status, String category, Instant updated) {
        served.add(new ListedIssue(key, "Ticket " + key, status, category, updated, ListedIssue.Sync.UNLINKED, null));
    }

    void sprint(String... keys) {
        sprints.replace(P, new SprintSnapshot(SprintOutcome.AVAILABLE,
                List.of(new Sprint(7, 1, "Sprint 12", T.minusSeconds(86_400), T.plusSeconds(86_400))),
                Map.of(7L, Set.of(keys)), T));
    }

    @Test
    void lesTicketsNonReprisSontServisAvecLesStories() {
        ticket("PROJ-31", "À faire", "new", T);
        ticket("PROJ-32", "En cours", "indeterminate", T.minusSeconds(60));
        List<ListFeatures.Feature> features = list.run("Claude Code", P, false);

        assertThat(features).extracting(ListFeatures.Feature::id)
                .containsExactlyInAnyOrder(story.id().toString(), "PROJ-31", "PROJ-32");
        ListFeatures.Feature ticket = features.stream().filter(f -> f.id().equals("PROJ-32")).findFirst().orElseThrow();
        assertThat(ticket.source()).isEqualTo(ListFeatures.Source.TICKET);
        assertThat(ticket.key()).isEqualTo("PROJ-32");
        assertThat(ticket.title()).isEqualTo("Ticket PROJ-32");
        assertThat(ticket.status()).isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThat(ticket.trackerStatus()).isEqualTo("En cours");
        assertThat(ticket.latestVersion()).isZero();
        assertThat(ticket.written()).isFalse();
        ListFeatures.Feature linked = features.stream().filter(f -> f.source() == ListFeatures.Source.STORY)
                .findFirst().orElseThrow();
        assertThat(linked.key()).isEqualTo("PROJ-20");
        assertThat(linked.trackerStatus()).isEqualTo("À faire");
        // rien n'est créé par une lecture
        assertThat(w.sessions.list()).hasSize(1);
    }

    @Test
    void leSprintEnCoursDAbordPuisLesPlusRecents() {
        ticket("PROJ-31", "À faire", "new", T.minusSeconds(3_600));
        ticket("PROJ-40", "À faire", "new", T.plusSeconds(60));
        sprint("PROJ-31", "PROJ-20");
        List<ListFeatures.Feature> features = list.run("Claude Code", P, false);

        // dans le sprint : ce qui est à reprendre d'abord (ticket), puis la story ; hors sprint par date
        assertThat(features).extracting(ListFeatures.Feature::id)
                .containsExactly("PROJ-31", story.id().toString(), "PROJ-40");
        assertThat(features).extracting(ListFeatures.Feature::sprint).containsExactly("Sprint 12", "Sprint 12", null);

        List<ListFeatures.Feature> current = list.run("Claude Code", P, true);
        assertThat(current).extracting(ListFeatures.Feature::id).containsExactly("PROJ-31", story.id().toString());
    }

    @Test
    void sansSprintLuAucunSprint() {
        ticket("PROJ-31", "À faire", "new", T);
        assertThat(list.run("Claude Code", P, false)).extracting(ListFeatures.Feature::sprint).containsOnlyNulls();
        assertThat(list.run("Claude Code", P, true)).isEmpty();
    }
}
