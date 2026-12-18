package fr.kawamind.domain.session;

import static fr.kawamind.domain.session.ImplementationStatus.IMPLEMENTED;
import static fr.kawamind.domain.session.ImplementationStatus.IN_PROGRESS;
import static fr.kawamind.domain.session.ImplementationStatus.READY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 033 (T002, research R2) : traduction d'un statut Jira en statut d'implémentation. */
class StatusMappingTest {

    @ParameterizedTest(name = "sans réglage, « {0} » ({1}) → {2}")
    @CsvSource({
            "À faire, new, READY",
            "En cours, indeterminate, IN_PROGRESS",
            "Terminé, done, IMPLEMENTED",
            "Bizarre, , READY",
            "Autre, inconnue, READY"})
    void sansReglageLaCategorieDecide(String name, String category, ImplementationStatus expected) {
        assertThat(StatusMapping.NONE.statusOf(name, category)).isEqualTo(expected);
    }

    @Test
    void laListeDuReglageLEmporteSurLaCategorie() {
        StatusMapping mapping = StatusMapping.of(List.of("Backlog"), List.of("En cours", "En revue"),
                List.of("En recette"));
        assertThat(mapping.statusOf("en recette", "indeterminate")).isEqualTo(IMPLEMENTED);
        assertThat(mapping.statusOf("EN REVUE", "indeterminate")).isEqualTo(IN_PROGRESS);
        assertThat(mapping.statusOf("Backlog", "new")).isEqualTo(READY);
        // hors listes : la catégorie
        assertThat(mapping.statusOf("Fermé", "done")).isEqualTo(IMPLEMENTED);
        assertThat(mapping.configured()).isTrue();
        assertThat(StatusMapping.NONE.configured()).isFalse();
    }

    @Test
    void laCibleEstLePremierStatutDeLaListe() {
        StatusMapping mapping = StatusMapping.of(List.of(), List.of("En cours", "En revue"), List.of("En recette"));
        assertThat(mapping.target(IN_PROGRESS)).contains("En cours");
        assertThat(mapping.target(IMPLEMENTED)).contains("En recette");
        assertThat(mapping.target(READY)).isEmpty();
        assertThat(mapping.target(ImplementationStatus.DRAFT)).isEmpty();
    }

    @Test
    void unStatutEnDoubleEstRefuseEtNomme() {
        assertThatThrownBy(() -> StatusMapping.of(List.of("En cours"), List.of("en cours"), List.of()))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(e.userMessage()).contains("en cours");
                });
    }

    @Test
    void nomsVidesOuTropLongsRefuses() {
        assertThatThrownBy(() -> StatusMapping.of(List.of(" "), List.of(), List.of()))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> StatusMapping.of(List.of("x".repeat(101)), List.of(), List.of()))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> StatusMapping.of(IntStream.range(0, 51).mapToObj(i -> "s" + i).toList(), List.of(),
                List.of())).isInstanceOf(DomainException.class);
    }

    @Test
    void lesNomsSontNettoyes() {
        StatusMapping mapping = StatusMapping.of(List.of("  À faire "), null, List.of());
        assertThat(mapping.ready()).containsExactly("À faire");
        assertThat(mapping.inProgress()).isEmpty();
    }

    /** 033 : sans liste « implémentée », le statut d'arrivée des tâches (023) vaut implémentée. */
    @Test
    void leStatutDArriveeDesTachesVautImplementeeSansReglage() {
        StatusMapping effective = StatusMapping.NONE.withArrival("Réalisée");
        assertThat(effective.statusOf("réalisée", "indeterminate")).isEqualTo(ImplementationStatus.IMPLEMENTED);
        assertThat(effective.target(ImplementationStatus.IMPLEMENTED)).contains("Réalisée");
        StatusMapping configured = StatusMapping.of(List.of(), List.of(), List.of("En recette"));
        assertThat(configured.withArrival("Réalisée")).isEqualTo(configured);
        assertThat(StatusMapping.of(List.of(), List.of("Réalisée"), List.of()).withArrival("Réalisée")
                .statusOf("Réalisée", "indeterminate")).isEqualTo(ImplementationStatus.IN_PROGRESS);
        assertThat(StatusMapping.NONE.withArrival(null)).isEqualTo(StatusMapping.NONE);
    }
}
