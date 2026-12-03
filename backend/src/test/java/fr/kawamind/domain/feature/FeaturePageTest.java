package fr.kawamind.domain.feature;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 029 (R6, R8) : texte d'une page de feature dans sa place, et fraîcheur de sa vérification. */
class FeaturePageTest {

    static final Instant T0 = Instant.parse("2026-12-02T09:00:00Z");

    static FeaturePage page(List<FeaturePage.Section> sections) {
        return new FeaturePage(UUID.randomUUID(), "42", "Feature", 3, T0, sections, T0, T0);
    }

    @Test
    void lesSectionsPassentDansLOrdreJusquaLaPlace() {
        FeaturePage p = page(List.of(new FeaturePage.Section("intro", null, "Les assistantes réservent."),
                new FeaturePage.Section("regles", "Règles", "Annulation 24 h avant."),
                new FeaturePage.Section("annexe", "Annexe", "x".repeat(500))));
        FeaturePage.Cut all = p.text(10_000);
        assertThat(all.truncated()).isFalse();
        assertThat(all.text()).startsWith("Les assistantes réservent.").contains("## Règles\n\nAnnulation 24 h avant.");
        FeaturePage.Cut cut = p.text(120);
        assertThat(cut.truncated()).isTrue();
        assertThat(cut.text()).contains("Annulation").doesNotContain("Annexe").endsWith(FeaturePage.TRUNCATED);
        assertThat(p.fullText()).contains("## Annexe");
    }

    @Test
    void unePremiereSectionTropLongueEstCoupeeElleMeme() {
        FeaturePage.Cut cut = page(List.of(new FeaturePage.Section("a", "A", "y".repeat(1000)))).text(200);
        assertThat(cut.truncated()).isTrue();
        assertThat(cut.text().length()).isLessThanOrEqualTo(200);
    }

    @Test
    void laVersionEstAVerifierApresUneMinute() {
        FeaturePage p = page(List.of());
        assertThat(p.stale(T0.plusSeconds(30))).isFalse();
        assertThat(p.stale(T0.plusSeconds(61))).isTrue();
        assertThat(p.verified(T0.plusSeconds(61)).stale(T0.plusSeconds(90))).isFalse();
    }
}
