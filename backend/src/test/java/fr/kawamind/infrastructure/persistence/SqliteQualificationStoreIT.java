package fr.kawamind.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.port.QualificationStore;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** T030 (025, V37) : qualifications locales enregistrées et remplacées, livrées lues dans le jar. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class SqliteQualificationStoreIT {

    @Inject
    QualificationStore store;
    @Inject
    EntityManager em;

    @AfterEach
    void nettoyer() {
        QuarkusTransaction.requiringNew().run(() -> em.createNativeQuery(
                "delete from model_qualification where model = 'it-modele'").executeUpdate());
    }

    @Test
    void uneQualificationLocaleSEnregistreEtSeRemplace() {
        Instant t = Instant.parse("2026-11-28T10:00:00Z");
        store.saveLocal(new Qualification("it-modele", 0.9, 1.0, 0.8, 0, 10, List.of("F-03", "F-07"), t, "f",
                Qualification.Origin.LOCAL));
        store.saveLocal(new Qualification("it-modele", 0.97, 1.0, 0.9, 0, 10, List.of(), t.plusSeconds(1), "f",
                Qualification.Origin.LOCAL));
        List<Qualification> mine = store.all().stream().filter(q -> q.model().equals("it-modele")).toList();
        assertThat(mine).singleElement().satisfies(q -> {
            assertThat(q.recall()).isEqualTo(0.97);
            assertThat(q.origin()).isEqualTo(Qualification.Origin.LOCAL);
            assertThat(q.missed()).isEmpty();
        });
        // les qualifications du mainteneur (qualifications.json) sont lues à côté des locales
        assertThat(store.all()).anySatisfy(q -> {
            assertThat(q.model()).isEqualTo("claude-haiku-5.5");
            assertThat(q.origin()).isEqualTo(Qualification.Origin.SHIPPED);
            assertThat(q.cases()).isEqualTo(8);
        });
    }
}
