package fr.kawamind.infrastructure.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.jira.IssueFilters;
import fr.kawamind.domain.jira.IssueSort;
import fr.kawamind.domain.jira.ListedIssue;
import fr.kawamind.domain.jira.TicketLink;
import fr.kawamind.domain.knowledge.KnowledgeItem;
import fr.kawamind.domain.port.KnowledgeIndex;
import fr.kawamind.domain.port.ListedIssues;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.port.TicketLabels;
import fr.kawamind.domain.port.TicketLinkRepository;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.project.ProjectName;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintOutcome;
import fr.kawamind.domain.sprint.SprintRef;
import fr.kawamind.domain.sprint.SprintSnapshot;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T021 (031, US2, research R5, R7) : la vue Jira porte le sprint actif de chaque ticket et le filtre. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class SqliteListedIssuesSprintIT {

    static final Instant T0 = Instant.parse("2026-12-01T00:00:00Z");

    @Inject
    ListedIssues listed;
    @Inject
    KnowledgeIndex index;
    @Inject
    TicketLinkRepository links;
    @Inject
    TicketLabels labels;
    @Inject
    ProjectSprints sprints;
    @Inject
    ProjectRepository projects;

    UUID project;

    @BeforeEach
    void tickets() {
        project = UUID.randomUUID();
        projects.save(Project.create(project, ProjectName.of("Sprint " + project.toString().substring(0, 8)), null,
                null, T0));
        QuarkusTransaction.requiringNew().run(() -> {
            ticket("SPR-1", "new", 1);
            ticket("SPR-2", "done", 2);
            ticket("SPR-3", "new", 3);
            ticket("SPR-4", "new", 4);
            ticket("SPR-5", "new", 5);
            links.replace(project, "SPR-5", List.of(TicketLink.parent("SPR-1")));
        });
        labels.replace(project, "SPR-1", List.of("spec-writer"));
    }

    void ticket(String key, String category, int minutes) {
        index.save(KnowledgeItem.ticket(project, key, "Ticket " + key, "", "Statut " + category, category, "Story",
                T0.plus(Duration.ofMinutes(minutes)), T0), null, null);
    }

    @AfterEach
    void nettoyer() {
        projects.delete(project);
    }

    void sprint48() {
        sprints.replace(project, new SprintSnapshot(SprintOutcome.AVAILABLE,
                List.of(new Sprint(412, 7, "Sprint 48", null, Instant.parse("2026-12-19T16:00:00Z")),
                        new Sprint(500, 8, "Autre tableau", null, Instant.parse("2026-12-26T16:00:00Z"))),
                Map.of(412L, Set.of("SPR-1", "SPR-2", "SPR-5"), 500L, Set.of("SPR-1", "SPR-3")), T0));
    }

    @Test
    void chaqueTicketPorteSonSprintActif() {
        sprint48();
        List<ListedIssue> page = listed.page(project, IssueSort.DEFAULT, IssueFilters.ALL, 0, 50);
        Map<String, SprintRef> byKey = new java.util.HashMap<>();
        page.forEach(i -> byKey.put(i.key(), i.sprint()));
        assertThat(byKey.get("SPR-1")).isEqualTo(new SprintRef(412, "Sprint 48"));
        assertThat(byKey.get("SPR-3")).isEqualTo(new SprintRef(500, "Autre tableau"));
        assertThat(byKey.get("SPR-4")).isNull();
        ListedIssue parent = page.stream().filter(i -> i.key().equals("SPR-1")).findFirst().orElseThrow();
        assertThat(parent.subtasks()).singleElement().satisfies(s -> assertThat(s.sprint()).isNotNull());
    }

    @Test
    void leFiltreSprintSeCombineAuxAutres() {
        sprint48();
        IssueFilters sprint = new IssueFilters(null, true, false, true);
        assertThat(listed.page(project, IssueSort.DEFAULT, sprint, 0, 50)).extracting(ListedIssue::key)
                .containsExactlyInAnyOrder("SPR-1", "SPR-2", "SPR-3");
        assertThat(listed.count(project, sprint)).isEqualTo(3);
        IssueFilters open = new IssueFilters(null, false, false, true);
        assertThat(listed.page(project, IssueSort.DEFAULT, open, 0, 50)).extracting(ListedIssue::key)
                .containsExactlyInAnyOrder("SPR-1", "SPR-3");
        IssueFilters labelled = new IssueFilters("spec-writer", true, false, true);
        assertThat(listed.page(project, IssueSort.DEFAULT, labelled, 0, 50)).extracting(ListedIssue::key)
                .containsExactly("SPR-1");
        assertThat(listed.count(project, labelled)).isEqualTo(1);
    }

    @Test
    void sansSprintLuLeFiltreNeRendRien() {
        IssueFilters sprint = new IssueFilters(null, true, false, true);
        assertThat(listed.page(project, IssueSort.DEFAULT, sprint, 0, 50)).isEmpty();
        assertThat(listed.page(project, IssueSort.DEFAULT, IssueFilters.ALL, 0, 50))
                .allSatisfy(i -> assertThat(i.sprint()).isNull());
    }
}
