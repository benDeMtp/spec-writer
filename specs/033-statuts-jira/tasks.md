# Tasks: Statuts reliés à Jira

**Input**: Design documents from `specs/033-statuts-jira/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/api.md, contracts/ui.md,
quickstart.md

**Tests**: TDD obligatoire (constitution III) : chaque test est écrit et vu en échec avant le code
qu'il couvre.

Chemins Java relatifs à `backend/src/main/java/fr/kawamind/` (code) et
`backend/src/test/java/fr/kawamind/` (tests).

Commande des tests ciblés : `env -u JAVA_TOOL_OPTIONS ./mvnw -B -q -pl backend test
-DskipDependencyCheck -Dskip.npm -Djacoco.skip=true -Dtest='…' -Dsurefire.failIfNoSpecifiedTests=false`.
Front : `cd frontend && npx ng test --watch=false --include=…`.

## Phase 1: Setup

- [X] T001 Migration `backend/src/main/resources/db/migration/V43__status_mapping.sql` : tables
  `project_status_mapping(project_id PK → project on delete cascade, ready, in_progress, implemented
  text not null JSON, updated_at)` et `story_tracker_status(session_id PK → session on delete
  cascade, issue_key, status not null, category, read_at not null)` (data-model.md)

## Phase 2: Foundational (bloquant)

- [X] T002 [P] Test `domain/session/StatusMappingTest.java` : `statusOf` par liste puis par catégorie
  (`new`→READY, `indeterminate`→IN_PROGRESS, `done`→IMPLEMENTED, inconnue→READY, jamais DRAFT),
  comparaison par `StatusName.same` ; validation « chacune de 0 à 50 noms, 1 à 100 caractères, sans
  doublon dans l'ensemble » → `VALIDATION_FAILED` qui nomme le statut ; `target()` = premier nom ;
  `NONE`
- [X] T003 Implémenter `domain/session/StatusMapping.java` et `domain/session/TrackerStatus.java`
  `(issueKey, name, category, readAt)` pour faire passer T002
- [X] T004 [P] Test `domain/session/ImplementationStatusTest.java` (ou test existant) : acteur
  `TRACKER` permet toute transition sauf vers DRAFT ; `Implementation.change(…, TRACKER, false, now)`
  quitte IMPLEMENTED sans confirmation et pose/efface `implementedAt`
- [X] T005 Ajouter `TRACKER` à `domain/session/ImplementationStatus.java` et l'exempter de
  confirmation dans `domain/session/Implementation.java`
- [X] T006 [P] Ports `domain/port/StatusMappingRepository.java` (`find`, `save(projectId, mapping,
  now)`, `delete`), `domain/port/TrackerStatusRepository.java` (`find`, `save`, `delete`),
  `domain/port/StoryTracker.java` (`read(projectId, key)`, `move(projectId, key, target, mapping)`)
  ; code `TICKET_REQUIRED` (409) dans `domain/error/ErrorCode.java` ; message de `NO_TRANSITION`
  élargi aux stories
- [X] T007 [P] IT `infrastructure/persistence/session/SqliteStatusMappingRepositoryIT.java` et
  `SqliteTrackerStatusRepositoryIT.java` (aller-retour, suppression, cascade)
- [X] T008 Implémenter `infrastructure/persistence/session/SqliteStatusMappingRepository.java` et
  `SqliteTrackerStatusRepository.java` (modèle : `SqliteTaskWorkflowRepository`), câblés dans
  `infrastructure/config/UseCaseProducer.java` ou en beans CDI comme leurs voisins

**Checkpoint** : domaine et persistance prêts.

## Phase 3: User Story 1 — Le statut d'une story liée est celui de son ticket (P1) 🎯 MVP

**Goal** : la story liée affiche le statut traduit de son ticket et le nom du statut Jira ; relu à
la synchro, à l'ouverture, dans `get_feature`, à la création et à l'import.

**Independent Test** : passer le ticket à « Terminé » dans WireMock, rouvrir la story : Implémentée,
« Jira : Terminé », rédaction verrouillée.

- [X] T009 [P] [US1] Test `application/jira/JiraStoryTrackerTest.java` (partie lecture) : `read`
  renvoie nom, catégorie, date ; Jira injoignable → `JIRA_UNREACHABLE`
- [X] T010 [P] [US1] Test `application/session/ReconcileStoryStatusesTest.java` :
  `fromIndex(projectId)` traduit le statut de l'item TICKET de chaque story liée et l'enregistre
  (acteur TRACKER, `story_tracker_status` écrit) ; story liée en DRAFT → statut du ticket ; story
  sans item d'index inchangée ; `refresh(sessionId)` relit par `StoryTracker.read`, et en cas
  d'échec garde le statut et rend `stale=true`
- [X] T011 [US1] Implémenter la lecture de `application/jira/JiraStoryTracker.java` (sur
  `IssueTracker.issueStatus`, point d'accès par `JiraAccess`)
- [X] T012 [US1] Implémenter `application/session/ReconcileStoryStatuses.java` (`fromIndex`,
  `refresh`, `apply(sessionId, TrackerStatus)`) et le câbler dans `UseCaseProducer`
- [X] T013 [US1] Crochet de synchronisation : test puis code dans
  `application/knowledge/SynchronizeKnowledgeTest.java` / `SynchronizeKnowledge.java` (consommateur
  `statuses` appelé après la mise à jour de l'index Jira d'un projet, comme `deleted`), câblé sur
  `ReconcileStoryStatuses::fromIndex`
- [X] T014 [US1] Création et import : tests puis code dans `application/jira/CreateJiraTicketTest`,
  `ImportJiraIssueTest` / `CreateJiraTicket.java`, `ImportJiraIssue.java` : la story prend le statut
  traduit du ticket (FR-012)
- [X] T015 [US1] `get_feature` : test puis code dans `application/agent/GetFeatureTest` /
  `GetFeature.java` : statut relu par `refresh` avant le contrôle READY/IN_PROGRESS ; champ
  `trackerStatus` (nom du statut Jira, nul si non liée)
- [X] T016 [US1] API : test `infrastructure/web/SessionStatusResourceIT.java` puis code dans
  `infrastructure/web/SessionResource.java` et `SessionViews.java` : vue `implementation.tracker
  {issueKey, status, category, readAt, stale}` et `trackerLinked` ; `POST
  /api/sessions/{id}/status/refresh` (contracts/api.md)
- [X] T017 [P] [US1] Front : modèle et API (`frontend/src/app/core/sessions/sessions.model.ts`,
  `sessions.api.ts` : `tracker`, `trackerLinked`, `refreshStatus(id)`)
- [X] T018 [US1] Front : test puis code de `frontend/src/app/shared/ui/implementation-status.component.ts`
  (+ `.spec.ts`) : « Jira : <statut> » sous le sélecteur, mention `stale` lisible en texte
- [X] T019 [US1] Front : `features/specification/specification.page.ts` et
  `features/questionnaire/questionnaire.page.ts` passent `tracker`/`trackerLinked` et appellent
  `refreshStatus` après le chargement sans bloquer l'affichage (tests dans leurs `.spec.ts`)

**Checkpoint** : US1 démontrable seule.

## Phase 4: User Story 2 — Changer le statut fait avancer le ticket (P1)

**Goal** : utilisateur, agent et tâches font la transition Jira ; un refus ne change rien.

**Independent Test** : « En cours » sur une story liée → transition reçue par WireMock ; aucune
transition offerte → `NO_TRANSITION`, statut inchangé.

- [X] T020 [P] [US2] Test `application/jira/JiraStoryTrackerTest.java` (partie transition) : cible =
  premier statut de la liste, sinon pour IMPLEMENTED statut d'arrivée 023, sinon catégorie
  (`TaskJira.choose`) ; déjà au statut traduit → rien d'envoyé ; jamais d'annulation ; un seul détour
  par « en cours » depuis « à faire » ; aucune → `NO_TRANSITION` (statut de départ et cible) ; refus →
  `JIRA_REFUSED` ; injoignable → `JIRA_UNREACHABLE` ; affectation au propriétaire du jeton avant « en
  cours » et « implémentée », non bloquante ; statut relu après la transition
- [X] T021 [US2] Implémenter `move` dans `application/jira/JiraStoryTracker.java`, en réutilisant
  `TaskJira` (`choose`, affectation) plutôt qu'en dupliquant
- [X] T022 [P] [US2] Test `application/session/StoryStatusesTest.java` : `change(sessionId, target,
  actor, confirmUnlock)` d'une story liée : règles `Implementation.change` vérifiées avant Jira ;
  DRAFT refusé (`TRANSITION_NOT_ALLOWED`) ; transition puis statut relu enregistré (TRACKER) ;
  échec → rien d'enregistré ; journalisation (acteur, statut Jira de départ et d'arrivée)
- [X] T023 [US2] Implémenter `application/session/StoryStatuses.java`, câblé dans `UseCaseProducer`
- [X] T024 [US2] `ChangeStatus` : test puis code (`application/session/ChangeStatusTest` /
  `ChangeStatus.java`) : story liée → `StoryStatuses` ; `STATUS_FOLLOWS_TASKS` et suspension du suivi
  inchangés ; projet non relié : comportement actuel (tests existants inchangés)
- [X] T025 [US2] `AgentChangeStatus` : test puis code : feature liée sans tâches → `StoryStatuses`
  (acteur AGENT), refus rendu à l'agent, `story` nul ; non liée : inchangé
- [X] T026 [US2] Tâches : test puis code (`application/task/TaskSyncTest` / `TaskSync.java`) :
  story liée → mouvement vers l'avant seulement par `StoryFollow` (démarrage, arrivée), puis statut
  relu et réconcilié au lieu d'être calculé ; story non liée : comportement actuel
- [X] T027 [US2] Erreurs dans l'API : `SessionStatusResourceIT` couvre `NO_TRANSITION`,
  `JIRA_REFUSED` (409) et `JIRA_UNREACHABLE` (503) ; `mcp/Tools.java` : description de
  `set_feature_status` (refus de Jira possible)
- [X] T028 [US2] Front : test puis code du sélecteur : story liée sans Brouillon, sélecteur désactivé
  pendant l'appel, annonce « Mise à jour dans Jira… », retour à la valeur enregistrée sur erreur

**Checkpoint** : US1 et US2 complètes.

## Phase 5: User Story 3 — Régler la correspondance des statuts (P2)

**Goal** : rubrique « Statuts de la story dans Jira » des réglages du projet.

**Independent Test** : associer « En recette » à « Implémentée », ticket en « En recette » → story
Implémentée.

- [X] T029 [P] [US3] Test `application/session/ManageStatusMappingTest.java` : vue (réglage, statuts
  connus de `TaskWorkflowRepository.knownStatuses`, statuts réglés absents ajoutés), enregistrement
  validé, suppression ; enregistrer ou supprimer réconcilie les stories liées (`fromIndex`)
- [X] T030 [US3] Implémenter `application/session/ManageStatusMapping.java` (modèle :
  `ManageTaskWorkflow`), câblé dans `UseCaseProducer`
- [X] T031 [US3] Test `infrastructure/web/StatusMappingResourceIT.java` puis
  `infrastructure/web/StatusMappingResource.java` (`GET/PUT/DELETE
  /api/projects/{id}/status-mapping`, contracts/api.md)
- [X] T032 [P] [US3] Front : `frontend/src/app/core/projects/status-mapping.api.ts`
- [X] T033 [US3] Front : test puis code de
  `frontend/src/app/features/project-settings/status-mapping.component.ts` (+ `.spec.ts`), ajouté à
  `project-settings.page.ts` à côté de `task-workflow` (modèle : `task-workflow.component.ts`)

## Phase 6: User Story 4 — Brouillon, statut d'une story pas encore dans Jira (P2)

**Goal** : story non liée d'un projet relié = Brouillon, avec « créer le ticket » ; lien perdu →
Brouillon ; projet sans Jira inchangé.

**Independent Test** : story locale d'un projet relié : seuls Brouillon et « créer le ticket Jira »
sont proposés.

- [X] T034 [US4] `ChangeStatus` : test puis code : story non liée d'un projet relié (`JiraAccess`
  configuré et clé effective) → tout sauf DRAFT refusé par `TICKET_REQUIRED` ; projet non relié :
  inchangé
- [X] T035 [US4] `ForgetDeletedTickets` : test puis code : lien perdu → DRAFT (acteur USER sans
  contrôle de verrou) et `story_tracker_status` supprimé
- [X] T036 [US4] Front : test puis code du sélecteur : non liée et `trackerLinked` → Brouillon et
  « Prête à implémenter : créer le ticket Jira » (sortie `createTicket`), désactivée sans version avec
  `aria-describedby` ; `specification.page.ts` ouvre la boîte de création existante sur
  `createTicket`

## Phase 7: Polish

- [X] T037 E2E `e2e/tests/us33-statuts-jira.spec.ts` : scénarios 1 à 7 de quickstart.md (WireMock :
  statut et transitions du ticket), axe sans violation
- [X] T038 Adapter les tests existants que la spec contredit (statut local d'une story liée,
  Brouillon d'une story liée : 032 `us32`, `us11`, `us15`, tests Vitest du sélecteur) et noter chaque
  écart ci-dessous
- [X] T039 [P] Documentation : `README.md` (« Statut d'implémentation », « Agents de code (MCP) »),
  `docs/jira-et-mcp.md` (statuts reliés à Jira, diagramme d'états mis à jour, section 8),
  `CLAUDE.md` (feature en cours 033)
- [X] T040 Gates : `rm backend/target/jacoco.exec`, `./mvnw -B verify -DskipDependencyCheck`, puis
  `npm --prefix e2e test` sur le jar construit

## Dependencies & Execution Order

- Setup (T001) → Foundational (T002–T008) → US1 (T009–T019) → US2 (T020–T028, utilise la lecture et
  la réconciliation d'US1) → US3 (T029–T033) et US4 (T034–T036), indépendantes entre elles → Polish.
- Dans chaque story : test avant code ; `UseCaseProducer` et `SessionResource` sont partagés, donc
  les tâches qui les touchent sont séquentielles.

## Parallel Example

```text
Phase 2 : T002, T004, T006, T007 en parallèle (fichiers distincts)
US1     : T009, T010, T017 en parallèle
US2     : T020 et T022 en parallèle
US3     : T029 et T032 en parallèle
```

## Implementation Strategy

1. MVP : Setup, Foundational, US1 (lecture : le statut affiché est celui de Jira).
2. US2 (écriture) : la valeur principale de la demande.
3. US3 et US4, puis Polish (E2E, tests adaptés, docs, gates).
4. Commits par groupe logique, en français (Conventional Commits), fichiers stagés explicitement.

## Écarts

- **TDD (T002, T004, T022, T029, T031, T035)** : tests et code compilés ensemble, sans voir le
  rouge d'abord. Le rouge a été vu pour T009, T010, T015, T016, T018, T024, T025, T026, T033.
- **Sélecteur (T018, T028, T036)** : `tracker` et `trackerLinked` sont lus dans `implementation`
  (la vue de l'API les porte), pas passés en entrées séparées ; une entrée `written` dit si la
  story a une version.
- **Créer le ticket depuis une story sans version rédigée (T036)** : l'option est désactivée avec
  son explication. Depuis la page du questionnaire d'une story qui a une version, elle ouvre la page
  de la dernière version, où se trouve la boîte de création, au lieu d'ouvrir la boîte directement.
- **Relecture sans consentement Jira** : `POST /status/refresh` rend toujours 200 ; consentement
  absent ou Jira non configuré donnent `stale: true` avec le dernier statut connu, pas un 428.
- **Ticket lu sans statut** : `JiraStoryTracker` le refuse (`JIRA_REJECTED`) ; la relecture garde le
  dernier statut connu. Les E2E dont WireMock ne donne pas de statut au ticket ne changent donc
  rien au statut de la story.
- **Réglage des statuts (T033)** : pour chaque statut, un statut visé (liste) et des statuts
  associés (cases), choisis parmi les statuts connus de l'index ; pas de saisie libre. Un statut
  réglé qui n'est plus dans l'index reste proposé (« plus vu dans l'index »).
- **Tâches (T026, research R4)** : quand un agent prend ou termine une tâche, `StoryFollow` (023)
  fait seul le mouvement de la story et le rapporte (`story`), puis le statut est relu dans Jira.
  À la relecture des tâches (page, synchronisation, reprise du suivi), la story liée n'avance que par
  `StoryStatuses` : vers En cours, et vers Implémentée seulement si un statut d'arrivée est réglé
  (023, FR-018 : sans réglage, les tâches ne ferment jamais la story). Une tâche rouverte ne fait pas
  reculer la story : Jira décide.
- **Statut d'arrivée des tâches (023) dans la correspondance** : sans liste « Implémentée » réglée,
  le statut d'arrivée du projet vaut Implémentée (`StatusMapping.withArrival`,
  `ReconcileStoryStatuses.mapping`) ; sinon « Réalisée », de catégorie « en cours », aurait rendu la
  story En cours après l'arrivée.
- **Agents sur une story non liée** : la règle R6 (`TICKET_REQUIRED`) ne vaut que pour l'utilisateur ;
  `set_feature_status` garde le chemin local (T025, « non liée : inchangé »).
- **Tests existants adaptés (T038)** : `ImplementationStatusIT`, `AgentResourceIT` et
  `AgentLatencyIT` retirent la configuration Jira avant de changer un statut local (projet relié :
  `TICKET_REQUIRED`) ; `AgentTaskResourceIT` simule le ticket de la story et ses transitions dans
  WireMock, et pose le statut initial par le dépôt ; `project-settings.page.spec.ts` attend la
  nouvelle rubrique. E2E : `us11` (vue `implementation` par `toMatchObject`, statut prêt posé avant
  de relier Jira), `us15-navigation` (rubrique « Statuts de la story dans Jira »), `us15-taches`
  (ticket de la story simulé par un scénario WireMock ; sans statut d'arrivée, toutes les tâches
  finies laissent la story En cours), `us32` (ticket « À faire » : la story importée est prête, plus
  en brouillon).
- **E2E `us33`** : la story locale naît dans le `beforeAll`, avant le réglage de Jira ; créée
  après, elle lançait une synchronisation (tickets proches) qui laissait des tickets dans l'index du
  projet par défaut, et `us4` attendait alors le choix des tickets proches au lieu de ses questions.
  `us15-taches` attend l'annonce du statut avant de recharger (la transition Jira prend du temps).
- **Story liée dont le statut n'est pas encore lu** : vue `implementation.linked` ; le sélecteur la
  traite en story liée et affiche « Jira : statut pas encore lu ». La page ne relit le statut que
  pour une story liée.
