package fr.kawamind.infrastructure.persistence.sprint;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.ProjectSprints;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.project.ProjectName;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintOutcome;
import fr.kawamind.domain.sprint.SprintSnapshot;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T005 (031, V42) : l'état des sprints d'un projet se remplace en entier et suit le projet. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class SqliteProjectSprintsIT {

    static final Instant T0 = Instant.parse("2026-12-14T08:00:00Z");

    @Inject
    ProjectSprints sprints;
    @Inject
    ProjectRepository projects;
    @Inject
    EntityManager em;

    UUID project;
    UUID other;

    @BeforeEach
    void projets() {
        project = UUID.randomUUID();
        other = UUID.randomUUID();
        projects.save(Project.create(project, ProjectName.of("Sprints " + project.toString().substring(0, 8)), null,
                null, T0));
        projects.save(Project.create(other, ProjectName.of("Sprints " + other.toString().substring(0, 8)), null,
                null, T0));
    }

    @AfterEach
    void nettoyer() {
        projects.delete(project);
        projects.delete(other);
    }

    static SprintSnapshot snapshot(Instant at, Sprint sprint, String... keys) {
        return new SprintSnapshot(SprintOutcome.AVAILABLE, List.of(sprint), Map.of(sprint.id(), Set.of(keys)), at);
    }

    @Test
    void lEtatDesSprintsSeRemplaceEnEntier() {
        assertThat(sprints.current(project)).isEmpty();
        Sprint s48 = new Sprint(412, 7, "Sprint 48", T0, Instant.parse("2026-12-19T16:00:00Z"));
        sprints.replace(project, snapshot(T0, s48, "SPR-1", "SPR-2"));
        sprints.replace(other, snapshot(T0, new Sprint(9, 3, "Autre", null, null), "OTH-1"));

        SprintSnapshot read = sprints.current(project).orElseThrow();
        assertThat(read.outcome()).isEqualTo(SprintOutcome.AVAILABLE);
        assertThat(read.readAt()).isEqualTo(T0);
        assertThat(read.sprints()).containsExactly(s48);
        assertThat(read.members().get(412L)).containsExactlyInAnyOrder("SPR-1", "SPR-2");

        Sprint s49 = new Sprint(413, 7, "Sprint 49", null, null);
        sprints.replace(project, snapshot(T0.plusSeconds(60), s49, "SPR-3"));
        read = sprints.current(project).orElseThrow();
        assertThat(read.sprints()).containsExactly(s49);
        assertThat(read.members()).containsOnlyKeys(413L);
        assertThat(read.readAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(sprints.current(other).orElseThrow().sprints()).extracting(Sprint::name).containsExactly("Autre");

        sprints.replace(project, new SprintSnapshot(SprintOutcome.NO_AGILE, List.of(), Map.of(), T0.plusSeconds(120)));
        read = sprints.current(project).orElseThrow();
        assertThat(read.outcome()).isEqualTo(SprintOutcome.NO_AGILE);
        assertThat(read.sprints()).isEmpty();
    }

    @Test
    void laSuppressionDuProjetEmporteSesSprints() {
        sprints.replace(project, snapshot(T0, new Sprint(412, 7, "Sprint 48", null, null), "SPR-1"));
        projects.delete(project);
        assertThat(sprints.current(project)).isEmpty();
        Number left = (Number) em.createNativeQuery("select count(*) from ticket_sprint where project_id = ?1")
                .setParameter(1, project.toString()).getSingleResult();
        assertThat(left.intValue()).isZero();
    }
}
