package fr.kawamind.domain.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 025 : issue d'une exploration, plafond des passages, réutilisation. */
class ExplorationTest {

    static final List<Passage> PASSAGES = List.of(new Passage(0, "D", "a".repeat(40)),
            new Passage(1, "D — B", "b".repeat(40)), new Passage(2, "D — C", "c".repeat(40)));

    @Test
    void issueSelonLesPassages() {
        assertThat(Exploration.of("r", "D", "m", PASSAGES, 1, 0).outcome()).isEqualTo(Exploration.Outcome.EXPLORED);
        assertThat(Exploration.of("r", "D", "m", List.of(), 2, 0).outcome()).isEqualTo(Exploration.Outcome.NOTHING);
        Exploration failed = Exploration.failed("r", "D", "m", "le modèle n'a pas répondu à temps");
        assertThat(failed.outcome()).isEqualTo(Exploration.Outcome.FAILED);
        assertThat(failed.failure()).contains("à temps");
        assertThat(failed.cacheable()).isFalse();
        assertThat(Exploration.of("r", "D", "m", List.of(), 0, 0).cacheable()).isTrue();
    }

    @Test
    void plafondGardeLOrdreDuDocumentEtCompteLeSurplus() {
        Exploration capped = Exploration.of("r", "D", "m", PASSAGES, 0, 0).capToPart(90);
        assertThat(capped.passages()).extracting(Passage::section).containsExactly(0, 1);
        assertThat(capped.overflow()).isEqualTo(1);
        assertThat(capped.chars()).isEqualTo(80);
    }

    @Test
    void reutiliseeEtRepli() {
        Instant at = Instant.parse("2026-11-20T10:00:00Z");
        Exploration e = Exploration.of("r", "D", "m", PASSAGES, 0, 0).reusedFrom(at).withFallback("NOT_SET");
        assertThat(e.reused()).isTrue();
        assertThat(e.reusedAt()).isEqualTo(at);
        assertThat(e.fallback()).isEqualTo("NOT_SET");
    }
}
