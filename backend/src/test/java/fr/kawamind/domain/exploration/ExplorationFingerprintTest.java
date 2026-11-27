package fr.kawamind.domain.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 025, research.md R12 : une qualification vaut pour une consigne, un schéma et des seuils. */
class ExplorationFingerprintTest {

    @Test
    void laConsigneEtLesSeuilsChangentLEmpreinte() {
        String a = ExplorationFingerprint.of("consigne", QualificationThresholds.DEFAULT);
        assertThat(a).hasSize(64).isEqualTo(ExplorationFingerprint.of("consigne", QualificationThresholds.DEFAULT));
        assertThat(ExplorationFingerprint.of("consigne 2", QualificationThresholds.DEFAULT)).isNotEqualTo(a);
        assertThat(ExplorationFingerprint.of("consigne", new QualificationThresholds(0.9, 1.0, 0))).isNotEqualTo(a);
    }

    @Test
    void seuilsParDefaut() {
        QualificationThresholds t = QualificationThresholds.DEFAULT;
        assertThat(t.recall()).isEqualTo(0.95);
        assertThat(t.fidelity()).isEqualTo(1.0);
        assertThat(t.inventions()).isZero();
        assertThat(t.met(0.95, 1.0, 0)).isTrue();
        assertThat(t.met(0.94, 1.0, 0)).isFalse();
        assertThat(t.met(1.0, 0.99, 0)).isFalse();
        assertThat(t.met(1.0, 1.0, 1)).isFalse();
    }
}
