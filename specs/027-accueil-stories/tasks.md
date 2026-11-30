---
description: "Tâches de la feature 027 : accueil « où j'en suis » et une seule liste des stories"
---

# Tasks: Accueil « où j'en suis » et une seule liste des stories

**Input**: `specs/027-accueil-stories/`, avec plan.md, spec.md, research.md, data-model.md,
contracts/rest-api.md, contracts/ui-routes.md et quickstart.md.

**Tests** : obligatoires (constitution III, TDD). Chaque test est écrit et vu échouer avant le
code. `domain` et `application` sont couverts par des tests unitaires (JaCoCo ne compte pas les
`@QuarkusTest`).

**Évaluation** : aucune consigne ni code LLM ne change ; vérifier `ci/check-eval.sh` en fin de
feature.

**Abréviations** : `BM` = `backend/src/main/java/fr/kawamind`, `BT` =
`backend/src/test/java/fr/kawamind`, `F` = `frontend/src/app`, `E` = `e2e/tests`.

## Format: `[ID] [P?] [Story] Description`

- **[P]** : parallélisable (fichiers différents, aucune dépendance sur une tâche non finie).
- **[USn]** : user story de spec.md.

## Phase 1: Setup

- [X] T001 Routes de l'interface selon `contracts/ui-routes.md` dans `F/app.routes.ts` : `''` →
  accueil (page provisoire vide `F/features/home/home.page.ts`), `conversation` → page de
  conversation, `stories` (onglets, enfants `''` et `tickets`), redirections `sessions` →
  `stories` et `jira` → `stories/tickets` (exactes, `pathMatch: 'full'`) ; `/sessions/:id…`,
  `/jira/:key`, `/conversations/:cid`, `/nouveau` inchangés.

## Phase 2: Foundational

- [X] T002 [P] Test puis code : `StoryProgress.of(state, latestVersion, syncState, ticketChanged,
  lostJiraKey, implementationStatus, readable)` dans `BM/domain/session/StoryProgress.java`, enums
  `StoryStage` et `NextAction` ; test de table `BT/domain/session/StoryProgressTest.java` couvrant
  chaque ligne de data-model.md **dans l'ordre de priorité** (illisible → `DAMAGED/NONE` ;
  `IMPLEMENTED` → `DONE/OPEN` ; lien perdu → `JIRA_LINK_LOST/OPEN` ; sans version + ticket modifié
  → `TICKET_CHANGED/REFRESH_TICKET` ; sans version + `QUESTIONING` → `QUESTIONING/ANSWER` ; sans
  version + liée → `NOT_WRITTEN/WRITE` ; sans version → `READY_TO_GENERATE/GENERATE` ; `CONFLICT`
  → `JIRA_CONFLICT/RESOLVE_CONFLICT` ; `LOCAL_AHEAD` → `CHANGES_TO_SEND/SEND_TO_JIRA` ;
  `IN_PROGRESS` → `IN_PROGRESS/FOLLOW_TASKS` ; `READY` → `READY_TO_IMPLEMENT/FOLLOW_TASKS` ;
  sinon `WRITTEN/REVIEW`) et `inProgress()` (faux pour `DONE` et `DAMAGED`).
- [X] T003 [P] Test puis code : lecture groupée « dernière version par session » (numéro et date
  de création) dans `BM/domain/port/SpecificationRepository.java` et son adaptateur SQLite ;
  `ManageSessions.list` l'utilise au lieu de `lastNumber` par session et expose la date ; IT de
  l'adaptateur.
- [X] T004 `SessionSummary` gagne `stage`, `nextAction`, `lastActivityAt` (=
  `max(session.updatedAt, date de la dernière version)`) dans `BM/infrastructure/web/SessionViews.java` ;
  `SessionResource.list` lit d'un coup les liens, les liens perdus (`LostJiraLinks`) et, pour les
  seules stories liées sans version, le ticket modifié (`RefreshImportedText.changed`), puis trie
  par `lastActivityAt` décroissante ; tests `BT/infrastructure/web/SessionViewsStoryTest.java`
  et IT de la liste (ordre, étapes).
- [X] T005 [P] Front : `stage`, `nextAction`, `lastActivityAt` dans
  `F/core/sessions/sessions.model.ts` ; table des libellés d'étape et d'action et de la
  destination (data-model.md, « Libellés et destinations ») dans
  `F/core/sessions/story-progress.ts` (+ spec Vitest : chaque `NextAction` a un libellé et une
  destination, `/sessions/:id/versions/:n` quand une version existe, sinon `/sessions/:id`).

**Checkpoint** : socle prêt (étapes et actions servies par la liste, libellés front).

## Phase 3: User Story 1 - Voir où j'en suis en ouvrant l'outil (P1) 🎯 MVP

**Goal** : l'accueil montre les stories en cours et l'action suivante de chacune.

**Independent Test** : quickstart P1 et P3.

- [X] T006 [US1] Accueil `F/features/home/home.page.ts` : titre du projet courant ; zone
  « Demander à l'agent… » (champ + bouton Envoyer, refus d'une question vide) qui navigue vers
  `/conversation` avec `state: { ask }` ; section « Stories en cours » (au plus 10 stories dont
  `inProgress`, ordre de la liste, titre, clé Jira, libellé d'étape, bouton d'action suivante vers
  sa destination ; lien « Toutes les stories » vers `/stories` quand il y en a plus) ; état vide
  « Commencer une story » (`/nouveau`) ; spec Vitest `home.page.spec.ts`.
- [X] T007 [US1] Conversation : `/conversation` lit `history.state.ask`, crée la conversation et
  envoie la question (le `prefill` de la 026 reste un préremplissage sans envoi), puis efface
  l'état, dans `F/features/conversation/conversation.page.ts` (+ spec).
- [X] T008 [US1] Liens internes vers l'ancienne conversation `/` : bouton « Nouvelle
  conversation », « Discuter avec l'IA » de la story (026), retours de la page de conversation,
  mis à jour vers `/conversation` (`grep "'/'"` dans `F`), specs ajustées.

**Checkpoint** : l'accueil est utilisable seul.

## Phase 4: User Story 2 - Voir les tickets arrivés et les reprendre (P1)

**Goal** : les tickets non repris du périmètre, importables en un clic.

**Independent Test** : quickstart P2.

- [X] T009 [US2] Test puis code : `IssueFilters` gagne `unlinked` dans
  `BM/domain/jira/IssueFilters.java` (`ALL` : `unlinked = false`) ; `SqliteListedIssues.filtered`
  ajoute `and x.session_id is null` ; `ListProjectIssues.run` et `ProjectIssuesResource`
  acceptent `@QueryParam("unlinked") @DefaultValue("false")` ; tests dans
  `BT/infrastructure/knowledge/SqliteListedIssuesIT.java` (page et total filtrés) et test unitaire
  de `ListProjectIssues`.
- [X] T010 [US2] Front : paramètre `unlinked` dans l'API des tickets du projet (`F/core/jira/…`) ;
  section « Tickets arrivés » de l'accueil : 10 au plus, filtres label et non terminés de la 024,
  clé, titre, statut, « Importer » (consentement Jira seul, comme `item-detail`, puis
  `/sessions/:id`), lien vers la page du ticket, « N tickets à reprendre » vers
  `/stories/tickets` ; Jira non configuré → invitation vers les réglages du projet ; spec Vitest.

**Checkpoint** : US1 + US2 : l'accueil complet.

## Phase 5: User Story 3 - Une seule liste des stories (P2)

**Goal** : page Stories à deux onglets, à la place de Spécifications et Tickets Jira.

**Independent Test** : quickstart P4.

- [X] T011 [US3] Déplacer `F/features/sessions/sessions.page.ts` (et sa spec) vers
  `F/features/stories/stories-list.page.ts` ; coquille `F/features/stories/stories.page.ts` :
  titre « Stories », `mat-tab-nav-bar` (« Stories » `/stories`, « Tickets Jira »
  `/stories/tickets`) et `router-outlet` ; `JiraIssuesPage` chargée dans l'onglet sans son
  titre de page (titre gardé pour un lecteur d'écran) ; specs.
- [X] T012 [US3] Liste : libellé d'étape de `story-progress.ts` à la place du calcul local
  (`STATES`, cas « Pas encore rédigée ») ; filtre par étape (« Toutes », « En cours »,
  « Pas encore rédigée », « Modifications à envoyer », « À implémenter », « Terminées ») combiné
  à la recherche ; renommer, supprimer, séances inchangés ; spec.
- [X] T013 [US3] Références aux anciennes adresses : `F/features/shell/nav.ts` (entrée active),
  `F/features/projects/project-switcher.component.ts` (retour à `/stories` ou
  `/stories/tickets`), liens « Ouvrir la story » et retours de `item-detail`, `need.page.ts`
  (suppression d'une story), visite guidée `F/core/tour/tour-stops.ts` et `tour.service.ts`
  (routes et cibles `data-tour`) ; specs ajustées.

## Phase 6: User Story 4 - Le même vocabulaire partout (P3)

**Goal** : « story » pour l'objet de travail, « spécification » pour son contenu.

**Independent Test** : SC-005 (menu, accueil, page Stories).

- [X] T014 [US4] Menu `F/features/shell/main-nav.component.ts` : bloc Projet « Accueil » (`/`),
  « Stories » (`/stories`), « Conversation » (`/conversation`), « Connaissance du projet »,
  « Réglages du projet » ; plus d'entrée « Spécifications » ni « Tickets Jira » ; spec.
- [X] T015 [US4] Libellés : « Nouvelle story » (titre de `/nouveau`, boutons), « Supprimer la
  story », « Nom de la story », annonces et titres de la liste ; la page d'une version garde
  « spécification » ; specs Vitest ajustées.

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T016 E2E `E/us27-accueil-stories.spec.ts` : accueil avec stories en cours (étape, action,
  navigation), tickets arrivés et import, question à l'agent (fixture de rejeu
  `e2e/fixtures/llm/27-…json`), page Stories à onglets, redirections `/sessions` et `/jira`,
  accessibilité (axe) de l'accueil et des deux onglets.
- [X] T017 E2E existants : `goto('/')` pour la conversation → `/conversation` ; `/sessions` et
  `/jira` → nouvelles adresses ; libellés du menu et de la liste ; visite guidée (`us18`).
- [X] T018 Documentation : README (accueil, Stories), CLAUDE.md (feature en cours 027), écarts
  dans `specs/027-accueil-stories/`.
- [X] T019 Gates (en demandant d'abord à l'utilisateur d'arrêter l'outil), `ci/check-eval.sh`,
  puis commits par groupe logique.

## Dependencies & Execution Order

- Phase 1 → Phase 2 → US1 → US2 → US3 → US4 → Polish.
- T004 dépend de T002 et T003 ; T006 de T005 ; T010 de T009 et T006 ; T012 de T005 et T011 ;
  T013 et T014 de T011.

## Parallel Example

- Phase 2 : T002, T003, T005 ensemble.
- US3 / US4 : T013 et T015 ensemble après T011.

## Implementation Strategy

1. MVP : Phase 1, Phase 2, US1 (l'accueil montre où j'en suis).
2. US2 : les tickets arrivés sur l'accueil.
3. US3 puis US4 : une seule liste, un seul vocabulaire.
