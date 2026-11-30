package fr.kawamind.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.exploration.Exploration;
import fr.kawamind.domain.exploration.Passage;
import fr.kawamind.domain.port.ExplorationCache;
import fr.kawamind.domain.port.ProjectRepository;
import fr.kawamind.domain.project.Project;
import fr.kawamind.domain.project.ProjectName;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T009 (025, V37) : explorations gardées, clé complète, purge au-delà de 200 par projet. */
@QuarkusTest
@org.junit.jupiter.api.parallel.Isolated
class SqliteExplorationCacheIT {

    static final Instant T0 = Instant.parse("2026-11-27T09:00:00Z");

    @Inject
    ExplorationCache cache;
    @Inject
    ProjectRepository projects;

    UUID project;

    @BeforeEach
    void projet() {
        project = UUID.randomUUID();
        projects.save(Project.create(project, ProjectName.of("Exploration " + project.toString().substring(0, 8)),
                null, null, T0));
    }

    @AfterEach
    void nettoyer() {
        projects.delete(project);
    }

    ExplorationCache.Key key(String ref, String model) {
        return new ExplorationCache.Key(project, ref, "c".repeat(64), "r".repeat(64), model, "f".repeat(64));
    }

    @Test
    void uneExplorationSeRetrouveParSaCleComplete() {
        Exploration e = Exploration.of("docs:s/a.docx", "Règles", "m",
                List.of(new Passage(2, "Règles — Conflits", "le commercial est alerté")), 1, 2);
        cache.save(key("docs:s/a.docx", "m"), e, T0);
        ExplorationCache.Kept kept = cache.find(key("docs:s/a.docx", "m")).orElseThrow();
        assertThat(kept.at()).isEqualTo(T0);
        assertThat(kept.exploration().passages()).containsExactly(new Passage(2, "Règles — Conflits",
                "le commercial est alerté"));
        assertThat(kept.exploration().discarded()).isEqualTo(1);
        assertThat(kept.exploration().corrected()).isEqualTo(2);
        assertThat(kept.exploration().title()).isEqualTo("Règles");
        assertThat(cache.find(key("docs:s/a.docx", "autre"))).isEmpty();
        assertThat(cache.find(new ExplorationCache.Key(project, "docs:s/a.docx", "d".repeat(64), "r".repeat(64), "m",
                "f".repeat(64)))).isEmpty();
        // la même clé est remplacée
        cache.save(key("docs:s/a.docx", "m"), Exploration.of("docs:s/a.docx", "Règles", "m", List.of(), 0, 0),
                T0.plusSeconds(1));
        assertThat(cache.find(key("docs:s/a.docx", "m")).orElseThrow().exploration().outcome())
                .isEqualTo(Exploration.Outcome.NOTHING);
    }

    @Test
    void auDelaDe200LesPlusAnciennesSontRetirees() {
        for (int i = 0; i < ExplorationCache.MAX_PER_PROJECT + 2; i++) {
            cache.save(key("docs:s/" + i + ".docx", "m"),
                    Exploration.of("docs:s/" + i + ".docx", "D" + i, "m", List.of(), 0, 0), T0.plusSeconds(i));
        }
        assertThat(cache.find(key("docs:s/0.docx", "m"))).isEmpty();
        assertThat(cache.find(key("docs:s/1.docx", "m"))).isEmpty();
        assertThat(cache.find(key("docs:s/2.docx", "m"))).isPresent();
        assertThat(cache.find(key("docs:s/201.docx", "m"))).isPresent();
    }
}
