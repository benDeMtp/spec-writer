---
description: "Tâches de la feature 031 : stories du sprint en cours"
---

# Tasks: Stories du sprint en cours

**Input**: les documents de `specs/031-sprint-en-cours/` :
- plan.md et spec.md ;
- research.md et data-model.md ;
- contracts/rest-api.md et contracts/ui.md ;
- quickstart.md.

**Tests** : obligatoires (constitution III, TDD). Chaque test est écrit et vu échouer avant le
code. `domain` et `application` sont couverts par des tests unitaires, car JaCoCo ne compte pas
les `@QuarkusTest`. Les IT qui appellent WireMock tournent sous Maven, pas en dev mode
(CLAUDE.md).

**Évaluation LLM** : elle n'est pas à relancer. Aucune consigne et aucun code de
`infrastructure/llm` ne change (plan, principe IV).

**Abréviations** :

| Abréviation | Chemin |
|---|---|
| `BM` | `backend/src/main/java/fr/kawamind` |
| `BT` | `backend/src/test/java/fr/kawamind` |
| `BR` | `backend/src/main/resources` |
| `F` | `frontend/src/app` |
| `E` | `e2e/tests` |

## Format: `[ID] [P?] [Story] Description`

- **[P]** : parallélisable (fichiers différents, aucune dépendance sur une tâche non finie).
- **[USn]** : user story de spec.md.

## Phase 1: Setup

- [X] T001 Ajouter la migration `BR/db/migration/V42__sprints.sql` avec trois tables
  (data-model.md) :

  | Table | Colonnes |
  |---|---|
  | `project_sprint` | `project_id TEXT`, `sprint_id INTEGER`, `board_id INTEGER`, `name TEXT NOT NULL`, `start_at TEXT`, `end_at TEXT`, `PRIMARY KEY(project_id, sprint_id)` |
  | `ticket_sprint` | `project_id TEXT`, `ticket_key TEXT`, `sprint_id INTEGER`, `PRIMARY KEY(project_id, ticket_key, sprint_id)` |
  | `project_sprint_read` | `project_id TEXT PRIMARY KEY`, `outcome TEXT NOT NULL`, `read_at TEXT NOT NULL` |

  Ajouter un index sur `ticket_sprint(project_id, sprint_id)`. Ne jamais modifier V41.
- [X] T002 [P] Ajouter la suppression des trois tables à la suppression d'un projet, au même
  endroit que les autres tables par projet (`ticket_label` sert de modèle). Écrire d'abord le test
  dans l'IT existant de suppression de projet.

## Phase 2: Foundational (lecture et stockage des sprints, FR-001, FR-002)

**⚠️ Prérequis des deux user stories.**

### Tests d'abord

- [X] T003 [P] Écrire `BT/domain/sprint/SprintSnapshotTest`.
  - `Sprint` exige un `name` non vide ; `startAt` et `endAt` peuvent être nuls.
  - `SprintSnapshot` vide `sprints` si `outcome ≠ AVAILABLE`, et `members` est une copie
    immuable.
  - `sprintOf(key)` renvoie le sprint qui finit le plus tôt parmi ceux qui contiennent la clé (un
    `endAt` nul passe en dernier), et `Optional.empty()` si la clé n'est dans aucun sprint.
- [X] T004 [P] Écrire `BT/infrastructure/jira/JiraAgileReaderIT`, avec WireMock sur le modèle des
  `Jira*IT` existants.
  - **Cas nominal** :
    - `GET /rest/agile/1.0/board?projectKeyOrId=SPR&type=scrum` renvoie deux pages de tableaux ;
    - `GET /board/{id}/sprint?state=active` est appelé pour chaque tableau ;
    - `GET /board/{id}/sprint/{sid}/issue?jql=project=SPR&fields=key&maxResults=100` renvoie deux
      pages ;
    - le résultat est `AVAILABLE`, avec les noms, les dates converties en `Instant` et les clés.
  - **Résultats sans sprint** :
    - un 404 sur `/board` donne `NO_AGILE` ;
    - une liste de tableaux vide donne `NO_BOARD` ;
    - un 403 sur `/board` donne `NO_BOARD`.
  - **Erreur** : un 500 lève `IssueTrackerException`.
  - **Clients** : les appels passent par `JiraThrottle` et `RateLimitHandler` (un 429 est rejoué).
- [X] T005 [P] Écrire `BT/infrastructure/persistence/sprint/SqliteProjectSprintsIT`.
  - `replace` remplace en entier l'état du projet : sprints, appartenances et lecture.
  - Un autre projet n'est pas touché.
  - `current` est vide si les sprints n'ont jamais été lus.
  - Un `endAt` nul se relit nul.
- [X] T006 Écrire les nouveaux cas de `BT/application/knowledge/SynchronizeKnowledgeTest`.
  - **Moment de la lecture** : `SprintReader.read` est appelé après `listKeys`, en mode complet et
    en mode incrémental, et le résultat va dans `ProjectSprints.replace`.
  - **Clés hors projet** : les clés absentes de `listKeys` sont retirées des appartenances.
  - **Erreur de lecture** : si `read` lève `IssueTrackerException`, `replace` n'est pas appelé.
    Une `IndexationError(JIRA, …, "SPRINTS_UNREADABLE", …)` est produite avec le message
    utilisateur de contracts/rest-api.md, et la synchronisation des tickets se termine
    normalement.
  - **Annulation** : une synchronisation annulée ne lit pas les sprints.
  - **Garde-fou `EMPTY_KEYS`** : quand il se déclenche, les sprints ne sont pas lus.

### Implémentation

- [X] T007 [P] Créer le domaine `BM/domain/sprint/` :
  - `Sprint` : `long id`, `long boardId`, `String name`, `Instant startAt`, `Instant endAt` ;
  - `SprintOutcome` : `AVAILABLE`, `NO_AGILE`, `NO_BOARD` ;
  - `SprintSnapshot` : `outcome`, `sprints`, `Map<Long, Set<String>> members`, `readAt`, avec
    `sprintOf(key)`.

  Faire passer T003.
- [X] T008 [P] Créer les ports :
  - `BM/domain/port/SprintReader` : `SprintSnapshot read(JiraEndpoint endpoint, String projectKey)` ;
  - `BM/domain/port/ProjectSprints` : `void replace(UUID projectId, SprintSnapshot snapshot)` et
    `Optional<SprintSnapshot> current(UUID projectId)`.
- [X] T009 Lire l'API Agile.
  - Créer `BM/infrastructure/jira/JiraAgileApi`, REST Client sur `/rest/agile/1.0` avec les
    méthodes `boards`, `activeSprints` et `sprintIssues` (paginées, `startAt` et `maxResults`).
  - L'enregistrer comme `JiraApi`, avec les mêmes TLS, proxy et en-têtes d'authentification.
  - Implémenter `SprintReader` dans `BM/infrastructure/jira/JiraRestClient` (ou un adaptateur
    `JiraSprintReader` voisin qui réutilise `call(...)`).
  - Construire la JQL `project = KEY` par `JqlBuilder`, sur la clé déjà validée.
  - Faire passer T004.
- [X] T010 Implémenter le stockage `BM/infrastructure/persistence/sprint/SqliteProjectSprints`.
  - `replace` s'exécute en une transaction : DELETE des trois tables pour le projet, puis INSERT.
  - Câbler la classe comme les autres adaptateurs SQLite.
  - Faire passer T005.
- [X] T011 Ajouter l'étape « sprints » à `BM/application/knowledge/SynchronizeKnowledge`.
  - Elle s'exécute dans l'étape Jira, après la liste des clés et la purge 024, sauf si le
    garde-fou `EMPTY_KEYS` s'est déclenché.
  - Ajouter le constructeur avec `SprintReader` et `ProjectSprints`. Les dépendances nulles sont
    tolérées, comme `labels`.
  - Câbler dans `BM/infrastructure/config/UseCaseProducer`.
  - Journaliser « Connaissance : %d sprint(s) actif(s), %d ticket(s) » en INFO, et l'erreur en
    WARN sans détail de la réponse.
  - Faire passer T006.

**Checkpoint** : après une synchronisation, l'état des sprints est en base.

## Phase 3: User Story 1 - Le sprint en cours sur l'accueil (Priority: P1) 🎯 MVP

**Goal** : une rubrique « Sprint en cours » en tête de l'accueil. Pour chaque ticket du sprint,
elle donne son étape, son action suivante et un ordre de priorité.

**Independent Test** : un sprint actif avec trois tickets (sans story, importé non rédigé,
rédigé) s'affiche dans l'ordre attendu, avec l'action de chacun (quickstart 1).

### Tests d'abord

- [X] T012 [P] [US1] Écrire `BT/domain/sprint/SprintRankTest` : le calcul du rang à partir du
  ticket (catégorie de statut, story liée ou non) et de `StoryProgress`.
  - `TO_IMPORT` : aucune story.
  - `TO_WRITE` : story non rédigée (`written == false`).
  - `ACTION` : action suivante qui attend l'utilisateur.
  - `FOLLOW` : les autres cas.
  - `DONE` : `statusCategory = done`. Ce rang l'emporte sur tous les autres.
- [X] T013 [P] [US1] Écrire `BT/application/sprint/CurrentSprintTest`, avec des doublures en
  mémoire des ports.
  - **Sans configuration ou sans lecture** :
    - projet sans Jira → `NO_JIRA` ;
    - sprints jamais lus → `NOT_READ` ;
    - `NO_AGILE` et `NO_BOARD` sont transmis tels quels.
  - **Sprints** :
    - `AVAILABLE` sans sprint → liste vide ;
    - deux sprints → deux groupes, triés par date de fin.
  - **Tickets retenus** : seulement ceux du premier niveau, indexés et dans le périmètre du label
    (024). Les sous-tâches sont exclues.
  - **Tri** : par rang, puis par clé numérique.
  - **Story liée** : `step` et `nextAction` viennent de `StoryProgress`. Sans story, ils valent
    `null` et `IMPORT`.
- [X] T014 [P] [US1] Écrire `BT/infrastructure/web/SprintResourceIT` : `GET
  /api/projects/{id}/sprint`.
  - La forme de la réponse suit contracts/rest-api.md.
  - Les dates sont en ISO-8601.
  - Projet inconnu → 404 `NOT_FOUND`.
  - La ressource n'appelle jamais Jira : WireMock ne voit aucune requête pendant l'appel.
- [X] T015 [P] [US1] Écrire `F/features/home/home.page.spec.ts`, cas de la rubrique « Sprint en
  cours ».
  - **Contenu** : `h2` et `section` avec `aria-labelledby` ; nom et date de fin du sprint ; ordre
    des lignes ; boutons d'action, dont « Importer » qui mène à l'import du ticket.
  - **Plusieurs sprints** : un `h3` par sprint.
  - **Absences** : le message de chaque `outcome` (contracts/ui.md), et aucune rubrique pour
    `NO_JIRA`.
  - **Pied** : « Lu le … ».

### Implémentation

- [X] T016 [US1] Créer `BM/domain/sprint/SprintRank` (enum dans l'ordre `TO_IMPORT`, `TO_WRITE`,
  `ACTION`, `FOLLOW`, `DONE`), avec sa fabrique `of(...)`. Faire passer T012.
- [X] T017 [US1] Créer le cas d'usage `BM/application/sprint/CurrentSprint`.
  - Il lit `ProjectSprints.current`, la vue des tickets du premier niveau (port de
    `SqliteListedIssues`, filtre `sprint` de T025, ou une lecture par clés) et les sessions liées.
  - Il assemble les groupes par sprint.
  - Câbler dans `UseCaseProducer`.
  - Faire passer T013.
- [X] T018 [US1] Créer `BM/infrastructure/web/SprintResource`
  (`@Path("/api/projects/{id}/sprint")`) et ses vues dans le style de `SessionViews`. Faire passer
  T014.
- [X] T019 [US1] Créer le client front :
  - `F/core/sprint/sprint.model.ts` : types `SprintOutcome`, `CurrentSprintView`, `SprintItem` ;
  - `F/core/sprint/sprint.api.ts` : `current(projectId)`.
- [X] T020 [US1] Ajouter la rubrique à `F/features/home/home.page.ts`, avant « Stories en cours ».
  - Réutiliser les libellés d'action de « Stories en cours ».
  - Afficher les dates avec `swDate`.
  - Faire passer T015.

**Checkpoint** : US1 marche seule, l'accueil montre le sprint.

## Phase 4: User Story 2 - Filtrer la page Stories sur le sprint en cours (Priority: P2)

**Goal** : une case « Sprint en cours » dans les deux onglets et un badge de sprint sur les
lignes.

**Independent Test** : avec le filtre, il ne reste que les éléments du sprint dans les deux
onglets. Le filtre est gardé au rechargement (quickstart 2 et 3).

### Tests d'abord

- [X] T021 [P] [US2] Écrire les nouveaux cas de `BT/infrastructure/knowledge/SqliteListedIssuesIT`
  (ou de l'IT existant de la vue Jira).
  - `ListedIssue.sprint` est renseigné pour un ticket d'un sprint actif, et nul sinon.
  - `IssueFilters.sprint` ne garde que les tickets du sprint, et se combine avec `label`, `done`
    et `unlinked`.
  - Sans sprint lu, le filtre donne une liste vide.
- [X] T022 [P] [US2] Écrire les nouveaux cas de `BT/infrastructure/web/ProjectIssuesResourceIT` et
  de `BT/infrastructure/web/SessionResourceIT`.
  - `jira-issues?sprint=true` filtre, et chaque ligne a `sprint: {id, name} | null`.
  - `GET /api/sessions` renvoie `sprint` pour une story liée à un ticket du sprint, et `null`
    sinon.
- [X] T023 [P] [US2] Écrire `F/shared/ui/sprint-badge.component.spec.ts` : le texte est le nom du
  sprint, et rien n'est rendu sans sprint.
- [X] T024 [P] [US2] Écrire les nouveaux cas de `F/features/stories/stories-list.page.spec.ts` et
  de `F/features/jira-issues/jira-issues.page.spec.ts`.
  - La case filtre la liste. Elle est désactivée sans sprint actif, avec son `aria-describedby`.
  - L'état est gardé dans `sessionStorage`, sous `stories.sprint` et `tickets.sprint`.
  - La vue des tickets envoie `sprint: true` à l'API.
  - Le badge s'affiche sur les lignes du sprint.

### Implémentation

- [X] T025 [US2] Ajouter le sprint à la vue des tickets.
  - `BM/domain/jira/ListedIssue` gagne `Sprint sprint`, nul hors sprint. Garder les constructeurs
    existants.
  - `BM/domain/jira/IssueFilters` gagne `boolean sprint`. Garder les constructeurs existants.
  - `BM/infrastructure/knowledge/SqliteListedIssues` joint `ticket_sprint` et `project_sprint`.
  - Faire passer T021.
- [X] T026 [US2] Exposer le sprint dans l'API.
  - `BM/infrastructure/web/ProjectIssuesResource` : paramètre `@QueryParam("sprint") boolean` et
    champ `sprint` des lignes.
  - `BM/infrastructure/web/SessionViews` et la liste des sessions : champ `sprint`, lu par
    `ProjectSprints` et la clé du ticket lié, sans requête par story (une lecture par projet).
  - Faire passer T022.
- [X] T027 [P] [US2] Créer `F/shared/ui/sprint-badge.component.ts` (`sw-sprint-badge`), au style
  du badge de nature (030). Faire passer T023.
- [X] T028 [US2] Ajouter le filtre au front.
  - `F/core/jira/jira.api.ts` : filtre `sprint`.
  - `F/core/sessions/sessions.model.ts` : champ `sprint`.
  - La case et le badge vont dans `F/features/stories/stories-list.page.ts` et
    `F/features/jira-issues/jira-issues.page.ts`. La disponibilité vient de `sprint.api.ts`.
  - Faire passer T024.

**Checkpoint** : les deux onglets se filtrent sur le sprint.

## Phase 5: Polish & Cross-Cutting

- [X] T029 [P] Donner le sprint à l'agent (FR-008).
  - `BM/application/agent/GetFeature` : `FeatureContent` gagne `sprint`, le nom du sprint ou
    `null`.
  - `BM/infrastructure/mcp/Tools` : la description de `get_feature` mentionne le sprint.
  - `BM/application/conversation/ResolveScreenContext` : le libellé de la story ajoute « (sprint
    en cours : nom) ».
  - Tests d'abord : `AgentFeaturesTest` et `ResolveScreenContextTest`.
- [X] T030 [P] Ajouter `HexagonalArchitectureTest` : `domain.sprint` ne dépend d'aucune classe
  d'infrastructure. Lancer le test sous Maven.
- [X] T031 Écrire l'E2E `E/us31-sprint-en-cours.spec.ts`. WireMock reçoit les mappings Agile du
  quickstart.
  - **Scénarios couverts** : 1 (accueil, axe), 2 (filtre des deux onglets, rechargement, axe),
    3 (aucun sprint) et 4 (404, `NO_AGILE`).
  - **Préparation** : configurer Jira par l'API, comme `us30`, puis synchroniser par l'API.
  - **Nettoyage** : `afterAll` réinitialise les mappings et supprime les stories créées.
- [X] T032 Mettre à jour les E2E existants qui listent les rubriques de l'accueil, ou qui
  vérifient l'absence de rubrique en tête (`us27*` et `us15`).
- [X] T033 [P] Mettre à jour la documentation.
  - `README.md` : nouvelle section « Sprint en cours ».
  - `CLAUDE.md` : la feature en cours devient la 031, avec un résumé.
  - `e2e/fixtures/llm/README.md` : rien à changer, puisqu'aucun appel LLM n'est ajouté.
- [X] T034 Passer les gates.
  1. `rm backend/target/jacoco.exec`.
  2. `./mvnw -B verify -DskipDependencyCheck`.
  3. `npm --prefix e2e test` sur le jar.
  4. Relever les écarts au plan en fin de ce fichier.
- [ ] T035 Dérouler à la main le quickstart 5 (Jira en 500 pendant la lecture des sprints) en dev
  mode, avec le Jira simulé. Ce cas est déjà couvert par T006 en unitaire.

## Phase 6: User Story 3 - Demander à l'agent où en est le sprint (Priority: P3)

**Goal** : l'agent conversationnel lit le sprint en cours à la demande et cite ses tickets (FR-010,
research R10).

**Independent Test** : sur un sprint qui compte un ticket à importer et une story pas encore
rédigée, la question « qu'est-ce qui reste à rédiger dans le sprint ? » obtient une réponse qui
cite ces deux tickets.

- [X] T036 [P] [US3] `BM/application/sprint/SprintDigest` : le texte d'un ticket du sprint pour
  l'agent (sprint et fin, statut Jira, étape et action suivante avec les mots de l'écran, « à
  importer » sans story) et le motif d'une indisponibilité par résultat (`NO_AGILE`, `NO_BOARD`,
  `NOT_READ`, `NO_JIRA`, aucun sprint). Tests d'abord : `SprintDigestTest`.
- [X] T037 [US3] `BM/domain/port/TurnTools` : `SprintRead(List<TurnSource> tickets, String
  unavailable)` et `default SprintRead sprint()`, indisponible par défaut.
- [X] T038 [US3] `BM/application/conversation/Converse` : `withSprint(Function<UUID,
  CurrentSprint.View>)`. `Tools.sprint()` : une lecture par réponse, une étape « Sprint en cours »
  enregistrée et publiée, tickets ajoutés aux sources du tour dans l'ordre des rangs. Tests
  d'abord dans `ConverseToolsTest` (ou le test des outils du tour existant) : sources et étape,
  lecture unique, indisponibilité, plafond des étapes.
- [X] T039 [US3] `BM/infrastructure/llm/ai/AgentTools` : outil `current_sprint` sans paramètre,
  `@ToolInputGuardrails(SearchCap.class)` ; `UserMessages.sprint(SprintRead, stepsLeft)` rend les
  sources ou `<sprint-indisponible>`. Tests d'abord : `AgentToolsTest`, `UserMessagesTest`, et le
  rejeu (`AgentToolsExtensionTest`).
- [X] T040 [US3] `backend/src/main/resources/prompts/converse-agent.txt` : outil dans la liste des
  outils, balise `<sprint-indisponible>` dans la règle de sécurité, consigne d'appel. Vérifier
  `PromptRulesTest` et la liste blanche des outils de la session Copilot.
- [X] T041 [US3] `BM/infrastructure/config/UseCaseProducer` : `Converse.withSprint(projectId ->
  currentSprint.run(projectId, storySummaries.progress()::get))`.
- [X] T042 [US3] Évaluation : `eval/conversation/cases.json` gagne un `sprint` fictif (Aurora) et
  deux cas `CITATION` ; `ConversationRuns` le donne à `Converse`. Test d'abord dans le test du
  chargement des cas (sans Copilot).
- [X] T043 [US3] E2E : fixtures `e2e/fixtures/llm/31a-sprint-plan.json` (appel de `current_sprint`)
  et `31b-sprint-answer.json` (réponse qui cite `SPR-1` et `SPR-2`), question marquée
  `E2E-SPRINT` ; scénario 5 de `E/us31-sprint-en-cours.spec.ts` dans le panneau de l'agent.
  Documenter les fixtures dans `e2e/fixtures/llm/README.md`.
- [X] T044 [US3] Documentation : README (section « Sprint en cours ») et CONTRIBUTING (outils de
  l'agent).
- [X] T045 [US3] Gates : `verify`, E2E sur le jar, puis évaluation LLM réelle
  (`./mvnw -pl backend verify -Peval -DskipDependencyCheck`, accord du mainteneur donné le
  2026-12-15), `ci/check-eval.sh`, et `last-run.json` commité.

## Dependencies & Execution Order

- **Phase 1** puis **Phase 2** : Phase 2 bloque les deux user stories.
- **US1** (Phase 3) et **US2** (Phase 4) sont indépendantes après la Phase 2.
  - T017 peut utiliser le filtre `sprint` de T025. Si US1 est faite d'abord, `CurrentSprint` lit
    les tickets par clés. Dans ce cas, préférer faire T025 avant T017.
- **Polish** : après US1 et US2. T034 vient en dernier.

### Parallel Opportunities

- **Phase 2** : T003, T004 et T005 en parallèle, puis T007 et T008 en parallèle.
- **US1** : T012, T013, T014 et T015 en parallèle.
- **US2** : T021, T022, T023 et T024 en parallèle, puis T027 en parallèle avec T025 et T026.
- **Polish** : T029, T030 et T033 en parallèle.

## Implementation Strategy

1. **MVP** : Phases 1 et 2, puis US1. L'accueil montre le sprint, ce qui répond déjà au besoin
   exprimé.
2. **US2** : le filtre et les badges sur la page Stories.
3. **Polish** : agent, E2E et gates. Commiter par groupe logique : migration et lecture, accueil,
   filtre, agent, E2E, docs.

## Écarts relevés à l'implémentation

- **T002** : la suppression d'un projet efface ses sprints par `on delete cascade` dans V42, sans
  code de suppression explicite.
- **`ListedIssue`** porte un `SprintRef` (identifiant et nom), pas le `Sprint` entier : la vue n'a
  besoin ni du tableau ni des dates.
- **Mémoire du filtre** : une seule clé `sw-sprint-filtre:{projectId}` en `sessionStorage`,
  partagée par les deux onglets (quickstart 2, « déjà coché dans cet onglet aussi »), au lieu de
  `stories.sprint` et `tickets.sprint` de contracts/ui.md.
- **`StorySummaries`** : la construction de la liste des stories est sortie de `SessionResource`
  pour être partagée avec `SprintResource` (étape et action suivante).
- **`JiraAgileReaderIT`** n'a pas de cas 429 : les appels Agile passent par le même `call` que
  les autres appels Jira, dont la reprise est déjà testée.
- **T029** : `Tools` est dans `fr.kawamind.mcp`, pas dans `infrastructure/mcp`. `GetFeature` et
  `ResolveScreenContext` reçoivent les sprints par `withSprints(...)`, comme `withFeatures` (029).
- **T031** : `SPR-3` est un ticket terminé du sprint, et non une story rédigée. L'ordre des rangs
  est ainsi vérifié sans génération par le modèle. `SPR-2` est importé depuis la rubrique.
- **T032** : aucun E2E existant n'avait à changer, car leurs assertions sur l'accueil visent
  chacune sa région.
- **T031** : les scénarios synchronisent par l'API (`POST /api/projects/{id}/indexations`, relancé
  jusqu'à l'état attendu de `/sprint`). Un clic sur « Resynchroniser Jira » partait parfois avant que
  la page connaisse le projet.
- **T034** :
  - SpotBugs refusait `String.formatted` sur un bloc de texte (`VA_FORMAT_STRING_USES_NEWLINE`).
    La sous-requête du sprint de `SqliteListedIssues` est construite par une méthode `sprint(colonne)`.
  - L'E2E a révélé que la vue des tickets ne relisait pas le sprint après « Resynchroniser Jira » :
    la case gardait l'état d'ouverture. La page relit maintenant le sprint après la synchronisation,
    avec un test Vitest.
- **T035** n'a pas été déroulé à la main. Le cas est couvert par `SynchronizeKnowledgeTest` (état
  gardé, `SPRINTS_UNREADABLE`) et par `JiraAgileReaderIT` (erreur 5xx propagée).
- **T036** : `SprintDigestTest` a été écrit en même temps que `SprintDigest`, sans être vu échouer
  avant le code.
- **T044** : CONTRIBUTING est inchangé. CLAUDE.md décrit l'outil `current_sprint` et les quatre
  outils de l'agent.
- **T045** : les deux premières évaluations ont échoué sur `conversationAbstention` (0,8889 pour un
  minimum de 0,90), dans le même cas `abstention-paie`. L'agent s'abstenait, mais citait des sources
  en décrivant ce que couvre le projet ou en suggérant un autre sujet. La règle d'abstention de
  `converse-agent.txt` l'interdit maintenant : la réponse ne contient alors aucun numéro entre
  crochets. La troisième évaluation passe, avec toutes les métriques à leur minimum ou au-dessus
  (`conversationAbstention` = 1,0).
