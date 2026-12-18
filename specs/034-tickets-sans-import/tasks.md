# Tasks: Tickets Jira servis aux agents sans import

**Input**: Design documents from `specs/034-tickets-sans-import/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/agent-api.md,
contracts/ui.md, quickstart.md

**Tests**: TDD obligatoire (constitution III) : chaque test est écrit et vu en échec avant le code
qu'il couvre.

Chemins Java relatifs à `backend/src/main/java/fr/kawamind/` (code) et
`backend/src/test/java/fr/kawamind/` (tests).

Commande des tests ciblés : `env -u JAVA_TOOL_OPTIONS ./mvnw -B -q -pl backend test
-DskipDependencyCheck -Dskip.npm -Djacoco.skip=true -Dtest='…' -Dsurefire.failIfNoSpecifiedTests=false`.
Front : `cd frontend && npx ng test --watch=false --include=…`.

## Phase 1: Setup

- [X] T001 Migration `backend/src/main/resources/db/migration/V44__agent_import_ticket.sql` :
  reconstruction de `agent_access_log` (comme V26 : `_new`, copie de toutes les colonnes dont
  `task_key`, `DROP`, `RENAME`, index `agent_access_log_at`) avec `IMPORT_TICKET` ajouté à
  `CHECK (operation IN (...))` ; valeur `IMPORT_TICKET` dans `domain/agent/AgentOperation.java`

## Phase 2: Foundational (bloquant)

- [X] T002 [P] Test `application/jira/ImportJiraIssueAsIsTest.java` : `asIs(issueKey, projectId)`
  crée la story dans le projet donné, pas dans le projet courant ; ticket déjà lié → story existante
  rendue, rien de créé
- [X] T003 `application/jira/ImportJiraIssue.java` : surcharge `asIs(String issueKey, UUID projectId)`
  (projet donné, `PROJECT_NOT_FOUND` sinon) ; `asIs(key)` délègue avec le projet courant
- [X] T004 [P] Test `application/agent/AgentFeaturesTest.java` (résolution, R3, data-model « Référence
  d'une feature ») : UUID → `Story` ; clé d'un ticket lié → `Story` ; clé d'un ticket servi non lié
  (premier niveau, label, non terminé, statut traduit READY ou IN_PROGRESS) → `Ticket` avec le projet
  dont la clé Jira effective est le préfixe ; ticket terminé, sous-tâche ou inconnu → `NOT_FOUND` ;
  ticket de l'index hors label → `NOT_IN_JIRA_SCOPE` ; chaîne ni UUID ni clé → `NOT_FOUND`
- [X] T005 `application/agent/AgentFeatures.java` : `Ref resolve(String featureId)` (sealed `Story`,
  `Ticket(UUID projectId, ListedIssue issue)`) ; `List<ListedIssue> served(UUID projectId, boolean
  sprintOnly)` par `ListedIssues.page(projectId, IssueSort.DEFAULT, new IssueFilters(label, false,
  true, sprintOnly), 0, 500)` filtré sur le statut traduit (`ReconcileStoryStatuses.mapping`) ;
  câblage `infrastructure/config/UseCaseProducer.java`

## Phase 3: User Story 1 - Un agent voit et lit un ticket non importé (P1) 🎯 MVP

**Goal** : `list_features` et `get_feature` servent les tickets non importés.

**Independent Test** : quickstart 1, 2, 5, 6.

- [X] T006 [P] [US1] Test `application/agent/ListFeaturesTest.java` : un ticket servi figure avec
  `id` = clé, `source` TICKET, `key`, `status` traduit, `trackerStatus`, `latestVersion` 0, `written`
  faux ; une story liée porte `source` STORY et `key` ; un ticket lié n'apparaît qu'une fois (la
  story) ; sous-tâche, hors label, terminé, projet sans Jira → absents
- [X] T007 [US1] `application/agent/ListFeatures.java` : record `Feature(String id, String source,
  String key, String title, ImplementationStatus status, String trackerStatus, int latestVersion,
  boolean written, String sprint, Instant updatedAt)` ; union stories et `AgentFeatures.served`
- [X] T008 [P] [US1] Test `application/agent/GetFeatureTicketTest.java` (R4) : ticket non importé →
  `id` clé, `source` TICKET, titre puis texte relu dans Jira (au-delà de 8000 caractères), type,
  parent, statut traduit et Jira, `written` faux, aucune tâche, rien d'écrit ; Jira injoignable →
  texte de l'index, `readProblem` JIRA_UNREACHABLE ; story liée lue par sa clé = lue par son UUID
- [X] T009 [US1] `application/agent/GetFeature.java` : `run(agent, connection, String featureId)`
  par `AgentFeatures.resolve` ; `FeatureContent.id` chaîne et champ `source` ; branche ticket
- [X] T010 [US1] `infrastructure/web/AgentResource.java` : `featureId` passé en chaîne au résolveur
  pour toutes les routes `/features/{id}…` ; `mcp/Tools.java` : `id()` accepte UUID ou
  `[A-Z][A-Z0-9_]+-\d+`, descriptions de `featureId`, `list_features` et `get_feature`
  (contracts/agent-api.md)
- [X] T011 [US1] IT `infrastructure/web/AgentTicketResourceIT.java` (WireMock, sous Maven) : liste
  avec un ticket non importé, lecture par clé, aucune story créée

## Phase 4: User Story 2 - Le sprint en cours d'abord (P1)

**Goal** : sprint sur chaque feature, ordre, filtre.

**Independent Test** : quickstart 3.

- [X] T012 [P] [US2] Test `ListFeaturesTest` : `sprint` par `SprintSnapshot.sprintOf(key)` ; features
  du sprint d'abord, par `SprintRank` puis clé (`CurrentSprint.ORDER`), les autres par `updatedAt`
  décroissant ; `sprintOnly` ne garde que celles du sprint ; sprints non lus → `sprint` nul partout
- [X] T013 [US2] `ListFeatures.java` : `run(agent, projectId, boolean sprintOnly)`, sprint et ordre ;
  `AgentResource` : `@QueryParam("sprint")` ; `Tools` : paramètre `sprint`, consigne « traitez d'abord
  les features du sprint en cours », liste vide avec `sprint=true` : raison lue par
  `GET /api/projects/{id}/sprint` ajoutée au texte

## Phase 5: User Story 3 - Un agent travaille sur un ticket non importé (P2)

**Goal** : écriture sur un ticket = import tel quel journalisé, puis l'opération.

**Independent Test** : quickstart 4.

- [X] T014 [P] [US3] Test `AgentFeaturesTest` : `story(agent, featureId)` sur un ticket → `asIs(key,
  projectId)` une seule fois, journal `IMPORT_TICKET` (agent, projet, session, `task_key` = clé) ;
  sur une story → UUID sans import ; deux appels simultanés (deux fils) → une seule story ; import en
  échec → erreur rendue, rien au journal
- [X] T015 [US3] `AgentFeatures.story` avec verrou par clé ; `application/agent/AgentJournal.java` :
  `recordImport(agent, projectId, sessionId, key)`
- [X] T016 [US3] `AgentChangeStatus.java`, `application/task/AgentTasks.java` (`next`, `start`,
  `complete`) et `AgentResource` : le `featureId` chaîne passe par `AgentFeatures.story` avant
  l'opération ; tests existants adaptés (`AgentFeaturesTest`, `AgentTasksTest`) ; IT
  `AgentTicketResourceIT` : `PUT /features/{clé}/status` importe et fait la transition, second appel
  sans nouvelle story

## Phase 6: User Story 4 - Dans l'outil, « Traiter » (P3)

**Goal** : onglet Tickets, action principale « Traiter ».

**Independent Test** : quickstart 7.

- [X] T017 [P] [US4] Test `frontend/src/app/features/jira-issues/jira-issues.page.spec.ts` : ticket non
  repris → bouton « Traiter » (`aria-label` « Traiter KEY ») qui appelle `importIssue` puis navigue
  vers `/sessions/{id}`, lien secondaire « Voir le ticket » ; ticket repris → « Ouvrir la story » ;
  échec → `role="alert"` avec le message ; bouton désactivé pendant l'import (contracts/ui.md)
- [X] T018 [US4] `frontend/src/app/features/jira-issues/jira-issues.page.ts` : colonne d'actions

## Phase 7: Polish

- [X] T019 E2E `e2e/tests/us34-tickets-sans-import.spec.ts` : quickstart 1 à 7 (WireMock : tickets,
  statuts, transitions, sprint) ; axe sans violation
- [X] T020 Adapter les tests existants que la spec contredit (forme de `list_features` et
  `get_feature` : `id` chaîne, champs ajoutés ; « Voir et importer » de l'onglet Tickets) et noter
  chaque écart ci-dessous
- [X] T021 [P] Documentation : `README.md` (« Agents de code (MCP) »), `docs/jira-et-mcp.md`
  (conditions de publication d'un ticket, clé Jira, import implicite, sprint), `CLAUDE.md` (feature
  en cours 034)
- [X] T022 Gates : `rm backend/target/jacoco.exec`, `./mvnw -B verify -DskipDependencyCheck`, puis
  `npm --prefix e2e test` sur le jar construit

## Dependencies & Execution Order

- T001 avant T014 à T016 (journal) ; T002–T005 avant toutes les stories.
- US1 (T006–T011) avant US2 (même `ListFeatures`) et US3 (même `AgentResource`).
- US4 (T017–T018) ne dépend que de l'import existant : parallélisable avec US2 et US3.
- Polish en dernier.

## Parallel Example

```text
T002 (ImportJiraIssueAsIsTest) ∥ T004 (AgentFeaturesTest)
T006 (ListFeaturesTest) ∥ T008 (GetFeatureTicketTest) ∥ T017 (jira-issues spec)
```

## Implementation Strategy

MVP = Phases 1 à 3 (US1) : un agent voit et lit un ticket non importé. Puis US2 (sprint), US3
(écriture), US4 (interface), et les gates avant chaque commit.

## Écarts

- **T004, T014** : les tests de résolution et d'import implicite sont dans
  `application/agent/AgentFeatureRefTest.java` ; `AgentFeaturesTest` existait déjà (tests de
  `ListFeatures`/`GetFeature` sur les stories) et n'a reçu que l'adaptation de l'`id` en chaîne.
- **T005** : `Ticket` porte aussi le statut traduit (`ImplementationStatus`) pour éviter une seconde
  traduction dans `ListFeatures` et `GetFeature` ; `served` rend des `Ticket`, pas des `ListedIssue`.
- **T007** : `source` est une énumération `ListFeatures.Source` (STORY, TICKET), pas une chaîne.
- **T012** : rang d'une story dans le sprint simplifié : rédigée → `FOLLOW`, sinon `TO_WRITE`, sans
  passer par `StoryProgress` ; un ticket non repris est `TO_IMPORT`. Ordre de la clé par
  `ListedIssue.KEY_ORDER`.
- **T013** : pas de texte de raison ajouté par la passerelle quand `sprint=true` rend une liste vide ;
  la description de `list_features` dit qu'une liste vide signifie un sprint vide ou des sprints non
  lus. Ajouter un appel HTTP à la passerelle pour un cas rare n'a pas paru utile.
- **T015** : pas de `AgentJournal.recordImport` ; `recordTask(agent, IMPORT_TICKET, projet, session,
  clé)` existant suffit (clé dans `task_key`).
- **T016** : le résolveur est appelé dans `AgentResource` avant `AgentChangeStatus` et `AgentTasks`,
  qui gardent leur signature UUID (aucun changement dans ces cas d'usage). Un statut invalide est
  refusé avant tout import.
- **T019** : le cas « ticket hors label » du quickstart 6 n'est pas rejoué en E2E (couvert par
  `AgentFeatureRefTest`) ; l'E2E couvre terminé et sous-tâche.
- **Limite connue** : l'import implicite reprend la règle de l'import tel quel (026) : un ticket dont
  titre et description sont trop courts pour un besoin est refusé (`IMPORT_UNSTRUCTURABLE`), l'agent
  reçoit l'erreur et rien n'est créé. Documenté dans `docs/jira-et-mcp.md` (§ 6.4, § 7).
- **T020** : tests adaptés : `AgentFeaturesTest` (`id` chaîne), `jira-issues.page.spec.ts` (« Traiter »
  et « Voir le ticket » au lieu de « Voir et importer » pour un ticket du premier niveau ; les
  sous-tâches gardent « Voir et importer ») ; `McpBridgeTest` étendu (clé Jira, `sprint=true`).
