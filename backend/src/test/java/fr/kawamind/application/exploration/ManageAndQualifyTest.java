package fr.kawamind.application.exploration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.exploration.Qualification;
import fr.kawamind.domain.exploration.RenderedPassage;
import fr.kawamind.domain.port.ModelCapacities;
import fr.kawamind.domain.settings.ModelCapacity;
import fr.kawamind.support.FakeExplorationLlm;
import fr.kawamind.support.InMemoryExplorationModelSetting;
import fr.kawamind.support.InMemoryQualificationStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** T035, T041 (025, US3, US5) : réglage du modèle d'exploration et qualification locale. */
class ManageAndQualifyTest {

    static final String DOC = "# Conflits\nLe commercial est alerté d'un chevauchement.\n";
    static final List<QualificationScoring.Case> CORPUS = List.of(
            new QualificationScoring.Case("L01", "Règles", DOC, "Qui est alerté ?",
                    List.of(new QualificationScoring.Fact("L01-F1", "le commercial est alerté"))),
            new QualificationScoring.Case("L02", "Règles", DOC, "Quel est le tarif ?", List.of()));

    final List<String> available = new ArrayList<>(List.of("auto", "claude-haiku-5.5", "kimi-k3"));
    final InMemoryExplorationModelSetting setting = new InMemoryExplorationModelSetting();
    final InMemoryQualificationStore store = new InMemoryQualificationStore();
    final List<ModelCapacity> capacities = List.of(new ModelCapacity("claude-haiku-5.5", "Claude Haiku 5.5", 936_000,
            1_000_000, null), new ModelCapacity("kimi-k3", "Kimi K3", 128_000, 128_000, null));
    final ModelCapacities caps = new ModelCapacities() {
        @Override
        public OptionalInt promptTokens() {
            return OptionalInt.of(936_000);
        }

        @Override
        public List<ModelCapacity> all() {
            return capacities;
        }
    };
    final ExplorationModel model = new ExplorationModel(caps, () -> available, setting, store, "f");
    final ManageExplorationModel manage = new ManageExplorationModel(model, setting, () -> available, () -> capacities,
            () -> CORPUS);
    final FakeExplorationLlm llm = new FakeExplorationLlm();

    QualifyModel qualify() {
        return new QualifyModel(llm, store, manage, model, () -> available, () -> CORPUS,
                () -> Instant.parse("2026-11-28T10:00:00Z"), Runnable::run);
    }

    @Test
    void etatDesModelesEtChoixLimiteAuxModelesQualifies() {
        store.all.add(new Qualification("claude-haiku-5.5", 0.97, 1.0, 0.9, 0, 8, List.of(), Instant.EPOCH, "f",
                Qualification.Origin.SHIPPED));

        ManageExplorationModel.View v = manage.view();
        assertThat(v.models()).extracting(ManageExplorationModel.ModelState::id).containsExactly("claude-haiku-5.5",
                "kimi-k3");
        assertThat(v.models().getFirst()).satisfies(m -> {
            assertThat(m.name()).isEqualTo("Claude Haiku 5.5");
            assertThat(m.verdict()).isEqualTo("QUALIFIED");
            assertThat(m.origin()).isEqualTo("SHIPPED");
            assertThat(m.recall()).isEqualTo(0.97);
            assertThat(m.requests()).isEqualTo(2);
        });
        assertThat(v.models().get(1).verdict()).isEqualTo("NONE");
        assertThat(v.fallback()).isEqualTo(ExplorationModel.NOT_SET);

        assertThat(manage.choose("claude-haiku-5.5").effective()).isEqualTo("claude-haiku-5.5");
        assertThatThrownBy(() -> manage.choose("kimi-k3")).isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code()).isEqualTo(ErrorCode.MODEL_NOT_QUALIFIED));
        assertThatThrownBy(() -> manage.choose("inconnu")).isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code()).isEqualTo(ErrorCode.MODEL_UNAVAILABLE));
        assertThat(manage.choose(null).chosen()).isNull();
    }

    @Test
    void laQualificationLocaleDemandeUneConfirmationPuisEnregistreLeResultat() {
        assertThatThrownBy(() -> qualify().start("kimi-k3", false)).isInstanceOf(DomainException.class)
                .satisfies(e -> {
                    assertThat(((DomainException) e).code()).isEqualTo(ErrorCode.CONFIRMATION_REQUIRED);
                    assertThat(((DomainException) e).userMessage()).contains("2 requêtes");
                });
        assertThat(llm.prompts).isEmpty();
        llm.passages("corpus:L01", new RenderedPassage(0, "Le commercial est alerté d'un chevauchement."));

        QualifyModel q = qualify();
        q.start("kimi-k3", true);

        QualifyModel.Progress p = q.current().orElseThrow();
        assertThat(p.state()).isEqualTo(QualifyModel.State.DONE);
        assertThat(p.done()).isEqualTo(2);
        assertThat(p.result().verdict("f")).isEqualTo(Qualification.Verdict.QUALIFIED);
        assertThat(store.all()).singleElement().satisfies(x -> assertThat(x.origin()).isEqualTo(Qualification.Origin.LOCAL));
        assertThat(llm.models).containsOnly("kimi-k3");
        // qualifié sur ce poste : il devient sélectionnable
        assertThat(manage.choose("kimi-k3").effective()).isEqualTo("kimi-k3");
    }

    @Test
    void uneQualificationInterrompueNEnregistreRien() {
        llm.failures.put("corpus:L02", ErrorCode.LLM_UNAVAILABLE);
        QualifyModel q = qualify();
        q.start("kimi-k3", true);
        assertThat(q.current().orElseThrow().state()).isEqualTo(QualifyModel.State.FAILED);
        assertThat(q.current().orElseThrow().reason()).isEqualTo("le modèle d'exploration n'a pas répondu");
        assertThat(store.all()).isEmpty();
        assertThatThrownBy(() -> qualify().start("absent", true)).isInstanceOf(DomainException.class);
    }
}
