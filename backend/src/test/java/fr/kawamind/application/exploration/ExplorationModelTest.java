package fr.kawamind.application.exploration;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.domain.settings.ModelCapacity;
import fr.kawamind.support.InMemoryExplorationModelSetting;
import fr.kawamind.support.InMemoryQualificationStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** T015, T034 (025, research.md R11) : modèle d'exploration et replis. */
class ExplorationModelTest {

    final List<String> available = new ArrayList<>(List.of("claude-sonnet-5.5", "claude-haiku-5.5", "kimi-k3"));
    final InMemoryExplorationModelSetting setting = new InMemoryExplorationModelSetting();
    final InMemoryQualificationStore qualifications = new InMemoryQualificationStore();
    final ModelCapacities capacities = new ModelCapacities() {
        @Override
        public OptionalInt promptTokens() {
            return OptionalInt.of(936_000);
        }

        @Override
        public List<ModelCapacity> all() {
            return List.of(new ModelCapacity("claude-haiku-5.5", "Claude Haiku 5.5", 936_000, 1_000_000, null),
                    new ModelCapacity("kimi-k3", "Kimi K3", 100_000, 128_000, null));
        }
    };

    ExplorationModel model() {
        return new ExplorationModel(capacities, () -> available, setting, qualifications, "f");
    }

    void qualify(String model, double recall, String fingerprint) {
        qualifications.all.add(new Qualification(model, recall, 1.0, 1.0, 0, 8, List.of(), Instant.EPOCH, fingerprint,
                Qualification.Origin.SHIPPED));
    }

    @Test
    void sansReglageLeModeleDeLaGeneration() {
        ExplorationModel.Resolved r = model().resolve();
        assertThat(r.modelId()).isNull();
        assertThat(r.fallback()).isEqualTo(ExplorationModel.NOT_SET);
        assertThat(r.window()).isEqualTo(936_000 * 3 - 20_000);
        assertThat(new ExplorationModel(ModelCapacities.UNKNOWN).resolve().window())
                .isEqualTo(ExplorationModel.DEFAULT_WINDOW);
    }

    @Test
    void unModeleQualifieEtDisponibleEstRetenuAvecSaFenetre() {
        qualify("kimi-k3", 0.97, "f");
        setting.chosen = "kimi-k3";
        ExplorationModel.Resolved r = model().resolve();
        assertThat(r.modelId()).isEqualTo("kimi-k3");
        assertThat(r.fallback()).isNull();
        assertThat(r.window()).isEqualTo(100_000 * 3 - 20_000);
    }

    @Test
    void repliSiIndisponibleNonQualifieOuARequalifier() {
        setting.chosen = "claude-haiku-5.5";
        assertThat(model().resolve().fallback()).isEqualTo(ExplorationModel.NOT_QUALIFIED);
        qualify("claude-haiku-5.5", 0.80, "f");
        assertThat(model().resolve().fallback()).isEqualTo(ExplorationModel.NOT_QUALIFIED);
        qualifications.all.clear();
        qualify("claude-haiku-5.5", 0.99, "ancienne");
        assertThat(model().resolve().fallback()).isEqualTo(ExplorationModel.NOT_QUALIFIED);
        assertThat(model().verdict("claude-haiku-5.5")).isEqualTo(Qualification.Verdict.STALE);
        qualify("claude-haiku-5.5", 0.99, "f");
        assertThat(model().resolve().modelId()).isEqualTo("claude-haiku-5.5");
        available.remove("claude-haiku-5.5");
        assertThat(model().resolve().fallback()).isEqualTo(ExplorationModel.UNAVAILABLE);
        assertThat(model().resolve().modelId()).isNull();
    }
}
