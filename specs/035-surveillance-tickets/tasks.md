# Tasks: Surveillance des tickets en travail et conflit montré par le diff Jira

**Input**: Design documents from `specs/035-surveillance-tickets/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/rest-api.md,
contracts/agent-api.md, contracts/ui.md, quickstart.md

**Tests**: TDD obligatoire (constitution III) : chaque test est écrit et vu en échec avant le code
qu'il couvre.

Chemins Java relatifs à `backend/src/main/java/fr/kawamind/` (code) et
`backend/src/test/java/fr/kawamind/` (tests).

## Phase 1: Setup

- [X] T001 Migration `backend/src/main/resources/db/migration/V45__ticket_watch.sql` : table
  `ticket_watch` (`session_id` TEXT PK FK `session(id)` ON DELETE CASCADE, `issue_key` TEXT NOT NULL,
  `reference_text` TEXT CHECK length ≤ 100000, `reference_updated` TEXT, `jira_text` TEXT CHECK
  length ≤ 100000, `jira_updated` TEXT, `changed_at` TEXT, `checked_at` TEXT) ; table
  `agent_feature_read` (`connection` TEXT NOT NULL, `issue_key` TEXT NOT NULL, `ticket_text` TEXT NOT
  NULL CHECK length ≤ 100000, `read_at` TEXT NOT NULL, PK (`connection`, `issue_key`), index
  `agent_feature_read_key_at (issue_key, read_at)`) ; `app_settings.notify_ticket_changes INTEGER
  NOT NULL DEFAULT 1`

## Phase 2: Foundational (bloquant)

- [X] T002 [P] Tests `domain/jira/TicketWatchTest.java` et `TicketTextTest.java` : `TicketText.of`
  (`# titre`, ligne vide, Markdown ; espaces de fin normalisés ; coupé à 100 000) ; `TicketWatch`
  `exchanged` (référence = texte, `changedAt` nul), `observed` (texte ≠ référence → `changedAt` posé
  une fois ; texte = référence → effacé ; référence inconnue → changement), `pending()`
- [X] T003 `domain/jira/TicketText.java`, `domain/jira/TicketWatch.java`,
  `domain/port/TicketWatchRepository.java` (`find`, `save`, `all`)
- [X] T004 Persistance JPA de `ticket_watch` dans `infrastructure/persistence/jira/` (entité,
  repository) ; IT `TicketWatchRepositoryIT`
- [X] T005 [P] Test `application/jira/TicketReferencesTest.java` : `exchanged(sessionId, JiraIssue,
  issueUrl)` écrit référence et texte Jira (`WikiMarkup.toMarkdown`), efface le changement
- [X] T006 `application/jira/TicketReferences.java` ; appel après chaque échange :
  `CreateJiraTicket` (relecture après création), `PushToJira.push` (relecture existante) et
  `takeJira`, `ImportJiraIssue.asIs` et `run`, `RefreshImportedText.run` ; tests existants adaptés
  (`PushToJiraTest`, `ImportJiraIssueAsIsTest`, `RefreshImportedTextTest`, `CreateJiraTicketTest`) ;
  câblage `infrastructure/config/UseCaseProducer.java`

## Phase 3: User Story 1 - Alerte quand le ticket d'une story en travail change (P1) 🎯 MVP

**Goal** : détection rapprochée, événement, notification, bandeau, étape.

**Independent Test** : quickstart 1, 2.

- [X] T007 [P] [US1] Test `application/jira/WatchTicketsTest.java` : `worked` (non implémentée et :
  activité ≤ 24 h, IN_PROGRESS, tâche tenue, lue par un agent ≤ 1 h ; 200 au plus, plus récentes
  d'abord ; implémentée ou inactive exclue) ; `tick` (lots de 50 par préfixe de clé ; date inchangée →
  pas de lecture complète ; date changée → `check`) ; `check` (texte changé → `changedAt`, événement
  `TicketChanged` une fois par texte ; statut seul → rien ; retour à la référence → effacé ; sans
  ligne : initialisation silencieuse si date ≤ `lastKnownUpdated`, sinon changement à référence
  inconnue ; Jira injoignable → rien) ; purge des lectures d'agent > 7 jours
- [X] T008 [US1] `domain/sync/TicketChanged.java` ; `domain/port/AppEvents.java` :
  `publish(TicketChanged)` ; `infrastructure/events/CdiAppEvents.java`,
  `infrastructure/events/SourceUpdates.java` (flux de tous les événements, nom par type) et
  `infrastructure/web/EventsResource.java` (`ticket-changed`) ; `EventsResourceIT` étendu
- [X] T009 [US1] `application/jira/WatchTickets.java` (`worked`, `tick`, `check`, `view`) ;
  `domain/agent/AgentFeatureRead.java`, `domain/port/AgentFeatureReads.java` et sa persistance JPA
  (utilisée par `worked`) ; câblage `UseCaseProducer`
- [X] T010 [US1] `infrastructure/scheduling/TicketWatchJob.java` (`@Scheduled` `ticket-watch`,
  `specwriter.jira.watch.every` 2m / `%e2e` 2s, `delayed` 30s / `%e2e` 1s) dans
  `application.properties` ; IT `TicketWatchJobIT` (profil scheduler activé, comme `SourceSyncJobIT`)
- [X] T011 [US1] IT `infrastructure/web/TicketChangeResourceIT.java` (WireMock, sous Maven) :
  `POST /api/sessions/{id}/ticket-change/check` puis `GET` (contracts/rest-api.md) ; diff contenant la
  ligne ajoutée ; statut seul → `pending` faux ; story non liée → 404
- [X] T012 [US1] `infrastructure/web/TicketChangeResource.java` (`check`, `GET`)
- [X] T013 [P] [US1] Test `domain/session/StoryProgressTest.java` : changement en attente sur story
  rédigée → `TICKET_CHANGED` / `REFRESH_TICKET` ; avec `LOCAL_AHEAD` → `JIRA_CONFLICT`
- [X] T014 [US1] `domain/session/StoryProgress.java`, `application/session/StorySummaries.java`,
  `infrastructure/web/SessionResource.java` (`ticketChanged` du détail) lisent
  `TicketWatchRepository`
- [X] T015 [P] [US1] Réglage `ticketChanges` : test `application/settings/ManageNotificationsTest.java`
  puis `ManageNotifications.java`, `SettingsRepository`, `SettingsJpaRepository`,
  `AppSettingsEntity`, `NotificationSettingsResource` (absent d'un PUT : inchangé)
- [X] T016 [P] [US1] Tests front `frontend/src/app/shared/ui/ticket-change-banner.component.spec.ts`
  (région nommée, titre et date, diff, référence inconnue, actions émises) et
  `frontend/src/app/core/events/app-events.service.spec.ts` (`ticket-changed` : signal, notification
  seulement si meneur, permission et réglage ; clic → story)
- [X] T017 [US1] `frontend/src/app/shared/ui/ticket-change-banner.component.ts` ;
  `core/jira/jira.api.ts` (`checkTicketChange`, `ticketChange`) et `jira.model.ts` ;
  `core/events/app-events.service.ts` ; `core/settings/notifications.api.ts` et
  `features/settings/notifications-card.component.ts` (case « Tickets modifiés dans Jira »)
- [X] T018 [US1] Bandeau sur `features/questionnaire/questionnaire.page.ts` (remplace l'ancien
  « Le ticket a changé dans Jira depuis son import ») et `features/specification/specification.page.ts`
  : `check` à l'ouverture, relecture sur événement de la story ; specs des deux pages adaptées ;
  libellé « Voir les changements » de `core/sessions/story-progress.ts`

## Phase 4: User Story 2 - Reprendre ou intégrer, rédiger en connaissance de cause (P1)

**Goal** : sorties de l'alerte et confirmation de génération.

**Independent Test** : quickstart 3, 4.

- [X] T019 [P] [US2] Tests `application/jira/WatchTicketsTest.java` : `integrate(sessionId)` (référence
  avancée, changement effacé, lien `merged` si `LOCAL_AHEAD`, rien sinon ; rien en attente →
  `NO_TICKET_CHANGE`) ; `PushToJiraTest` : `takeJira(sessionId)` direct ; `RefreshImportedText`
  efface le changement
- [X] T020 [US2] `WatchTickets.integrate`, `PushToJira.takeJira(sessionId)` public ;
  `ErrorCode.NO_TICKET_CHANGE` (409) ; routes `POST …/ticket-change/integrate` et `…/take` ; IT
  `TicketChangeResourceIT` étendu
- [X] T021 [US2] Front : actions du bandeau (reprendre le texte / la version Jira, intégrer) ;
  confirmation avant génération (`questionnaire.page.ts`, `specification.page.ts`) avec « Voir les
  changements », « Générer quand même », « Annuler » ; tests des deux pages

## Phase 5: User Story 3 - Un agent est prévenu et doit relire (P2)

**Goal** : lectures par connexion, `ticketChanged`, `jiraDiff`, `TICKET_CHANGED`.

**Independent Test** : quickstart 5.

- [X] T022 [P] [US3] Tests `application/agent/GetFeatureTicketTest.java`,
  `application/task/AgentTasksTest.java` (ou `AgentTicketChangeTest`) : lecture enregistrée par
  connexion (story liée et ticket non repris) ; `ticketChanged`/`jiraDiff` depuis la lecture
  précédente ; `start`/`complete` refusés `TICKET_CHANGED` après changement, acceptés après relecture ;
  connexion sans lecture : pas de refus ; autre connexion : refus maintenu ; ticket lu puis importé
  implicitement après changement → refus
- [X] T023 [US3] `GetFeature` (champs `ticketChanged`, `jiraDiff`, enregistrement), `AgentTasks`
  (`check` puis comparaison ; champs sur `NextAnswer`, `TaskAnswer`) ; `ErrorCode.TICKET_CHANGED`
  (409) avec `issueKey` et `jiraDiff` dans la réponse d'erreur ; `AgentResource` passe la connexion
- [X] T024 [US3] `mcp/Tools.java` : descriptions (`get_feature`, `next_task`, `start_task`,
  `complete_task`) et texte du refus suivi du diff ; `McpBridgeTest` étendu ; IT
  `AgentTicketResourceIT` étendu (refus puis relecture, WireMock)

## Phase 6: User Story 4 - Conflit par le diff Jira, sans fusion par l'IA (P2)

**Goal** : diff dans le conflit, `INTEGRATE`, fusion retirée.

**Independent Test** : quickstart 6.

- [X] T025 [P] [US4] Tests `PushToJiraTest` : `Conflict` porte `jiraDiff` et `referenceKnown` ;
  `INTEGRATE` → `merged`, référence avancée, aucune écriture Jira ; tests de fusion retirés ;
  `JiraLinkResource` : `AI_MERGE` → 400
- [X] T026 [US4] `domain/jira/ConflictResolution.java` (`OVERWRITE`, `TAKE_JIRA`, `INTEGRATE`),
  `PushToJira`, `JiraLinkResource` (`ConflictProblem.jiraDiff`, `referenceKnown`) ; suppression de
  `MergeRequest`, `LlmClient.mergeConflict`, `LangChainLlmClient`, `UserMessages.merge`,
  `SpecificationAi.merge`, `prompts/merge-conflict.txt`, `e2e/fixtures/llm/08-jira-merge.json`,
  `backend/src/test/resources/llm-replay/10-merge.json`, branche `CONFLICT_MERGE` de `AcceptAiEdit`
  et paramètres Jira de `ProposalStore` ; tests adaptés (`StubLlm`, `SpecificationAiTest`,
  `SkillLibraryTest`, `SearchAndJiraResourceIT`) ; `e2e/fixtures/llm/README.md`
- [X] T027 [US4] Front : test puis `features/jira/conflict-dialog.component.ts` (+ spec : diff,
  version repliée, trois choix, pas de fusion) ; `core/jira/jira.model.ts`, `jira.api.ts` (`INTEGRATE`,
  plus de `merge`) ; `specification.page.ts` (`resolve`, plus de `mergeProposal`) ; specs adaptées

## Phase 7: Polish

- [ ] T028 E2E `e2e/tests/us35-surveillance-tickets.spec.ts` : quickstart 1 à 7 (WireMock à
  scénarios) ; `e2e/tests/us6-search-edit.spec.ts` V13 adapté (plus de fusion par l'IA)
- [X] T029 Adapter les autres tests que la spec contredit et noter chaque écart ci-dessous
- [X] T030 [P] Documentation : `README.md` (conflit, notifications, agents), `docs/jira-et-mcp.md`
  (surveillance, états, diff, `TICKET_CHANGED`, fin des écarts « Changements Jira sur une story
  rédigée »), `CLAUDE.md` (feature en cours 035)
- [X] T031 Gates : `rm backend/target/jacoco.exec`, `./mvnw -B verify -DskipDependencyCheck`, puis
  `npm --prefix e2e test` sur le jar construit

## Dependencies & Execution Order

- T001 avant tout ; T002–T006 avant les stories.
- US1 (T007–T018) avant US2 (mêmes routes et bandeau) et US3 (`check`, lectures).
- US4 ne dépend que de T006 : parallélisable avec US2 et US3 côté backend.
- Polish en dernier.

## Parallel Example

```text
T002 (TicketWatchTest) ∥ T005 (TicketReferencesTest)
T007 (WatchTicketsTest) ∥ T013 (StoryProgressTest) ∥ T015 (réglage) ∥ T016 (tests front)
T022 (agents) ∥ T025 (conflit)
```

## Implementation Strategy

MVP = Phases 1 à 3 (US1) : l'utilisateur est alerté avec le diff. Puis US2 (sorties), US3 (agents),
US4 (conflit sans fusion), et les gates avant chaque commit.

## Écarts

- **`ProposalStore`** garde ses paramètres Jira (`jiraUpdated`, `jiraDescriptionHash`) : 32 appels,
  sans effet depuis le retrait de la branche `CONFLICT_MERGE` d'`AcceptAiEdit`. `PushToJira` garde
  aussi son paramètre `ProposalStore`, inutilisé. À retirer dans un nettoyage dédié.
  `VersionOrigin.CONFLICT_MERGE` reste pour les versions déjà créées.
- **`AI_MERGE`** reçoit 422 `VALIDATION_FAILED`, pas 400 : c'est le statut du code dans l'outil
  (contrat et quickstart corrigés).
- **Confirmation avant de rédiger** : sur la page d'une spécification rédigée, elle porte sur
  « Créer une évolution » ; la discussion avec l'IA n'est pas bloquée (sa proposition se relit
  avant d'être appliquée).
- **Quickstart 6** (conflit) est couvert par `us6` V13 adapté, pas par `us35` : une version rédigée
  exige le modèle rejoué.
- **`ticketChanged` du détail de session** vaut aussi pour une story rédigée (026 le limitait aux
  stories sans version) ; « Reprendre le texte du ticket » devient « Reprendre le texte Jira » dans
  le bandeau commun, et l'action suivante `REFRESH_TICKET` s'affiche « Voir les changements ».
- **`PUT /api/settings/notifications`** : un champ absent est inchangé ; avant, un corps sans
  `sourceUpdates` le désactivait.
