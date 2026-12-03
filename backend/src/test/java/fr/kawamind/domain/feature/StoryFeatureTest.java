package fr.kawamind.domain.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** 029 (data-model.md) : états de la feature d'une story et respect du choix de l'utilisateur. */
class StoryFeatureTest {

    static final UUID STORY = UUID.randomUUID();
    static final Instant T0 = Instant.parse("2026-12-02T09:00:00Z");
    static final Instant T1 = T0.plusSeconds(600);
    static final StoryFeature.Epic EPIC = new StoryFeature.Epic("FEAT-12", "Réservation");
    static final FeaturePageRef PAGE = new FeaturePageRef("123456", "Feature — Réservation");

    @Test
    void seulesUneFeatureTrouveeOuChoisieSeTransmettent() {
        assertThat(StoryFeature.found(STORY, EPIC, PAGE, T0).transmissible()).isTrue();
        assertThat(StoryFeature.chosen(STORY, PAGE, T0).transmissible()).isTrue();
        assertThat(StoryFeature.ambiguous(STORY, EPIC, List.of(PAGE), T0).transmissible()).isFalse();
        assertThat(StoryFeature.none(STORY, FeatureReason.NO_EPIC, null, T0).transmissible()).isFalse();
        assertThat(StoryFeature.excluded(STORY, T0).transmissible()).isFalse();
        assertThat(StoryFeature.found(STORY, EPIC, PAGE, T0).unreadable(T1).transmissible()).isFalse();
    }

    @Test
    void uneResolutionAutomatiqueNeChangePasUnChoixNiUnEcart() {
        StoryFeature automatic = StoryFeature.found(STORY, EPIC, new FeaturePageRef("9", "Autre"), T1);
        StoryFeature chosen = StoryFeature.chosen(STORY, PAGE, T0).resolvedAs(automatic);
        assertThat(chosen.mode()).isEqualTo(FeatureMode.CHOSEN);
        assertThat(chosen.page()).isEqualTo(PAGE);
        assertThat(chosen.checkedAt()).isEqualTo(T1);
        assertThat(StoryFeature.excluded(STORY, T0).resolvedAs(automatic).state()).isEqualTo(FeatureState.EXCLUDED);
        assertThat(StoryFeature.none(STORY, FeatureReason.NO_EPIC, null, T0).resolvedAs(automatic)).isEqualTo(automatic);
    }

    @Test
    void unePageChoisieRedevenueLisibleRedevientChoisie() {
        StoryFeature lost = StoryFeature.chosen(STORY, PAGE, T0).unreadable(T0);
        assertThat(lost.reason()).isEqualTo(FeatureReason.PAGE_UNREADABLE);
        assertThat(lost.readable(T1).state()).isEqualTo(FeatureState.CHOSEN);
        assertThat(StoryFeature.found(STORY, EPIC, PAGE, T0).unreadable(T0).readable(T1).state())
                .isEqualTo(FeatureState.FOUND);
    }

    @Test
    void lesCandidatesSontBorneesEtLesTitresCoupes() {
        List<FeaturePageRef> many = IntStream.range(1, 40).mapToObj(i -> new FeaturePageRef("" + i, "P" + i)).toList();
        assertThat(StoryFeature.ambiguous(STORY, EPIC, many, T0).candidates()).hasSize(StoryFeature.MAX_CANDIDATES);
        assertThat(new FeaturePageRef("1", "x".repeat(400)).title()).hasSize(FeaturePageRef.MAX_TITLE);
        assertThat(new FeaturePageRef("7", " ").title()).isEqualTo("Page 7");
    }

    @Test
    void unIdentifiantDePageNonNumeriqueEstRefuse() {
        assertThatThrownBy(() -> new FeaturePageRef("12a", "x")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new FeaturePageRef(null, "x")).isInstanceOf(DomainException.class);
    }

    @Test
    void laRaisonNeResteQuePourUneFeatureAbsenteOuIllisible() {
        StoryFeature s = new StoryFeature(STORY, FeatureMode.AUTO, FeatureState.FOUND, FeatureReason.NO_EPIC,
                "FEAT-1", "e", PAGE, List.of(), T0);
        assertThat(s.reason()).isNull();
    }
}
