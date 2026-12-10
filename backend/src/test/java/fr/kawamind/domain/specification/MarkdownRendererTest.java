package fr.kawamind.domain.specification;

import static org.assertj.core.api.Assertions.assertThat;

import fr.kawamind.domain.knowledge.ArchScope;
import fr.kawamind.domain.knowledge.ArchitectureModel.DeploymentFact;
import fr.kawamind.domain.knowledge.ArchitectureModel.Exchange;
import fr.kawamind.domain.knowledge.KnowledgeSelection;
import fr.kawamind.domain.scenario.AcceptanceScenario;
import fr.kawamind.domain.scenario.AcceptanceScenario.Kind;
import fr.kawamind.domain.session.Language;
import fr.kawamind.domain.sources.ModuleRef;
import fr.kawamind.domain.sources.Occurrence;
import fr.kawamind.domain.sources.PerimeterSnapshot;
import fr.kawamind.domain.sources.Qualification;
import fr.kawamind.domain.sources.Reason;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarkdownRendererTest {

    static final SourceRef NEED = new SourceRef(SourceRef.Kind.NEED_EXCERPT, null, "payer en ligne");

    static SpecificationContent spec(AcceptanceScenario scenario, List<Assumption> assumptions,
            List<Requirement> requirements) {
        return new SpecificationContent("Paiement", "Le client paie.", List.of(Specs.useCase("UC-01", NEED)),
                List.of(scenario), assumptions, requirements);
    }

    static AcceptanceScenario refused(boolean assumption) {
        return new AcceptanceScenario("SC-01-02", "UC-01", "Paiement refusé", Kind.ERROR, "client connecté",
                List.of("un panier de 3 articles"), List.of("je valide le paiement", "ma banque refuse la transaction"),
                List.of("un message m'indique que le paiement a échoué", "mon panier est conservé"), assumption);
    }

    @Test
    void exempleDuContratRenduALIdentique() {
        String md = MarkdownRenderer.render(spec(refused(false), List.of(), List.of()), Language.FR);
        assertThat(md).contains("""
                #### SC-01-02 : Paiement refusé
                - **En tant que** client connecté
                - **Étant donné** un panier de 3 articles
                - **Quand** je valide le paiement
                - **Et** ma banque refuse la transaction
                - **Alors** un message m'indique que le paiement a échoué
                - **Et** mon panier est conservé
                """);
    }

    @Test
    void sectionsEtMentionHypothese() {
        String md = MarkdownRenderer.render(spec(refused(true),
                List.of(new Assumption("H-01", "Paiement en euros", Assumption.Origin.TOOL_INFERENCE, null)),
                List.of(new Requirement("EF-01", Requirement.Category.FUNCTIONAL, "Envoyer un reçu"),
                        new Requirement("ET-01", Requirement.Category.TECHNICAL, "TLS 1.3"))), Language.FR);
        assertThat(md).startsWith("# Paiement\n\n## Résumé\n\nLe client paie.\n")
                .contains("## Use cases\n\n### UC-01 : Payer la commande\n")
                .contains("- **Acteur** : client connecté\n")
                .contains("- **Déroulement nominal** :\n  1. Le client valide le panier\n  2. Il paie\n")
                .contains("- **Préconditions** :\n  - Panier non vide\n")
                .contains("- **Source** : extrait du besoin « payer en ligne »")
                .contains("## Scénarios d'acceptation\n\n### UC-01 : Payer la commande\n\n#### SC-01-02 : Paiement refusé *(Hypothèse)*\n")
                .contains("## Hypothèses\n\n- **H-01** : Paiement en euros\n")
                .contains("## Exigences fonctionnelles\n\n- **EF-01** : Envoyer un reçu\n")
                .contains("## Exigences techniques\n\n- **ET-01** : TLS 1.3\n")
                .endsWith("TLS 1.3\n");
        assertThat(md.indexOf("## Résumé")).isLessThan(md.indexOf("## Use cases"));
        assertThat(md.indexOf("## Use cases")).isLessThan(md.indexOf("## Scénarios"));
        assertThat(md.indexOf("## Hypothèses")).isLessThan(md.indexOf("## Exigences fonctionnelles"));
    }

    @Test
    void motsClesEnAnglais() {
        String md = MarkdownRenderer.render(spec(refused(true), List.of(), List.of()), Language.EN);
        assertThat(md).contains("- **As a** client connecté\n- **Given** un panier")
                .contains("- **When** je valide").contains("- **And** ma banque").contains("- **Then** un message")
                .contains("*(Assumption)*").contains("## Summary").contains("## Acceptance scenarios")
                .contains("## Assumptions\n\nNone.").contains("## Functional requirements")
                .contains("### UC-01: Payer la commande").contains("#### SC-01-02: Paiement refusé")
                .contains("- **Actor**: client connecté");
    }

    @Test
    void texteSaisiEchappe() {
        AcceptanceScenario s = new AcceptanceScenario("SC-01-01", "UC-01", "# titre | *gras* {x} [lien](y)", Kind.NOMINAL,
                "client", List.of(), List.of("je tape `code`\net une ligne"), List.of("ok"), false);
        String md = MarkdownRenderer.render(spec(s, List.of(), List.of()), Language.FR);
        assertThat(md).contains("#### SC-01-01 : \\# titre \\| \\*gras\\* \\{x\\} \\[lien\\](y)")
                .contains("- **Quand** je tape \\`code\\`\\\n  et une ligne\n");
        assertThat(MarkdownRenderer.escape(null)).isEmpty();
    }

    @Test
    void retoursALaLigneConservesDansLesChampsSimples() {
        AcceptanceScenario s = new AcceptanceScenario("SC-01-01", "UC-01", "Titre\nsur deux lignes", Kind.NOMINAL,
                "client", List.of(), List.of("je saisis\n1. un\n- deux"), List.of("ok"), false);
        SpecificationContent c = new SpecificationContent("Paiement", "R", "", List.of(Specs.useCase("UC-01", NEED)),
                List.of(s), List.of(), List.of(new Requirement("EF-01", Requirement.Category.FUNCTIONAL, "ligne 1\r\nligne 2")));
        String md = MarkdownRenderer.render(c, Language.FR);

        // un titre reste sur une ligne ; ailleurs, saut de ligne forcé, sans créer de liste
        assertThat(md).contains("#### SC-01-01 : Titre sur deux lignes\n")
                .contains("- **Quand** je saisis\\\n  1\\. un\\\n  \\- deux\n")
                .contains("- **EF-01** : ligne 1\\\n  ligne 2\n");
    }

    @Test
    void resumeEtDetailsEnTexteRiche() {
        String table = "| Moyen | Frais |\n| --- | --- |\n| Carte | 0 € |";
        SpecificationContent c = new SpecificationContent("Paiement", "Le client **paie**.\n\n" + table,
                "# Règles\n\nDétail *important*.\n\n## Annexe\n\n### Sous-partie", List.of(Specs.useCase("UC-01", NEED)),
                List.of(refused(false)), List.of(), List.of());
        String md = MarkdownRenderer.render(c, Language.FR);

        assertThat(md).contains("## Résumé\n\nLe client **paie**.\n\n" + table + "\n\n## Détails\n\n")
                .contains("#### Règles\n\nDétail *important*.\n\n#### Annexe\n\n### Sous-partie\n\n## Use cases");
        assertThat(MarkdownRenderer.render(c, Language.EN)).contains("## Details\n\n");
    }

    @Test
    void sansDetailsPasDeSection() {
        String md = MarkdownRenderer.render(spec(refused(false), List.of(), List.of()), Language.FR);

        assertThat(md).doesNotContain("Détails").contains("## Résumé\n\nLe client paie.\n\n## Use cases");
    }

    @Test
    void unSouligneDeTitreNeCreePasDeTitre() {
        SpecificationContent c = new SpecificationContent("T", "Texte\n===\nSuite\n---", "",
                List.of(Specs.useCase("UC-01", NEED)), List.of(refused(false)), List.of(), List.of());

        assertThat(MarkdownRenderer.render(c, Language.FR)).contains("Texte\n\\===\nSuite\n\n---\n");
    }

    @Test
    void sourcesReponseEtHypothese() {
        SpecificationContent c = new SpecificationContent("T", "R", List.of(
                Specs.useCase("UC-01", new SourceRef(SourceRef.Kind.ANSWER, Specs.Q1, "carte bancaire")),
                Specs.useCase("UC-02", new SourceRef(SourceRef.Kind.ASSUMPTION, null, ""))), List.of(), List.of(), List.of());
        String md = MarkdownRenderer.render(c, Language.FR);
        assertThat(md).contains("- **Source** : réponse « carte bancaire »").contains("- **Source** : hypothèse\n");
    }

    @Test
    void sourcesDeLaConnaissance() {
        SpecificationContent c = new SpecificationContent("T", "R", List.of(
                Specs.useCase("UC-01", SourceRef.knowledge(SourceRef.Kind.JIRA_ISSUE, "FACT-7", "")),
                Specs.useCase("UC-02", SourceRef.knowledge(SourceRef.Kind.DOC_PAGE, "facturation/adr/adr-005.html", "")),
                Specs.useCase("UC-03", SourceRef.knowledge(SourceRef.Kind.ARCH_ELEMENT, "Facturation/Service Avoirs", ""))),
                List.of(), List.of(), List.of());
        assertThat(MarkdownRenderer.render(c, Language.FR)).contains("- **Source** : ticket FACT-7\n")
                .contains("- **Source** : page facturation/adr/adr-005.html\n")
                .contains("- **Source** : élément d'architecture Facturation/Service Avoirs\n");
    }

    @Test
    void messageDeLaDiscussionCiteParSonTitre() {
        SpecificationContent c = new SpecificationContent("T", "R", List.of(
                Specs.useCase("UC-01", SourceRef.knowledge(SourceRef.Kind.DISCUSSION,
                        "discussion:00000000-0000-0000-0000-000000000001#3", "Discussion du 11/11/2026, message 3"))),
                List.of(), List.of(), List.of());
        assertThat(MarkdownRenderer.render(c, Language.FR))
                .contains("- **Source** : Discussion du 11/11/2026, message 3\n");
    }

    @Test
    void documentJointCiteParSonNomSansExtrait() {
        SpecificationContent c = new SpecificationContent("T", "R", List.of(
                Specs.useCase("UC-01", SourceRef.knowledge(SourceRef.Kind.DOC_PAGE, "joint:CR COPIL.pdf",
                        "Le délai de rétractation est de 14 jours."))),
                List.of(), List.of(), List.of());
        assertThat(MarkdownRenderer.render(c, Language.FR)).contains("- **Source** : document joint CR COPIL.pdf\n")
                .doesNotContain("rétractation");
        assertThat(MarkdownRenderer.render(c, Language.EN)).contains("- **Source**: attached document CR COPIL.pdf\n")
                .doesNotContain("rétractation");
    }

    static final KnowledgeSelection FACTS = new KnowledgeSelection("h", List.of(),
            List.of(new KnowledgeSelection.ImpactedModule("Facturation/Service Avoirs", ArchScope.PROJECT),
                    new KnowledgeSelection.ImpactedModule("Comptabilité", ArchScope.COMMON)),
            List.of(new Exchange("Facturation/Service Avoirs", "Comptabilité", Exchange.Kind.INDIRECT, "Bus/Topic Avoirs"),
                    new Exchange("Facturation/Service Avoirs", "Editique", Exchange.Kind.MISSING, null)),
            List.of(new DeploymentFact(DeploymentFact.Kind.NOT_DEPLOYED, "Facturation/Service Avoirs", null),
                    new DeploymentFact(DeploymentFact.Kind.CROSS_INFRASTRUCTURE, "Facturation/Service Avoirs", "Comptabilité"),
                    new DeploymentFact(DeploymentFact.Kind.MULTIPLE_INSTANCES, "Comptabilité", null),
                    new DeploymentFact(DeploymentFact.Kind.SHARED_INFRASTRUCTURE, "Facturation/Service Avoirs", null)));

    @Test
    void rubriquesArchitectureEcartsEtEfforts() {
        SpecificationContent base = spec(refused(false), List.of(), List.of());
        SpecificationContent c = new SpecificationContent(base.title(), base.summary(), base.details(), base.useCases(),
                base.scenarios(), base.assumptions(), base.requirements(), List.of(new SpecificationContent.AdrDeviation(
                        "facturation/adr/adr-005.html", "Notification asynchrone", "Appel synchrone demandé")));
        String md = MarkdownRenderer.render(c, Language.FR, FACTS);
        assertThat(md).contains("""
                ## Architecture

                ### Modules impactés

                - Facturation/Service Avoirs *(propre au projet)*
                - Comptabilité *(commun)*

                ### Flux

                - Facturation/Service Avoirs → Comptabilité : flux existant, via Bus/Topic Avoirs
                - Facturation/Service Avoirs → Editique : **flux manquant, à créer**

                ## Écarts aux ADR

                - **facturation/adr/adr-005.html**
                  - Décision : Notification asynchrone
                  - Écart : Appel synchrone demandé

                ## Efforts supplémentaires (déploiement)

                - Facturation/Service Avoirs : aucune instance en production, à déployer
                - Facturation/Service Avoirs → Comptabilité : traverse des infrastructures (ouverture réseau ou exposition à prévoir)
                - Comptabilité : plusieurs instances en production
                - Facturation/Service Avoirs : dépend d'une infrastructure partagée
                """);
        assertThat(MarkdownRenderer.render(c, Language.EN, FACTS)).contains("## Additional effort (deployment)")
                .contains("*(project-specific)*").contains("## ADR deviations");
    }

    @Test
    void rubriquesCalculeesJamaisTireesDuContenu() {
        // les rubriques calculées viennent des faits ; sans faits, ni « Architecture » ni « Efforts »
        SpecificationContent c = spec(refused(false), List.of(), List.of());
        String md = MarkdownRenderer.render(c, Language.FR, KnowledgeSelection.EMPTY);
        assertThat(md).isEqualTo(MarkdownRenderer.render(c, Language.FR)).doesNotContain("## Architecture")
                .doesNotContain("## Efforts supplémentaires").doesNotContain("## Écarts aux ADR");
    }

    static final PerimeterSnapshot PERIMETER = new PerimeterSnapshot(
            List.of(entry("common-contract", "libs/common*contract", Qualification.IMPACTED,
                    "Définit l'énumération.", List.of(new Reason.Term("ContractStatus", 3)),
                    List.of(new Occurrence("libs/common*contract/Contract_Status.java", 3,
                            "ContractStatus", ""))),
                    entry("relance", "modules/relance", Qualification.TO_CHECK, null,
                            List.of(new Reason.Dependency(List.of(
                                    new ModuleRef(null, "facturation"),
                                    new ModuleRef(null, "relance")))), List.of()),
                    entry("demo-front", "front", Qualification.UNQUALIFIED, null,
                            List.of(new Reason.Term("CONTRACT_STATUS", 1)), List.of()),
                    entry("annuaire", "modules/annuaire", Qualification.NOT_IMPACTED,
                            "Simple commentaire.", List.of(new Reason.Term("ContractStatus", 1)),
                            List.of())),
            true);

    static PerimeterSnapshot.Entry entry(String name, String path,
            Qualification q, String why, List<Reason> reasons,
            List<Occurrence> occurrences) {
        return new PerimeterSnapshot.Entry(name, path, "rv", q, why, reasons, occurrences);
    }

    @Test
    void rubriqueModulesTouchesApresLArchitectureEchappee() {
        String md = MarkdownRenderer.render(spec(refused(false), List.of(), List.of()), Language.FR, FACTS, PERIMETER);
        assertThat(md).contains("""
                ## Modules touchés

                L'analyse du périmètre est incomplète : des modules peuvent manquer.

                ### Impactés

                - **common-contract** (rv/libs/common\\*contract) : Définit l'énumération.

                ### À vérifier

                - **relance** (rv/modules/relance) : dépend de facturation → relance
                - **demo-front** (rv/front) : contient CONTRACT\\_STATUS ×1
                """);
        // une ligne par module ; les non impactés et les preuves restent dans la discussion
        assertThat(md).doesNotContain("annuaire").doesNotContain("Non impactés").doesNotContain("Contract\\_Status.java");
        // une seule liste de modules : celle de l'analyse ; l'architecture garde les flux
        assertThat(md).doesNotContain("### Modules impactés").contains("### Flux");
        assertThat(md.indexOf("## Modules touchés")).isGreaterThan(md.indexOf("## Architecture"));
        assertThat(md.indexOf("## Modules touchés")).isLessThan(md.indexOf("## Écarts aux ADR") < 0 ? md.length()
                : md.indexOf("## Écarts aux ADR"));
        assertThat(MarkdownRenderer.render(spec(refused(false), List.of(), List.of()), Language.EN, FACTS, PERIMETER))
                .contains("## Affected modules").contains("### To check").contains("depends on facturation → relance");
        assertThat(MarkdownRenderer.anchors()).containsEntry("Modules touchés", "perimeter")
                .containsEntry("Affected modules", "perimeter");
    }

    @Test
    void sansInstantaneAucuneRubriqueModulesTouches() {
        SpecificationContent c = spec(refused(false), List.of(), List.of());
        assertThat(MarkdownRenderer.render(c, Language.FR, FACTS, null)).isEqualTo(MarkdownRenderer.render(c, Language.FR,
                FACTS)).doesNotContain("Modules touchés");
    }
    static SpecificationContent withStory(UserStory story, List<String> split) {
        SpecificationContent c = spec(refused(false), List.of(), List.of());
        return new SpecificationContent(c.title(), c.summary(), c.details(), c.useCases(), c.scenarios(),
                c.assumptions(), c.requirements(), c.adrDeviations(), story, split);
    }

    @Test
    void enonceDeStoryEnTeteAvecSesHypotheses() {
        UserStory story = new UserStory("client", "payer en ligne", "recevoir ma commande *vite*",
                java.util.Set.of(StoryPart.BENEFIT));
        String md = MarkdownRenderer.render(withStory(story, List.of()), Language.FR);
        assertThat(md).startsWith("""
                # Paiement

                > En tant que **client**, je veux **payer en ligne**, afin de **recevoir ma commande \\*vite\\*** (hypothèse).

                ## Résumé
                """);
        assertThat(md).doesNotContain("Découpage proposé");
        String en = MarkdownRenderer.render(withStory(new UserStory("customer", "to pay online", "get my order",
                java.util.Set.of(StoryPart.ROLE, StoryPart.CAPABILITY)), List.of()), Language.EN);
        assertThat(en).contains("> As a **customer** (assumption), I want **to pay online** (assumption), so that "
                + "**get my order**.");
    }

    @Test
    void decoupageProposeQuandLaStoryEstTropLarge() {
        UserStory story = new UserStory("client", "gérer ses commandes", "être autonome", java.util.Set.of());
        String md = MarkdownRenderer.render(withStory(story, List.of("Passer commande", "Annuler une commande")),
                Language.FR);
        assertThat(md).contains("""
                ## Découpage proposé

                Cette story est large : elle gagnerait à être découpée en plusieurs stories.

                1. Passer commande
                2. Annuler une commande

                ## Use cases
                """);
        assertThat(MarkdownRenderer.anchors()).containsEntry("Découpage proposé", "split")
                .containsEntry("Proposed split", "split");
    }

    @Test
    void sansStoryLeRenduResteCeluiDesVersionsAnterieures() {
        String md = MarkdownRenderer.render(spec(refused(false), List.of(), List.of()), Language.FR);
        assertThat(md).startsWith("# Paiement\n\n## Résumé\n").doesNotContain("Découpage proposé");
    }

    @Test
    void pointsOuvertsApresLesHypotheses() {
        SpecificationContent c = spec(refused(false), List.of(new Assumption("H-01", "Paiement par carte",
                Assumption.Origin.TOOL_INFERENCE, null)), List.of())
                .withOpenQuestions(List.of(
                        new OpenQuestion("Q-01", "Qui valide en l'absence du manager ?", "Paul D.",
                                java.time.LocalDate.of(2026, 11, 27), null, null),
                        new OpenQuestion("Q-02", "Quel plafond ?", "", null, null, null)));
        String fr = MarkdownRenderer.render(c, Language.FR);
        assertThat(fr).contains("""
                - **H-01** : Paiement par carte

                ## Points ouverts

                - **Q-01** : Qui valide en l'absence du manager ? (responsable : Paul D., échéance : 27/11/2026)
                - **Q-02** : Quel plafond ?
                """);
        assertThat(MarkdownRenderer.render(c, Language.EN))
                .contains("## Open questions\n\n- **Q-01**: Qui valide en l'absence du manager ? (owner: Paul D., due 2026-11-27)");
        assertThat(MarkdownRenderer.anchors()).containsEntry("Points ouverts", "open-questions");
    }

    @Test
    void sansPointOuvertLaRubriqueEstOmise() {
        assertThat(MarkdownRenderer.render(spec(refused(false), List.of(), List.of()), Language.FR))
                .doesNotContain("Points ouverts");
    }

    @Test
    void chaquePointRattacheAfficheSonElement() {
        SpecificationContent c = spec(refused(false), List.of(new Assumption("H-01", "Montant TTC",
                Assumption.Origin.TOOL_INFERENCE, null, new Anchor("UC-01", 2, false), null)), List.of())
                .withOpenQuestions(List.of(new OpenQuestion("Q-01", "Qui valide ?", null, null,
                        new Anchor("UC-01", 1, true), null)));
        String md = MarkdownRenderer.render(c, Language.FR);
        assertThat(md).contains("- **H-01** (UC-01, étape 2) : Montant TTC")
                .contains("- **Q-01** (UC-01, alternative 1) : Qui valide ?");
        assertThat(MarkdownRenderer.render(c, Language.EN)).contains("- **H-01** (UC-01, step 2): Montant TTC");
    }

    /** 030 (R8) : story technique sans use case ; les rubriques vides ne sont pas émises. */
    @Test
    void storyTechniqueSansUseCaseAvecEtSansCasDAcceptation() {
        SpecificationContent bare = new SpecificationContent("Migration de la CD", "Réalisé et reste à faire.",
                List.of(), List.of(), List.of(), List.of());
        String md = MarkdownRenderer.render(bare, Language.FR);
        assertThat(md).doesNotContain("## Use cases").doesNotContain("## Scénarios d'acceptation")
                .doesNotContain("## Cas d'acceptation").contains("## Résumé");

        fr.kawamind.domain.scenario.AcceptanceScenario acceptance = new fr.kawamind.domain.scenario.AcceptanceScenario(
                "SC-00-01", null, "Déploiement vérifié", fr.kawamind.domain.scenario.AcceptanceScenario.Kind.NOMINAL,
                "équipe de livraison", List.of(), List.of("je fusionne"), List.of("le module est déployé"), false);
        SpecificationContent withAcceptance = new SpecificationContent("Migration de la CD", "Réalisé.", List.of(),
                List.of(acceptance), List.of(), List.of());
        String fr = MarkdownRenderer.render(withAcceptance, Language.FR);
        assertThat(fr).contains("## Cas d'acceptation\n\n#### SC-00-01 : Déploiement vérifié")
                .doesNotContain("## Scénarios d'acceptation").doesNotContain("## Use cases");
        assertThat(MarkdownRenderer.render(withAcceptance, Language.EN)).contains("## Acceptance criteria");
        assertThat(MarkdownRenderer.anchors()).containsEntry("Cas d'acceptation", "acceptance")
                .containsEntry("Acceptance criteria", "acceptance");
    }
}
