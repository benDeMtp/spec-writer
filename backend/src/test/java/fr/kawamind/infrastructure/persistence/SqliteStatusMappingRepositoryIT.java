package fr.kawamind.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.port.SessionRepository;
import fr.kawamind.domain.port.StatusMappingRepository;
import fr.kawamind.domain.port.TrackerStatusRepository;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.project.ProjectName;
import fr.kawamind.domain.question.Questionnaire;
import fr.kawamind.domain.session.Need;
import fr.kawamind.domain.session.Session;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.session.TrackerStatus;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T007 (033, V43) : correspondance des statuts par projet et dernier statut lu d'un ticket. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class SqliteStatusMappingRepositoryIT {

    static final Instant T0 = Instant.parse("2026-12-18T09:00:00Z");

    @Inject
    StatusMappingRepository mappings;
    @Inject
    TrackerStatusRepository trackers;
    @Inject
    ProjectRepository projects;
    @Inject
    SessionRepository sessions;

    UUID project;

    @BeforeEach
    void projet() {
        project = UUID.randomUUID();
        projects.save(Project.create(project, ProjectName.of("Statuts " + project.toString().substring(0, 8)), null,
                null, T0));
    }

    @AfterEach
    void nettoyer() {
        projects.delete(project);
    }

    @Test
    void correspondanceEnregistreeRemplaceeEtRetiree() {
        assertThat(mappings.find(project)).isEmpty();
        StatusMapping a = StatusMapping.of(List.of("Backlog", "À faire"), List.of("En cours"), List.of("En recette"));
        mappings.save(project, a, T0);
        assertThat(mappings.find(project)).contains(a);
        StatusMapping b = StatusMapping.of(List.of(), List.of(), List.of("Livré"));
        mappings.save(project, b, T0.plusSeconds(1));
        assertThat(mappings.find(project)).contains(b);
        mappings.delete(project);
        assertThat(mappings.find(project)).isEmpty();
    }

    @Test
    void statutDuTicketEnregistreRemplaceEtSupprimeAvecLaSession() {
        Session s = Session.start(UUID.randomUUID(), project,
                Need.of("Le commercial relance les devis expirés depuis plus de trente jours."), null, T0);
        sessions.save(s, Questionnaire.empty());
        assertThat(trackers.find(s.id())).isEmpty();
        TrackerStatus todo = new TrackerStatus("AGD-1", "À faire", "new", T0);
        trackers.save(s.id(), todo);
        assertThat(trackers.find(s.id())).contains(todo);
        TrackerStatus review = new TrackerStatus("AGD-1", "En revue", null, T0.plusSeconds(5));
        trackers.save(s.id(), review);
        assertThat(trackers.find(s.id())).contains(review);
        trackers.delete(s.id());
        assertThat(trackers.find(s.id())).isEmpty();
        trackers.save(s.id(), todo);
        sessions.delete(s.id());
        assertThat(trackers.find(s.id())).isEmpty();
    }
}
