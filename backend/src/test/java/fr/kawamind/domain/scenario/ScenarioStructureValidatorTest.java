package fr.kawamind.domain.scenario;

import fr.kawamind.domain.specification.SpecificationContent;
import fr.kawamind.domain.session.StoryNature;
import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.scenario.AcceptanceScenario.Kind;
import fr.kawamind.domain.specification.SourceRef;
import fr.kawamind.domain.specification.Specs;
import fr.kawamind.domain.specification.StructureViolations;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Règles 1 à 7 de contracts/scenario-format.md ; la règle 8 est vérifiée par le rendu Markdown. */
class ScenarioStructureValidatorTest {

    static final SourceRef NEED = new SourceRef(SourceRef.Kind.NEED_EXCERPT, null, "payer");

    static StructureViolations check(AcceptanceScenario... scenarios) {
        return ScenarioStructureValidator.validate(Specs.with(List.of(Specs.useCase("UC-01", NEED)), List.of(scenarios),
                List.of()));
    }

    static AcceptanceScenario sc(String asA, List<String> given, List<String> when, List<String> then) {
        return new AcceptanceScenario("SC-01-01", "UC-01", "Titre", Kind.NOMINAL, asA, given, when, then, false);
    }

    @Test
    void scenarioValide() {
        assertThat(check(Specs.scenario("SC-01-01", "UC-01", Kind.NOMINAL)).isEmpty()).isTrue();
        assertThat(check(sc("client", List.of(), List.of("je paie"), List.of("c'est payé"))).isEmpty()).isTrue();
    }

    @Test
    void regle1EnTantQueObligatoire() {
        assertThat(check(sc("  ", List.of(), List.of("a"), List.of("b"))).messages()).anyMatch(m -> m.contains("En tant que"));
    }

    @Test
    void regle2QuandObligatoire() {
        assertThat(check(sc("x", List.of(), List.of(), List.of("b"))).messages()).anyMatch(m -> m.contains("Quand"));
        assertThat(check(sc("x", List.of(), List.of(" "), List.of("b"))).messages()).anyMatch(m -> m.contains("Quand"));
        assertThat(check(sc("x", List.of(), List.of("a", ""), List.of("b"))).messages()).anyMatch(m -> m.contains("vide"));
    }

    @Test
    void regle3AlorsObligatoire() {
        assertThat(check(sc("x", List.of(), List.of("a"), List.of())).messages()).anyMatch(m -> m.contains("Alors"));
        assertThat(check(sc("x", List.of(), List.of("a"), List.of("b", " "))).messages()).anyMatch(m -> m.contains("Alors"));
    }

    @Test
    void regle4EtantDonneFacultatifSansEntreeVide() {
        assertThat(check(sc("x", List.of("ok", " "), List.of("a"), List.of("b"))).messages())
                .anyMatch(m -> m.contains("Étant donné"));
    }

    @Test
    void regle5UseCaseExistant() {
        assertThat(check(Specs.scenario("SC-02-01", "UC-02", Kind.NOMINAL)).messages())
                .anyMatch(m -> m.contains("use case référencé"));
    }

    @Test
    void regle6CodeFormatEtUnicite() {
        assertThat(check(Specs.scenario("SC-1-1", "UC-01", Kind.NOMINAL)).messages()).anyMatch(m -> m.contains("SC-<nn>-<nn>"));
        assertThat(check(Specs.scenario("SC-01-01", "UC-01", Kind.NOMINAL), Specs.scenario("SC-01-01", "UC-01", Kind.ERROR))
                .messages()).anyMatch(m -> m.contains("double"));
    }

    @Test
    void regle7MilleCaracteresParChamp() {
        assertThat(check(sc("x", List.of(), List.of("a".repeat(1001)), List.of("b"))).messages())
                .anyMatch(m -> m.contains("1 000"));
        assertThat(check(sc("x", List.of(), List.of("a".repeat(1000)), List.of("b"))).isEmpty()).isTrue();
    }

    @Test
    void titreObligatoire() {
        assertThat(check(new AcceptanceScenario("SC-01-01", "UC-01", " ", Kind.NOMINAL, "x", List.of(), List.of("a"),
                List.of("b"), false)).messages()).anyMatch(m -> m.contains("titre"));
    }

    static AcceptanceScenario acceptance(String code) {
        return new AcceptanceScenario(code, null, "Déploiement vérifié", Kind.NOMINAL, "équipe de livraison",
                List.of(), List.of("je lance le pipeline"), List.of("le module est déployé"), false);
    }

    @Test
    void storyTechniqueUnCasDAcceptationSansUseCaseEstAdmis() {
        SpecificationContent noUseCase = Specs.with(List.of(), List.of(acceptance("SC-00-01")), List.of());
        assertThat(ScenarioStructureValidator.validate(noUseCase, StoryNature.TECHNICAL).isEmpty()).isTrue();
        // la structure reste contrôlée
        AcceptanceScenario empty = new AcceptanceScenario("SC-00-01", null, "Titre", Kind.NOMINAL, " ", List.of(),
                List.of(), List.of("ok"), false);
        assertThat(ScenarioStructureValidator.validate(Specs.with(List.of(), List.of(empty), List.of()),
                StoryNature.TECHNICAL).messages()).anyMatch(m -> m.contains("En tant que"))
                .anyMatch(m -> m.contains("Quand"));
        // un use case cité qui n'existe pas reste une erreur
        AcceptanceScenario dangling = new AcceptanceScenario("SC-02-01", "UC-02", "Titre", Kind.NOMINAL, "équipe",
                List.of(), List.of("a"), List.of("b"), false);
        assertThat(ScenarioStructureValidator.validate(Specs.with(List.of(), List.of(dangling), List.of()),
                StoryNature.TECHNICAL).messages()).anyMatch(m -> m.contains("n'existe pas"));
    }

    @Test
    void storyFonctionnelleUnScenarioSansUseCaseEstRefuse() {
        SpecificationContent orphan = Specs.with(List.of(Specs.useCase("UC-01", NEED)),
                List.of(Specs.scenario("SC-01-01", "UC-01", Kind.NOMINAL), acceptance("SC-00-01")), List.of());
        assertThat(ScenarioStructureValidator.validate(orphan, StoryNature.FUNCTIONAL).messages())
                .anyMatch(m -> m.contains("SC-00-01") && m.contains("aucun use case"));
        assertThat(ScenarioStructureValidator.validate(orphan).messages())
                .anyMatch(m -> m.contains("aucun use case"));
    }
}
