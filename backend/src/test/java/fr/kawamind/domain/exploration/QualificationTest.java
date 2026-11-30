package fr.kawamind.domain.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** T029 (025, research.md R12) : verdict d'une qualification et choix entre livrée et locale. */
class QualificationTest {

    static final Instant T = Instant.parse("2026-11-28T10:00:00Z");

    static Qualification q(double recall, String fingerprint, Qualification.Origin origin, Instant at) {
        return new Qualification("claude-haiku-5.5", recall, 1.0, 0.9, 0, 12, List.of(), at, fingerprint, origin);
    }

    @Test
    void verdictSelonLesSeuilsEtLEmpreinte() {
        assertThat(q(0.97, "f", Qualification.Origin.SHIPPED, T).verdict("f")).isEqualTo(Qualification.Verdict.QUALIFIED);
        assertThat(q(0.90, "f", Qualification.Origin.SHIPPED, T).verdict("f"))
                .isEqualTo(Qualification.Verdict.NOT_RELIABLE);
        assertThat(q(0.97, "ancienne", Qualification.Origin.SHIPPED, T).verdict("f"))
                .isEqualTo(Qualification.Verdict.STALE);
        assertThat(new Qualification("m", 1.0, 0.99, 1.0, 0, 3, List.of(), T, "f", Qualification.Origin.LOCAL)
                .verdict("f")).isEqualTo(Qualification.Verdict.NOT_RELIABLE);
    }

    @Test
    void laPlusRecenteSurLEmpreinteEnVigueurFaitFoi() {
        Qualification shipped = q(0.97, "f", Qualification.Origin.SHIPPED, T);
        Qualification local = q(0.90, "f", Qualification.Origin.LOCAL, T.plusSeconds(60));
        Qualification stale = q(0.99, "ancienne", Qualification.Origin.LOCAL, T.plusSeconds(120));
        assertThat(Qualification.best(List.of(shipped, local, stale), "f")).contains(local);
        assertThat(Qualification.best(List.of(stale), "f")).contains(stale);
        assertThat(Qualification.best(List.of(), "f")).isEmpty();
    }
}
