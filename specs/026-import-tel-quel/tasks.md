---
description: "Tâches de la feature 026 : import d'un ticket Jira tel quel"
---

# Tasks: Import d'un ticket Jira tel quel

**Input**: `specs/026-import-tel-quel/`, avec plan.md, spec.md, research.md, data-model.md,
contracts/rest-api.md et quickstart.md.

**Tests** : obligatoires (constitution III, TDD). Chaque test est écrit et vu échouer avant le
code. JaCoCo ne compte pas les `@QuarkusTest` : `domain` et `application` sont couverts par des
tests unitaires (doubles en mémoire, `FakeLlmClient`). Les IT qui appellent WireMock Jira et
ArchUnit se lancent sous Maven.

**Évaluation** : aucune consigne LLM ne change ; l'empreinte de l'évaluation peut bouger si le
code LLM est touché (`ImportJiraIssue` ne l'est pas : seul un nouveau chemin sans modèle
s'ajoute). Vérifier `ci/check-eval.sh` en fin de feature.

**Abréviations** : `BM` = `backend/src/main/java/fr/kawamind`, `BT` =
`backend/src/test/java/fr/kawamind`, `BR` = `backend/src/main/resources`, `F` =
`frontend/src/app`.

## Format: `[ID] [P?] [Story] Description`

- **[P]** : parallélisable (fichiers différents, aucune dépendance sur une tâche non finie).
- **[USn]** : user story de spec.md.

## Phase 1: Setup

- [X] T001 Migration `BR/db/migration/V38__linked_jira_ticket_imported_text.sql` :
  `alter table linked_jira_ticket add column imported_text text check (imported_text is null or
  length(imported_text) <= 100000);` ; test `BT/infrastructure/persistence/MigrationV38IT.java`
  (colonne présente, nulle pour une ligne existante, refus au-delà de 100 000 caractères).

## Phase 2: Foundational

- [X] T002 [P] Test puis code : `Session.importedAsIs(id, projectId, need, title, now)` (origine
  `JIRA_IMPORT`, état `READY_TO_GENERATE`) dans `BM/domain/session/Session.java`, test dans
  `BT/domain/session/SessionTest.java`.
- [X] T003 [P] Test puis code : `LinkedJiraTicket` gagne `importedText` (nul pour les liens
  antérieurs, ≤ 100 000) et `textRefreshed(updated, hash, text, now)` dans
  `BM/domain/jira/LinkedJiraTicket.java` ; tests dans `BT/domain/jira/LinkedJiraTicketTest.java`.
- [X] T004 Persistance de `imported_text` dans l'adaptateur du dépôt des tickets liés
  (`BM/infrastructure/persistence/…LinkedTicket…`) ; IT d'aller-retour.
- [X] T005 [P] Champ `written` (aucune version) : `SessionViews.detail` et la vue de liste
  (`BM/infrastructure/web/SessionViews.java`, `SessionResource.java`) ; `ticketText` dans
  `SessionDetail` quand le lien a un `imported_text` ; tests dans
  `BT/infrastructure/web/SessionViewsTest.java`.
- [X] T006 [P] Front : `written`, `ticketText`, `ticketChanged` dans
  `F/core/sessions/sessions.model.ts` ; `written` dans le modèle de la vue Jira
  (`F/core/jira/…`).

**Checkpoint** : socle prêt (V38, domaine, vues).

## Phase 3: User Story 1 - Reprendre un ticket Jira tel quel (P1) 🎯 MVP

**Goal** : « Importer » crée une story liée sans version, sans Copilot.

**Independent Test** : quickstart P1.

- [X] T007 [US1] Tests `BT/application/jira/ImportJiraIssueAsIsTest.java` : story créée sans
  version ni appel LLM (le `FakeLlmClient` échoue s'il est appelé) ; consentement Copilot absent
  accepté ; texte entier dans `importedText`, besoin = début ≤ 10 000 (titre en tête si la
  description seule est trop courte, sinon `IMPORT_UNSTRUCTURABLE`) ; lien `linked_version_number
  = 0`, `IN_SYNC` ; ticket déjà lié sans version → session existante, aucun second import ;
  label 024 posé, échec d'étiquetage rendu en avertissement ; Jira injoignable → rien n'est créé.
- [X] T008 [US1] `ImportJiraIssue.asIs(key)` et `existing()` qui rend la session même sans version
  (`Imported.version` nullable) dans `BM/application/jira/ImportJiraIssue.java`.
- [X] T009 [US1] `POST /api/jira/issues/{key}/import` appelle `asIs` ; réponse sans version
  (`latestVersion: null`, `written: false`, `ticketText`) dans
  `BM/infrastructure/web/JiraIssueResource.java` ; IT WireMock
  `BT/infrastructure/web/JiraIssueImportAsIsIT.java` (201 puis 200, consentement Copilot absent).
- [X] T010 [US1] Page d'un ticket : un seul bouton « Importer » (consentement Jira seul), puis
  navigation vers `/sessions/:id` dans `F/features/search/item-detail.page.ts` (+ spec Vitest).

**Checkpoint** : US1 utilisable seule.

## Phase 4: User Story 2 - Voir et suivre une story sans spécification (P1)

**Goal** : la story non rédigée se lit et se suit partout.

**Independent Test** : quickstart P2 et P3.

- [X] T011 [P] [US2] Page de la story non rédigée dans
  `F/features/questionnaire/questionnaire.page.ts` : quand `written` est faux et qu'il n'y a ni
  lot ni réponse, titre « Pas encore de spécification rédigée », texte du ticket rendu en
  Markdown (`ticketText`, sinon le besoin), lien Jira, actions « Rédiger la spécification »
  (principale) et « Discuter avec l'IA » ; pas de contrôle des tickets proches ; spec Vitest.
- [X] T012 [P] [US2] Liste des spécifications : libellé « Pas encore rédigée » quand `written` est
  faux, lien vers `/sessions/:id` dans `F/features/sessions/sessions.page.ts` (+ spec).
- [X] T013 [US2] Vue Tickets Jira : `written` dans la projection `ListedIssue`
  (`BM/domain/…/ListedIssue.java`, `BM/infrastructure/knowledge/SqliteListedIssues.java`) ; test
  IT de la projection.
- [X] T014 [US2] Front vue Jira : « Pas encore rédigée » à la place de l'état de synchro quand
  `written` est faux, lien « Ouvrir la story » dans `F/features/jira-issues/jira-issues.page.ts`
  (+ spec).
- [X] T015 [US2] Ticket modifié (R7) : `ticketChanged` dans la vue d'une story sans version, d'après
  la date du ticket dans l'index Jira comparée à `last_known_updated` ; tests unitaires de la règle
  et de la vue.
- [X] T016 [US2] `RefreshImportedText(sessionId)` dans
  `BM/application/jira/RefreshImportedText.java` (relit le ticket, met à jour besoin, texte
  complet, empreinte et date ; refus `VALIDATION_FAILED` si une version existe) ; tests dans
  `BT/application/jira/RefreshImportedTextTest.java` ; route
  `POST /api/sessions/{id}/ticket-text` ; câblage `UseCaseProducer`.
- [X] T017 [US2] Front : bandeau « Le ticket a changé dans Jira » et bouton « Reprendre le texte du
  ticket » sur la page de la story (+ spec).
- [X] T018 [US2] Agents (R9) : `GetFeature` rend une story sans version (`version` nul,
  `written: false`, `markdown` = texte du ticket, `tasks` vides) au lieu de `NOT_FOUND` dans
  `BM/application/agent/GetFeature.java` ; tests dans `BT/application/agent/GetFeatureTest.java`.

**Checkpoint** : US1 + US2 livrables.

## Phase 5: User Story 3 - Faire rédiger la spécification plus tard (P2)

**Goal** : de la story non rédigée à la v1 par le questionnaire.

**Independent Test** : quickstart P4.

- [X] T019 [US3] Tests `BT/application/session/StartQuestioningTest.java` : premier lot déduit du
  besoin ; rien à demander → reste prête à générer ; refus si questions ou version existantes ;
  consentement Copilot exigé.
- [X] T020 [US3] `StartQuestioning` dans `BM/application/session/StartQuestioning.java` (via
  `NextBatch`), route `POST /api/sessions/{id}/questioning` dans `SessionResource.java`, câblage
  `UseCaseProducer` ; IT de la route.
- [X] T021 [US3] `GenerateSpecification` met le lien Jira d'une session liée à jour à chaque
  version créée (`LOCAL_AHEAD`, `linked_version_number` reste 0) dans
  `BM/application/specification/GenerateSpecification.java` ; test unitaire.
- [X] T022 [US3] Front : « Rédiger la spécification » appelle `/questioning` puis affiche le lot ;
  consentement Copilot demandé comme ailleurs ; « Terminer le questionnaire » reste visible
  pendant un lot ; « Discuter avec l'IA » ouvre une nouvelle conversation préremplie « À propos de
  la story KEY : titre » (R6) dans `F/features/questionnaire/questionnaire.page.ts` et
  `F/features/conversation/conversation.page.ts` (+ specs).
- [X] T023 [US3] Page de spécification : « Retour au questionnaire » montré pour une session
  `JIRA_IMPORT` qui a des questions dans `F/features/specification/specification.page.ts`
  (+ spec).

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T024 E2E `e2e/tests/us26-import-tel-quel.spec.ts` : import sans consentement Copilot, story
  non rédigée dans les deux listes, rédaction par questionnaire (fixtures de rejeu
  `e2e/fixtures/llm/84-…json` pour les questions et la génération), accessibilité.
- [X] T025 Documentation : README (import d'un ticket), CLAUDE.md (feature en cours 026),
  contrats et écarts dans `specs/026-import-tel-quel/`.
- [X] T026 Gates (en demandant d'abord à l'utilisateur d'arrêter l'outil), `ci/check-eval.sh`,
  puis commits par groupe logique.

## Dependencies & Execution Order

- Phase 1 → Phase 2 → US1 → US2 → US3 → Polish.
- US2 a besoin des stories créées par US1 ; US3 a besoin de la page de la story (T011).
- Dans chaque story : tests, puis domaine et application, puis web, puis front.

## Parallel Example

- Phase 2 : T002, T003, T005, T006 ensemble.
- US2 : T011 et T012 ensemble, puis T013 → T014.

## Implementation Strategy

1. MVP : Phase 1, Phase 2, US1 (l'import tel quel fonctionne, la story s'ouvre).
2. US2 : la story est lisible et suivie partout.
3. US3 : la rédaction depuis la story.
