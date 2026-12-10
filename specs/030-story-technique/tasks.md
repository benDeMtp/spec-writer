---
description: "Tâches de la feature 030 : story fonctionnelle ou technique"
---

# Tasks: Story fonctionnelle ou technique

**Input**: `specs/030-story-technique/` : plan.md, spec.md, research.md, data-model.md,
contracts/rest-api.md, contracts/llm-output.md, contracts/ui.md, quickstart.md.

**Tests** : obligatoires (constitution III, TDD). Chaque test est écrit et vu échouer avant le
code. `domain` et `application` sont couverts par des tests unitaires, car JaCoCo ne compte pas
les `@QuarkusTest`.

**Préalables bloquants** :
- l'amendement du principe II (R1) doit être approuvé par le mainteneur (T002) ;
- la PR #36 doit être fusionnée, ou la branche rebasée dessus (T001).

**Évaluation** : cinq consignes changent (R6). L'évaluation est relancée avec le vrai Copilot
(`-Peval`), **avec l'accord du mainteneur**, avant le commit final (T039).

**Abréviations** :

| Abréviation | Chemin |
|---|---|
| `BM` | `backend/src/main/java/fr/kawamind` |
| `BT` | `backend/src/test/java/fr/kawamind` |
| `BR` | `backend/src/main/resources` |
| `BTR` | `backend/src/test/resources` |
| `F` | `frontend/src/app` |
| `E` | `e2e/tests` |

## Format: `[ID] [P?] [Story] Description`

- **[P]** : parallélisable (fichiers différents, aucune dépendance sur une tâche non finie).
- **[USn]** : user story de spec.md.

## Phase 1: Setup

- [X] T001 Prérequis PR #36 : fusionnée dans `main`, puis `git rebase main` de
  `feature/033-story-technique`. À défaut, rebaser sur `fix/story-cloture-depuis-a-faire`. Il faut
  que `LlmOutputs.StoryDeserializer` (story entièrement vide = absente) soit présent.
- [X] T002 Amendement de `.specify/memory/constitution.md`, **après approbation du mainteneur** :
  - remplacer la puce « Chaque scénario DOIT être rattaché à un use case… » du principe II par les
    deux puces de research.md R1 ;
  - version 2.1.0, `Last Amended` 2026-12-08 ;
  - rapport d'impact en tête (MINOR, principe II étendu, gabarits inchangés).
- [X] T003 Migration `BR/db/migration/V41__story_nature.sql` selon data-model.md :
  - `alter table session add column nature text not null default 'FUNCTIONAL' check (nature in ('FUNCTIONAL', 'TECHNICAL'))` ;
  - table `project_technical_issue_type` : `project_id` PK avec `references project (id) on delete cascade`, `issue_types text not null check (json_valid(issue_types))`, `updated_at text not null`.

## Phase 2: Foundational

- [X] T004 [P] Test puis code : enum `BM/domain/session/StoryNature` (`FUNCTIONAL`, `TECHNICAL`).
  - Le record `BM/domain/session/Session` gagne `nature`, non nul.
  - `start`, `imported` et `importedAsIs` reçoivent la nature ; `withNature(nature, now)`.
  - Mettre à jour les 11 constructions, dont `SessionJpaRepository`, `JiraAccessTest` et
    `SelectKnowledgeTest`.
  - Tests dans `BT/domain/session/SessionTest`.
- [X] T005 Persistance : `SessionEntity.nature` et `SessionJpaRepository` (`save`, `toDomain`,
  listing `SessionListing.nature`). Test de dépôt : une session relue garde sa nature, et une
  ligne d'avant V41 vaut FUNCTIONAL.
- [X] T006 [P] Les demandes LLM portent la nature : `BM/domain/llm/GenerationRequest`,
  `EditRequest`, `MergeRequest`, `StructureImportRequest` et `BM/domain/port/ConversationLlm.ReviseRequest`
  gagnent `StoryNature nature`, FUNCTIONAL par défaut dans les constructeurs secondaires.
  `BM/infrastructure/llm/UserMessages` écrit `<nature-story>…</nature-story>` en tête des
  messages `generation`, `edit`, `merge`, `structure` et `revise` (contracts/llm-output.md).
  Test dans `BT/infrastructure/llm/UserMessagesTest`.
- [X] T007 Les cas d'usage passent la nature de la session aux demandes :
  - `GenerateSpecification.java:122` et `ProposeAiEdit.java:84` ;
  - `ImportJiraIssue.java:190`, `PushToJira.java:207` et `ProposeRevision.java:338` ;
  - `DraftValidation.produce` reçoit la nature.
  Tests existants adaptés, plus un test par cas d'usage vérifiant la nature transmise.
- [X] T008 Vues et création :
  - `SessionViews.SessionSummary` et `SessionDetail` exposent `nature` ;
  - `SessionResource.CreateRequest.nature` est facultatif, FUNCTIONAL par défaut ; une valeur
    inconnue donne 400 `VALIDATION_FAILED` ;
  - `StartSession` reçoit la nature ;
  - front : `F/core/sessions/sessions.model.ts` (`nature`) et `sessions.api.ts`.
  Test `@QuarkusTest @Isolated` `SessionResourceIT` (création technique, vue).

**Checkpoint** : une story peut être créée technique par l'API, et toutes les rédactions
connaissent sa nature.

## Phase 3: User Story 1 — Rédiger une story technique sans use case (P1) 🎯 MVP

**Goal** : une version sans use case, ni scénario, ni énoncé de story est rédigée et acceptée
pour une story technique.

**Independent Test** : sur une story technique dont la version a des use cases, la révision
« retirer use cases, scénarios et En tant que… » produit une version applicable.

- [X] T009 [P] [US1] Tests puis code, `BM/domain/specification/TraceabilityValidator` :
  `validate(…, StoryNature)`.
  - TECHNICAL : zéro use case accepté ; un use case présent garde ses règles (source, NOMINAL).
  - FUNCTIONAL : inchangé.
  - Test dans `BT/domain/specification/TraceabilityValidatorTest`.
- [X] T010 [P] [US1] Tests puis code, `BM/domain/specification/IdentifierAssigner` :
  `useCaseIndex = -1` donne `SC-00-nn` (compteur propre) et `useCaseCode` nul.
  - En FUNCTIONAL, c'est une violation « le scénario n'est rattaché à aucun use case ».
  - L'ancre `SCENARIO:i` se résout toujours.
  - La nature vient d'un paramètre de `assign`.
  - Test dans `IdentifierAssignerTest`.
- [X] T011 [US1] Tests puis code, `BM/application/specification/DraftValidation` :
  - la nature est passée aux validateurs ;
  - en TECHNICAL, `Discussion.missing` ne redemande pas les use cases retirés (R3) ;
  - à l'abandon, WARN au journal avec l'opération, le nombre de tentatives et les messages de
    violation (R5). Vérifier que ces messages ne citent pas de texte du besoin ; sinon, ne
    journaliser que le libellé de la règle ;
  - FUNCTIONAL sans use case à la dernière tentative : `ErrorCode.USE_CASE_REQUIRED` (422, action
    EDIT), avec le message de data-model.md (R4).
  Test dans `DraftValidationTest`.
- [X] T012 [P] [US1] Compétence `BR/prompts/skills/nature-story.md` selon
  contracts/llm-output.md, référencée dans `BR/prompts/skills/README.md`.
  - `[skill:nature-story]` est ajouté à `generate-specification.txt`, `edit-specification.txt`,
    `merge-conflict.txt`, `structure-imported-text.txt` et `revise-specification.txt`.
  - Les phrases qui imposent un use case ou un scénario NOMINAL sont nuancées par « pour une story
    fonctionnelle ».
  - `redaction-story.md` : « se vérifie par ses scénarios » ne vaut que pour une story
    fonctionnelle.
  - `SkillLibraryTest` : la compétence se développe.
- [X] T013 [P] [US1] `BM/domain/specification/InputFingerprint` inclut la nature seulement en
  TECHNICAL (R7). Test : les empreintes fonctionnelles sont inchangées, et l'empreinte technique
  diffère.
- [X] T014 [US1] Fixtures rejouées :
  - `BTR/llm-replay/30-*.json` et `e2e/fixtures/llm/30-*.json` : génération technique sans use
    case, révision qui retire use cases, scénarios et story ;
  - clés `userContains: ["<nature-story>TECHNICAL", "<fragment du besoin>"]`, noms placés avant
    les fixtures génériques.
  Test `@QuarkusTest @Isolated` de bout en bout : la révision s'applique (quickstart 2).
- [X] T015 [US1] Front, panneau de discussion (`F/features/specification/discussion-panel.component.ts`) :
  - l'erreur `USE_CASE_REQUIRED` affiche le bouton « Passer en story technique » à côté de
    « Réessayer » ;
  - le clic appelle `PUT /api/sessions/{id}/nature`, puis permet de réessayer.
  Test Vitest.

**Checkpoint** : MVP. La demande d'origine de l'utilisateur aboutit.

## Phase 4: User Story 2 — Dire et changer la nature (P1)

**Goal** : la nature se voit, se choisit et se change ; l'import Jira la propose.

**Independent Test** : créer une story technique, la voir badgée, la repasser en fonctionnelle
(confirmation si la version n'a pas de use case), versions intactes.

- [X] T016 [P] [US2] Tests puis code : `BM/application/session/ChangeStoryNature`.
  - Session introuvable : `SESSION_NOT_FOUND`.
  - Les versions ne sont pas touchées.
  - Ressource `PUT /api/sessions/{id}/nature` (contracts/rest-api.md) ; câblage dans `UseCaseProducer`.
  - Tests unitaires et `SessionResourceIT`.
- [X] T017 [P] [US2] Tests puis code, réglage par projet :
  - port `BM/domain/port/TechnicalIssueTypes`, avec `ProjectTechnicalIssueTypes` et `proposes(issueType)` ;
  - règles : « 0 à 20 types, 1 à 100 caractères, sans doublon (sans casse) », comparaison sans
    casse, type nul donne faux ;
  - `BM/infrastructure/persistence/project/SqliteTechnicalIssueTypes` ;
  - `BM/application/project/ManageTechnicalIssueTypes` ;
  - `BM/infrastructure/web/TechnicalIssueTypesResource` (`GET/PUT /api/projects/{id}/technical-issue-types`,
    `available` lu par `IssueTracker.issueTypes`, vide si Jira est injoignable) ;
  - câblage dans `UseCaseProducer`.
  Tests unitaires et `@QuarkusTest @Isolated`.
- [X] T018 [US2] Tests puis code, import Jira :
  - `JiraRestClient.ISSUE_FIELDS` ajoute `issuetype` ;
  - `BM/domain/jira/JiraIssue.issueType` (nullable) ;
  - `ImportJiraIssue.asIs` et `run` renseignent `linked_jira_ticket.issue_type` et proposent la
    nature par `TechnicalIssueTypes.proposes`.
  Tests : `ImportJiraIssueTest`, `JiraRestClient` IT WireMock (champ `issuetype`, absent toléré).
- [X] T019 [P] [US2] Front, composant `F/shared/ui/story-nature.component.ts` (contracts/ui.md) :
  - badge « Technique » ;
  - menu « Nature : … ▾ » avec annonce `status` ;
  - confirmation lors du passage en fonctionnelle si la dernière version n'a pas de use case
    (FR-011).
  Tests Vitest.
- [X] T020 [US2] Front, placement du composant :
  - badge seul : `F/features/home/home.page.ts` et `F/features/stories/stories-list.page.ts`,
    avec le filtre « Nature » (Toutes, Fonctionnelles, Techniques) ;
  - menu : en-têtes de `F/features/specification/specification.page.ts` et de la page
    Questionnaire.
  Tests Vitest des pages.
- [X] T021 [US2] Front, page Besoin `F/features/need/need.page.ts` : radios « Nature de la
  story » (Fonctionnelle cochée par défaut, Technique), avec la phrase d'aide de contracts/ui.md,
  envoyées à la création. Test Vitest.
- [X] T022 [US2] Front, réglages du projet :
  - `F/core/projects/technical-issue-types.api.ts` ;
  - `F/features/project-settings/technical-issue-types.component.ts`, rubrique « Stories
    techniques » (cases des types disponibles, saisie libre si la liste est vide) ;
  - `project-settings.page.ts`.
  Test Vitest.

**Checkpoint** : la nature est un objet de l'interface ; US1 et US2 forment le livrable P1.

## Phase 5: User Story 3 — Cas d'acceptation facultatifs (P2)

**Goal** : des scénarios sans use case sont rédigés, contrôlés, affichés et exportés.

**Independent Test** : sur une story technique, demander deux cas d'acceptation par la
discussion : ils apparaissent dans « Cas d'acceptation », dans l'export et dans l'aperçu Jira.

- [X] T023 [P] [US3] Tests puis code, `BM/domain/scenario/ScenarioStructureValidator` :
  `validate(content, nature)`.
  - TECHNICAL : `useCaseCode` nul accepté avec le code `SC-00-nn`, structure contrôlée.
  - FUNCTIONAL : inchangé.
  - Test dans `ScenarioStructureValidatorTest`.
- [X] T024 [P] [US3] Tests puis code, `BM/domain/specification/MarkdownRenderer` :
  - « Use cases » et « Scénarios » ne sont émis que s'ils ont un contenu ;
  - rubrique « Cas d'acceptation » / « Acceptance criteria » pour les scénarios sans use case ;
  - `anchors()` suit.
  Test `MarkdownRendererTest` (version sans use case, avec et sans cas d'acceptation).
- [X] T025 [US3] Front, `F/features/specification/specification.page.ts` :
  - sections « Use cases » et « Scénarios d'acceptation » conditionnelles ;
  - rubrique « Cas d'acceptation » (`scenariosOf` pour les scénarios sans use case) ;
  - `F/core/sessions/sessions.model.ts` : `useCaseCode` devient nullable ;
  - `F/features/interview/interview-document.component.ts` : le libellé « Autres scénarios »
    devient « Cas d'acceptation ».
  Tests Vitest.
- [X] T026 [US3] Fixture rejouée de révision qui ajoute deux cas d'acceptation à une story
  technique (`e2e/fixtures/llm/30-*.json`).

## Phase 6: User Story 4 — La suite de l'outil suit la nature (P2)

**Goal** : tâches, séances, agents et export fonctionnent sur une story technique sans use case.

**Independent Test** : sur une story technique sans use case ni module, proposer des tâches,
préparer une séance, ouvrir `get_feature` : rien ne réclame de use case.

- [X] T027 [P] [US4] Tests puis code, tâches :
  - `BM/domain/task/TaskProposalRequest.Basing.REQUIREMENTS` (ni modules ni use cases) ;
  - `TaskProposal` et `BM/infrastructure/llm/ai/guardrails/TasksGuardrail` acceptent la base
    `NONE` dans ce seul mode ;
  - `LlmSchemas.TASKS` : `basisKind` ∈ `MODULE | USE_CASE | NONE` ;
  - `LlmOutputs.tasks` ;
  - `BR/prompts/propose-tasks.txt` : sans modules ni use cases, découper d'après les exigences et
    les détails.
  Tests `TaskProposalTest`, `ProposeTasksTest` et `TasksAiTest`.
- [X] T028 [P] [US4] Test : `BT/domain/interview/WalkthroughTest`, version sans use case avec cas
  d'acceptation. Les arrêts sont SUMMARY, les scénarios orphelins et les exigences ; aucune
  exception. Corriger `Walkthrough` et `SourceUpdates` si besoin.
- [X] T029 [P] [US4] Agents :
  - `BM/application/agent/GetFeature.FeatureContent.nature` (MCP `get_feature`) ;
  - `BM/application/conversation/ResolveScreenContext` : « Story technique » dans le bloc de la
    story.
  Tests `GetFeatureTest` et `ResolveScreenContextTest`.
- [X] T030 [US4] Test `@QuarkusTest @Isolated` sur une story technique sans use case :
  - export Markdown sans rubrique vide ;
  - aperçu Jira ;
  - proposition de tâches rejouée (base NONE) ;
  - préparation d'une séance.

## Phase 7: Polish & Cross-Cutting

- [X] T031 [P] ArchUnit (`HexagonalArchitectureTest`) : `StoryNature` reste dans
  `domain/session` ; les règles par nature restent dans le domaine.
- [X] T032 [P] Golden case `BTR/golden/08-migration-technique/` :
  - `need.md` : migration de CD vers GitLab CI ;
  - `answers.json`, `expected.md`, nature TECHNICAL ;
  - `llm/*.json` rejoués par `GoldenSetIT`.
- [X] T033 Évaluation, code :
  - `BT/eval/EvalRuns` lit la nature d'un golden case ;
  - métrique `technicalNoInventedUseCase` ;
  - `StoryJudge` : ABSENT est conforme pour une story technique ;
  - cas de discussion `BTR/eval/discussion/…` : la révision « retirer use cases, scénarios et En
    tant que… » d'une story technique donne une version applicable (SC-001) ;
  - `baseline.json` : nouveau seuil `technicalNoInventedUseCase` 1.0, seuils fonctionnels
    inchangés (SC-003).
- [X] T034 E2E `E/us30-story-technique.spec.ts`, quickstart 1 à 6 :
  - fixtures `e2e/fixtures/llm/30-*.json` et bouchon WireMock du type de ticket ;
  - axe sans violation sur la page Besoin, sur la story (menu de nature, confirmation) et dans les
    réglages.
- [X] T035 Adapter les E2E et les fixtures existants dont `userContains` ou les textes comparés
  dépendent du début du message de rédaction (nouveau bloc `<nature-story>`) ou des rubriques
  vides.
- [X] T036 [P] Docs :
  - README : « Story fonctionnelle ou technique » ;
  - CONTRIBUTING : compétence `nature-story` ;
  - `e2e/fixtures/llm/README.md` : clé `<nature-story>` ;
  - CLAUDE.md : feature en cours 030.
- [X] T037 Gates :
  1. `rm -rf backend/target/jacoco.exec backend/target/test-data` ;
  2. `./mvnw -B verify -DskipDependencyCheck` (JaCoCo, ArchUnit, SpotBugs, PMD, front) ;
  3. E2E sur le jar.
- [X] T038 Relever les écarts à l'implémentation en fin de ce fichier.
- [ ] T039 Évaluation LLM (`./mvnw -pl backend verify -Peval`), **avec l'accord du mainteneur**,
  puis `ci/check-eval.sh` et commit de `last-run.json`.

## Dependencies & Execution Order

- **Setup** : T001 et T002 avant toute implémentation ; T003 avant T005 et T017.
- **Foundational** : T004 avant T005, T007 et T008 ; T006 avant T007.
- **US1** (T009 à T015) : après Foundational. C'est le MVP. T009 et T010 avant T011 ; T012 avant
  T014.
- **US2** (T016 à T022) : après Foundational, en parallèle d'US1 ; T015 utilise l'API de T016.
- **US3** (T023 à T026) : après T010 (`SC-00-nn`).
- **US4** (T027 à T030) : après US1 ; T030 après T024 et T027.
- **Polish** : à la fin ; T039 en dernier.

## Parallel Example

```text
T009 traçabilité  |  T010 assignation  |  T012 consignes  |  T013 empreinte
T016 changer la nature  |  T017 réglage types  |  T019 composant nature
T023 structure  |  T024 Markdown  |  T027 tâches  |  T029 agents
```

## Implementation Strategy

1. **MVP** : Foundational, puis US1. La story technique créée par l'API se rédige sans use case,
   et la demande de l'utilisateur aboutit.
2. **US2** : la nature visible et modifiable, et la proposition à l'import.
3. **US3, puis US4** : cas d'acceptation, puis le reste de l'outil.
4. **Gates**, puis l'évaluation avec l'accord du mainteneur.

## Écarts relevés à l'implémentation

- **Codes d'erreur** : une nature absente ou inconnue renvoie `VALIDATION_FAILED` en 422 (le code
  du projet), pas 400. Une session inconnue renvoie `NOT_FOUND`, pas `SESSION_NOT_FOUND`.
- **`IdentifierAssigner`** ne reçoit pas la nature : `useCaseIndex: -1` donne toujours `SC-00-nn`
  et un `useCaseCode` nul. C'est `ScenarioStructureValidator` qui refuse un tel scénario dans une
  story fonctionnelle (« le scénario n'est rattaché à aucun use case »). La règle reste dans le
  domaine, en un seul endroit.
- **Journal des refus (R5)** : la ligne d'abandon donne le code d'échec (`LLM_INVALID_OUTPUT`…), la
  story et le nombre de tentatives, pas le nom de l'opération. Les raisons sont les libellés de
  règle et les codes des éléments, jamais le texte.
- **Noms** : le port s'appelle `TechnicalIssueTypesRepository` ; la valeur du domaine
  `domain/project/TechnicalIssueTypes` (liste nettoyée, sans doublon, 20 types de 1 à 100
  caractères).
- **Front** : `StoryNatureStore` (`core/sessions`) propage le changement de nature entre le
  panneau de discussion et le menu de la page, sans rechargement. Ce store n'était pas prévu.
- **Réglage des types techniques** : la liste `available` est vide sans consentement Jira (ou si
  Jira échoue) ; la rubrique passe alors en saisie libre.
- **Tâches (R9)** : la demande transmet aussi les exigences (`<exigence code=…>`) et les détails
  (`<details>`), mais seulement en mode `REQUIREMENTS`. Le modèle rend `basisKind: NONE` avec un
  `basisRef` vide, que `LlmOutputs.tasks` accepte. Côté front, une tâche proposée de base `NONE`
  s'affiche « D'après les exigences ».
- **Évaluation** : une story technique sans cas d'acceptation ne compte aucun scénario dans
  `scenarioStructure` (au lieu d'un scénario non conforme). Le cas de discussion
  `revision-technique-retrait` vérifie les rubriques vidées (`emptied`) et n'a pas de terme
  attendu (`mustContain` vide).
- **E2E (T034)** : `us30-story-technique` couvre les points 1 à 5 du quickstart, plus la révision
  qui ajoute deux cas d'acceptation (T026). Le point 6 (export, aperçu Jira, tâches, séance) est
  couvert par `TaskResourceIT.storyTechniqueSansUseCaseExportApercuTachesEtSeance` (T030), avec le
  Jira simulé du test. Le même parcours en E2E aurait demandé un ticket lié et ses sous-tâches.
