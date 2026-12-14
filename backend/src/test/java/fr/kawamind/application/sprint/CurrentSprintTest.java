package fr.kawamind.application.sprint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.jira.IssueFilters;
import fr.kawamind.domain.jira.IssueSort;
import fr.kawamind.domain.jira.JiraLabel;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.port.ListedIssues;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.StoryProgress;
import fr.kawamind.domain.session.StoryProgress.NextAction;
import fr.kawamind.domain.session.StoryProgress.StoryStage;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintOutcome;
import fr.kawamind.domain.sprint.SprintRank;
import fr.kawamind.domain.sprint.SprintSnapshot;
import fr.kawamind.support.InMemoryProjectSprints;
import fr.kawamind.support.JiraWorld;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T013 (031, US1, research R5, R6) : la rubrique « Sprint en cours » de l'accueil. */
class CurrentSprintTest {

    static final UUID P = Project.DEFAULT_ID;
    static final Instant T = Instant.parse("2026-12-14T08:00:00Z");
    static final UUID WRITTEN = UUID.randomUUID();
    static final UUID UNWRITTEN = UUID.randomUUID();

    final JiraWorld w = new JiraWorld();
    final InMemoryProjectSprints sprints = new InMemoryProjectSprints();
    final List<IssueFilters> asked = new ArrayList<>();
    final List<ListedIssue> issues = new ArrayList<>();
    final ListedIssues listed = new ListedIssues() {
        @Override
        public List<ListedIssue> page(UUID projectId, IssueSort sort, int offset, int limit) {
            return issues;
        }

        @Override
        public List<ListedIssue> page(UUID projectId, IssueSort sort, IssueFilters filters, int offset, int limit) {
            asked.add(filters);
            return issues;
        }

        @Override
        public int count(UUID projectId) {
            return issues.size();
        }
    };
    final Map<UUID, StoryProgress> progress = new HashMap<>();
    final Function<UUID, StoryProgress> progressOf = progress::get;
    CurrentSprint current;

    @BeforeEach
    void setUp() {
        current = new CurrentSprint(w.projects, w.jira, listed, sprints, w.jiraLabels);
        progress.put(WRITTEN, new StoryProgress(StoryStage.WRITTEN, NextAction.REVIEW));
        progress.put(UNWRITTEN, new StoryProgress(StoryStage.NOT_WRITTEN, NextAction.WRITE));
    }

    static ListedIssue issue(String key, String category, UUID session) {
        return new ListedIssue(key, "Ticket " + key, "Statut", category, T,
                session == null ? ListedIssue.Sync.UNLINKED : ListedIssue.Sync.IN_SYNC, session);
    }

    static SprintSnapshot snapshot(Map<Long, Set<String>> members, Sprint... active) {
        return new SprintSnapshot(SprintOutcome.AVAILABLE, List.of(active), members, T);
    }

    @Test
    void sansJiraLaRubriqueNExistePas() {
        assertThat(current.run(P, progressOf).outcome()).isEqualTo(CurrentSprint.Availability.NO_JIRA);
    }

    @Test
    void projetInconnu() {
        assertThatThrownBy(() -> current.run(UUID.randomUUID(), progressOf)).isInstanceOf(DomainException.class);
    }

    @Test
    void lesSprintsJamaisLusOuSansJiraSoftwareLeDisent() {
        w.configureJira();
        CurrentSprint.View none = current.run(P, progressOf);
        assertThat(none.outcome()).isEqualTo(CurrentSprint.Availability.NOT_READ);
        assertThat(none.readAt()).isNull();

        sprints.replace(P, new SprintSnapshot(SprintOutcome.NO_AGILE, List.of(), Map.of(), T));
        assertThat(current.run(P, progressOf).outcome()).isEqualTo(CurrentSprint.Availability.NO_AGILE);
        sprints.replace(P, new SprintSnapshot(SprintOutcome.NO_BOARD, List.of(), Map.of(), T));
        assertThat(current.run(P, progressOf).outcome()).isEqualTo(CurrentSprint.Availability.NO_BOARD);
        sprints.replace(P, snapshot(Map.of()));
        CurrentSprint.View empty = current.run(P, progressOf);
        assertThat(empty.outcome()).isEqualTo(CurrentSprint.Availability.AVAILABLE);
        assertThat(empty.sprints()).isEmpty();
        assertThat(empty.readAt()).isEqualTo(T);
    }

    @Test
    void lesTicketsDuSprintSontClassesParRangPuisParCle() {
        w.configureJira();
        Sprint s48 = new Sprint(412, 7, "Sprint 48", null, Instant.parse("2026-12-19T16:00:00Z"));
        sprints.replace(P, snapshot(Map.of(412L, Set.of("P-1", "P-2", "P-3", "P-10", "P-4", "P-5")), s48));
        issues.addAll(List.of(issue("P-1", "indeterminate", WRITTEN), issue("P-2", "done", null),
                issue("P-3", "new", UNWRITTEN), issue("P-10", "new", null), issue("P-4", "new", null),
                issue("P-9", "new", null)));

        CurrentSprint.View view = current.run(P, progressOf);

        assertThat(view.sprints()).singleElement().satisfies(g -> {
            assertThat(g.sprint()).isEqualTo(s48);
            assertThat(g.items()).extracting(i -> i.issue().key()).containsExactly("P-4", "P-10", "P-3", "P-1", "P-2");
            assertThat(g.items()).extracting(CurrentSprint.Item::rank).containsExactly(SprintRank.TO_IMPORT,
                    SprintRank.TO_IMPORT, SprintRank.TO_WRITE, SprintRank.ACTION, SprintRank.DONE);
            assertThat(g.items().get(3).progress().nextAction()).isEqualTo(NextAction.REVIEW);
            assertThat(g.items().get(0).progress()).isNull();
        });
        assertThat(asked).singleElement().satisfies(f -> {
            assertThat(f.sprint()).isTrue();
            assertThat(f.done()).isTrue();
            assertThat(f.label()).isNull();
        });
    }

    @Test
    void deuxSprintsDonnentDeuxGroupesEtLeLabelDuProjetRestreint() {
        w.configureJira();
        w.jiraLabels.save(P, JiraLabel.of("spec-writer"), T);
        Sprint later = new Sprint(500, 8, "Tableau B", null, Instant.parse("2026-12-26T16:00:00Z"));
        Sprint sooner = new Sprint(412, 7, "Sprint 48", null, Instant.parse("2026-12-19T16:00:00Z"));
        sprints.replace(P, snapshot(Map.of(412L, Set.of("P-1"), 500L, Set.of("P-1", "P-2")), later, sooner));
        issues.addAll(List.of(issue("P-1", "new", null), issue("P-2", "new", null)));

        CurrentSprint.View view = current.run(P, progressOf);

        assertThat(view.sprints()).extracting(g -> g.sprint().name()).containsExactly("Sprint 48", "Tableau B");
        assertThat(view.sprints().get(0).items()).extracting(i -> i.issue().key()).containsExactly("P-1");
        assertThat(view.sprints().get(1).items()).extracting(i -> i.issue().key()).containsExactly("P-1", "P-2");
        assertThat(asked.get(0).label()).isEqualTo("spec-writer");
    }
}
