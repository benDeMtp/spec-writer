package fr.kawamind.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.session.StatusMapping;
import fr.kawamind.domain.task.KnownStatus;
import fr.kawamind.support.InMemoryStatusMappings;
import fr.kawamind.support.InMemoryTaskWorkflows;
import fr.kawamind.support.JiraWorld;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T029 (033, US3) : lire, enregistrer et retirer la correspondance des statuts d'un projet. */
class ManageStatusMappingTest {

    static final UUID P = Project.DEFAULT_ID;

    final JiraWorld w = new JiraWorld();
    final InMemoryTaskWorkflows workflows = new InMemoryTaskWorkflows();
    final InMemoryStatusMappings mappings = new InMemoryStatusMappings();
    final List<UUID> reconciled = new ArrayList<>();
    ManageStatusMapping manage;

    @BeforeEach
    void setUp() {
        manage = new ManageStatusMapping(w.projects, mappings, workflows, reconciled::add, w.clock);
        workflows.known.put(P, List.of(new KnownStatus("À faire", "new", true),
                new KnownStatus("En cours", "indeterminate", true), new KnownStatus("Terminé", "done", true)));
    }

    @Test
    void sansReglageLesStatutsConnusSeulement() {
        ManageStatusMapping.View view = manage.view(P);
        assertThat(view.configured()).isFalse();
        assertThat(view.ready()).isEmpty();
        assertThat(view.inProgress()).isEmpty();
        assertThat(view.implemented()).isEmpty();
        assertThat(view.known()).extracting(KnownStatus::name).containsExactly("À faire", "En cours", "Terminé");
    }

    @Test
    void enregistrerReconcilieLesStoriesEtAjouteLesStatutsReglesInconnus() {
        ManageStatusMapping.View view = manage.save(P, List.of("À faire"), List.of("En cours"),
                List.of("En recette", "Terminé"));
        assertThat(view.configured()).isTrue();
        assertThat(view.implemented()).containsExactly("En recette", "Terminé");
        assertThat(view.known()).extracting(KnownStatus::name).containsExactly("À faire", "En cours", "Terminé",
                "En recette");
        assertThat(mappings.find(P)).contains(StatusMapping.of(List.of("À faire"), List.of("En cours"),
                List.of("En recette", "Terminé")));
        assertThat(reconciled).containsExactly(P);
    }

    @Test
    void unStatutEnDoubleEstRefuseEtRienNEstEnregistre() {
        assertThatThrownBy(() -> manage.save(P, List.of("En cours"), List.of("en cours"), List.of()))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(e.userMessage()).contains("en cours");
                });
        assertThat(mappings.find(P)).isEmpty();
        assertThat(reconciled).isEmpty();
    }

    @Test
    void retirerRevientAuxCategoriesEtReconcilie() {
        manage.save(P, List.of(), List.of(), List.of("En recette"));
        manage.remove(P);
        assertThat(mappings.find(P)).isEmpty();
        assertThat(reconciled).containsExactly(P, P);
    }

    @Test
    void projetInconnu() {
        assertThatThrownBy(() -> manage.view(UUID.randomUUID())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.PROJECT_NOT_FOUND));
    }
}
