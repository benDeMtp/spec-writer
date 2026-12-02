---
description: "Tâches de la feature 028 : l'agent disponible sur tous les écrans"
---

# Tasks: L'agent disponible sur tous les écrans

**Input**: `specs/028-agent-partout/`, avec plan.md, spec.md, research.md, data-model.md,
contracts/rest-api.md, contracts/ui.md et quickstart.md.

**Tests** : obligatoires (constitution III, TDD). Chaque test est écrit et vu échouer avant le
code. `domain` et `application` sont couverts par des tests unitaires (JaCoCo ne compte pas les
`@QuarkusTest`).

**Évaluation** : la consigne `converse-agent` et `infrastructure/llm` changent (R5). L'évaluation
est relancée avec le vrai Copilot (`-Peval`), **avec l'accord du mainteneur**, avant le commit
final (T036).

**Bundle** : le bundle initial est à 499,75 ko pour un seuil d'alerte à 500 ko. Rien du panneau ne
doit être importé statiquement par la coquille ; la taille est vérifiée après chaque tâche front
qui touche `app.ts`.

**Abréviations** : `BM` = `backend/src/main/java/fr/kawamind`, `BT` =
`backend/src/test/java/fr/kawamind`, `BR` = `backend/src/main/resources`, `F` =
`frontend/src/app`, `E` = `e2e/tests`.

## Format: `[ID] [P?] [Story] Description`

- **[P]** : parallélisable (fichiers différents, aucune dépendance sur une tâche non finie).
- **[USn]** : user story de spec.md.

## Phase 1: Setup

- [X] T001 Migration `BR/db/migration/V39__conversation_message_context.sql` selon data-model.md :
  `context_kind TEXT NULL CHECK (context_kind IN ('STORY', 'VERSION', 'JIRA_ISSUE'))`,
  `context_ref TEXT NULL`, `context_label TEXT NULL CHECK (context_label IS NULL OR
  length(context_label) BETWEEN 1 AND 200)`. Vérifier par un IT de migration existant (base de
  test neuve) que Flyway passe.

## Phase 2: Foundational

- [X] T002 [P] Test puis code : `ScreenKind` (`STORY | VERSION | JIRA_ISSUE`) et `ScreenRef` dans
  `BM/domain/conversation/`. Champs : `sessionId` (STORY, VERSION), `version` ≥ 1 (VERSION), `key`
  de forme `[A-Z][A-Z0-9_]+-\d+` (JIRA_ISSUE). `ref()` rend `<sessionId>`, `<sessionId>@v<n>` ou
  `<clé>` ; `parse(kind, ref)` fait l'inverse. Champ manquant ou invalide → `DomainException`
  `VALIDATION_FAILED`. Test `BT/domain/conversation/ScreenRefTest.java` (chaque type, aller-retour
  `ref`/`parse`, chaque refus).
- [X] T003 [P] Test puis code : `ContextTrace(kind, ref, label)` (label 1 à 200 caractères, coupé au
  delà) dans `BM/domain/conversation/ContextTrace.java`. `ConversationMessage` gagne `context`
  (nullable), posé par une surcharge `user(..., ContextTrace)`, toujours nul pour l'agent
  (`agentStarted` et dérivés le gardent nul). Tests dans `BT/domain/conversation/`.
- [X] T004 Persistance de `ConversationMessage.context` dans
  `BM/infrastructure/persistence/conversation/SqliteConversationRepository.java` (lecture et
  écriture des trois colonnes V39). IT `BT/infrastructure/persistence/…` : un message avec
  contexte relu à l'identique, un message sans contexte relu `null`.
- [X] T005 Test puis code : `ResolveScreenContext` dans
  `BM/application/conversation/ResolveScreenContext.java` (R5) :
  `resolve(UUID projectId, ScreenRef, KnowledgeBudget) → ScreenContext(ref, label, about,
  List<Found> sources, boolean outOfScope)` et `label(projectId, ScreenRef)` (sans contenu).
  - **VERSION** : libellé « <nom>, v<n> », sections de **cette** version par `DiscussionSources`
    généralisée à une version donnée (`spec:<session>@v<n>#<ancre>`, part
    `budget.discussedSpecification()`, sections partielles dans les non comparées).
  - **STORY** avec version : comme VERSION sur la dernière, libellé « Story <clé> · <nom> » (sans
    clé : « Story · <nom> »). Sans version : texte importé (026), sinon besoin saisi, en une source
    `SPECIFICATION` de ref `spec:<session>` coupée à la part.
  - **JIRA_ISSUE** : élément `TICKET` de l'index (`KnowledgeIndex.find`), libellé « Ticket <clé> ·
    <titre> ». Hors `JiraScope` : aucune source, `outOfScope`, libellé suffixé « (hors
    périmètre) ».
  - Absent, ou d'un autre projet → `NOT_FOUND`.
  Test `BT/application/conversation/ResolveScreenContextTest.java` sur des dépôts en mémoire.
  Modifier `BM/application/conversation/DiscussionSources.java` pour accepter une version donnée,
  sans changer le comportement de la 011.
- [X] T006 `ConversationLlm.AgentRequest` : `Discussed about` → `About about(String label)` dans
  `BM/domain/port/ConversationLlm.java` et ses usages (`Converse`, `infrastructure/llm/ai/…`,
  faux LLM des tests). La consigne `BR/prompts/converse-agent.txt` remplace la phrase propre à la
  spécification discutée par une phrase générale : « Ce que l'utilisateur regarde est en tête des
  sources ; "cette story", "cette spécification", "ce ticket" le désignent. » Le rejeu E2E
  (`e2e/fixtures/llm`) reste valide, car il est indexé par `userContains`.
- [X] T007 Câblage `ResolveScreenContext` dans `BM/infrastructure/config/UseCaseProducer.java`.

**Checkpoint** : `ScreenRef`, trace et résolution prêtes ; `./mvnw` ciblé vert (`/tmp/t.sh`).

## Phase 3: User Story 2 — L'agent sait ce que je regarde (P1, backend d'abord)

**Goal** : une question part avec la référence de l'écran ; l'agent reçoit l'objet en tête des
sources ; la question en garde la trace.

**Independent Test** : `POST /messages` avec `context` VERSION : la réponse rejouée cite
`spec:<id>@v<n>#…`, et `GET /api/conversations/{cid}` rend `context` sur la question.

- [X] T008 [US2] Test puis code : `Converse.send(conversationId, text, ScreenRef ref)` dans
  `BM/application/conversation/Converse.java`. La référence est résolue avant l'envoi : erreur
  400/404 avant tout enregistrement. Ensuite :
  - la trace `ContextTrace` est sur la question ;
  - le tour relit le contexte depuis la trace (`ScreenRef.parse`), y compris à la relance
    (`retry`) ;
  - les sources du contexte passent en tête, avant les documents désignés ;
  - `about` est le libellé.
  Règle R6 : dans la conversation d'une story, le contexte d'écran prime sur la story discutée.
  Sans contexte d'écran, on garde le comportement 011 (dernière version). Tests dans
  `BT/application/conversation/ConverseTest.java` (ou un nouveau `ConverseContextTest.java`).
- [X] T009 [US2] `ManageConversations.MessageView` gagne `context` (`kind`, `ref`, `label`) dans
  `BM/application/conversation/ManageConversations.java` ; test unitaire.
- [X] T010 [US2] REST, selon contracts/rest-api.md :
  - `ConversationResource.MessageInput(text, ContextInput context)` dans
    `BM/infrastructure/web/ConversationResource.java` ;
  - nouvelle ressource `GET /api/screen-context` dans
    `BM/infrastructure/web/ScreenContextResource.java`, qui rend `{kind, ref, label, outOfScope}`,
    400 et 404 ;
  - IT `BT/infrastructure/web/ScreenContextResourceIT.java` et cas `context` dans l'IT des
    conversations existant (`ConversationResourceIT` ou équivalent).
- [X] T011 [P] [US2] Front, modèle et API :
  - `ScreenRef`, `ContextTrace`, `MessageView.context` dans
    `F/core/conversations/conversations.model.ts` ;
  - `send(cid, text, context?)` et `screenContext(ref)` dans
    `F/core/conversations/conversations.api.ts` ;
  - spec Vitest de l'API.
- [X] T012 [P] [US2] Test puis code : `AgentContext` dans `F/core/agent/agent-context.ts`. Il tient
  `screen` (référence et libellé chargé par `screenContext`) et `declare(ref)`. `clear(ref)`
  n'efface que si `ref` est encore la référence déclarée. `withdrawn` (retiré) est remis à faux à
  chaque déclaration (FR-008). Spec `agent-context.spec.ts`.
- [X] T013 [US2] Déclaration du contexte par les pages, avec un test Vitest par page :
  - `F/features/questionnaire/questionnaire.page.ts` (`/sessions/:id`, STORY) ;
  - `F/features/specification/specification.page.ts` (`/sessions/:id/versions/:n`, VERSION) ;
  - `F/features/search/item-detail.page.ts` (`/jira/:key`, JIRA_ISSUE).
- [X] T014 [US2] `F/features/conversation/conversation-thread.component.ts` :
  - affiche le contexte d'une question au-dessus de sa bulle (« Conflits, v3 ») ;
  - accepte une entrée `context` envoyée avec chaque question ;
  - spec Vitest.

## Phase 4: User Story 1 — Ouvrir l'agent sans quitter l'écran (P1)

**Goal** : bouton « Agent » et panneau persistant dans la coquille, avec la ligne de contexte.

**Independent Test** : ouvrir le panneau sur une story, poser une question, aller sur Stories :
panneau et réponse toujours là ; recharger : état ouvert retrouvé.

- [X] T015 [US1] Test puis code : `AgentPanelStore` dans `F/core/agent/agent-panel.store.ts`. Il
  tient `open` (persisté `sw.agentPanelOpen`, fermé par défaut), `width` (`sw.agentPanelWidth`),
  `conversationId`, `pending` (conversation vide pas encore créée), `toggle`, `show`, `hide`,
  `startFree`, `select`, et `ensureConversation()` (crée la conversation au premier envoi). Pour
  l'instant, seulement la règle R7-2 (garder la conversation affichée, sinon la dernière libre,
  sinon une libre vide) et R7-4 (changement de projet). Spec `agent-panel.store.spec.ts`.
- [X] T016 [US1] Test puis code : `F/features/agent/agent-panel.component.ts` selon
  contracts/ui.md :
  - en-tête avec titre, « Nouvelle conversation », « Agrandir » (pour l'instant vers
    `/conversations/:cid`) et « Fermer » ;
  - fil `sw-conversation-thread` ;
  - ligne de contexte « L'agent voit : … » / « Retirer » / « Remettre » ; sans objet, « Projet
    <nom> » ; hors périmètre, le libellé le dit ;
  - saisie qui envoie avec `AgentContext` sauf s'il est retiré ;
  - `<aside id="agent-panel" aria-labelledby>`, focus sur la saisie à l'ouverture, Échap qui
    ferme et rend le focus au bouton ;
  - consentement Copilot et Copilot non configuré comme sur la page Conversation.
  Spec Vitest.
- [X] T017 [US1] Coquille `F/app.ts` :
  - bouton « Agent » (`data-tour="agent-toggle"`, `aria-expanded`, `aria-controls`) ;
  - troisième colonne réglable (poignée pointeur et flèches, comme la discussion 011) ;
  - panneau chargé par `@defer (when store.open())` ;
  - par-dessus l'écran sous 1 100 px (`role="dialog"`, `aria-modal`, `cdkTrapFocus`) ;
  - masqué en présentation (`PresentationService.active()`), sur `/premiers-pas/**`,
    `/conversation` et `/conversations/:cid`.
  Mettre à jour `F/app.spec.ts`. **Vérifier la taille du bundle initial** (`npm --prefix
  frontend run build`) : ≤ 500 ko.

**Checkpoint** : US1 et US2 utilisables en dev : panneau partout, contexte affiché et transmis.

## Phase 5: User Story 3 — Retrouver ses conversations (P2)

**Goal** : une conversation par story ; historique dans le panneau.

**Independent Test** : poser une question depuis une story non rédigée, aller sur l'accueil,
revenir : même conversation ; elle figure dans l'historique avec sa story.

- [X] T018 [US3] Test puis code, dans `BM/application/conversation/DiscussSpecification.java`
  (R6) :
  - `open` et `fresh` sans exigence de version, nom « Story : <nom> » (≤ 120, coupé) ;
  - `current` rend une vue `version` nulle sans version ;
  - `of(conversationId)` rend un contexte STORY sans version (texte importé ou besoin).
  `View.version` devient `Integer`. Tests dans `BT/application/conversation/DiscussSpecificationTest.java`.
- [X] T019 [US3] Test puis code : `Converse.send` et `retry` n'appellent plus `requireEditable`
  (story implémentée : questions acceptées). `ProposeRevision` garde son contrôle
  `SpecificationLock.requireEditable`. Ajuster les tests 011 qui attendaient `SPECIFICATION_LOCKED`
  à l'envoi (`BT/application/conversation/…`, IT web), et ajouter un test : envoi accepté,
  proposition refusée sur une story implémentée.
- [X] T020 [US3] REST `BM/infrastructure/web/SpecificationDiscussionResource.java` : `GET` et
  `POST` sans version (`version: null`), selon contracts/rest-api.md ; IT. Front : `DiscussionView.version:
  number | null` dans `F/core/conversations/conversations.model.ts`.
- [X] T021 [US3] `AgentPanelStore`, règles R7-1 et R7-3. Sur l'écran d'une story ou d'une
  version, on lit `GET /api/sessions/{id}/discussion` : on affiche la conversation si elle
  existe, sinon `pending` story (créée au premier envoi par `POST .../discussion`, puis
  message). « Nouvelle conversation » donne une conversation libre, gardée jusqu'au prochain écran
  de story. Une réponse en cours continue d'une conversation à l'autre. Spec Vitest.
- [X] T022 [US3] Historique dans le panneau : menu « Historique » qui réutilise
  `F/features/conversation/conversation-list.component.ts`, avec nom, story concernée et date,
  renommer et supprimer ; choisir une conversation l'ouvre dans le panneau
  (`store.select`). Spec Vitest.

## Phase 6: User Story 4 — Discuter une spécification depuis le panneau (P2)

**Goal** : la discussion 011 se fait dans le panneau ; relecture par différences inchangée à
côté du document.

**Independent Test** : sur une v2, « Discuter avec l'IA » ouvre le panneau ; « Proposer une
nouvelle version », relire, accepter : v3 créée.

- [X] T023 [US4] `AgentPanelStore.proposal` (signal du type `Proposal` de la page de
  spécification, déplacé dans `F/core/agent/` s'il le faut) et barre de discussion du panneau
  (R8), reprise de `F/features/specification/discussion-panel.component.ts` :
  - « Proposer une nouvelle version », rédaction suivie, « Revenir à la proposition » ;
  - affichée seulement si la conversation est celle de la story de l'écran et que l'écran est
    une version ;
  - « Nouvelle discussion » devient « Nouvelle conversation de la story » (`fresh`).
  Reprendre les tests de `discussion-panel.component.spec.ts` dans ceux du panneau.
- [X] T024 [US4] `F/features/specification/specification.page.ts` :
  - retirer la colonne de discussion (poignée, largeur `sw.discussionWidth`,
    `sw-discussion-panel`) ;
  - « Discuter avec l'IA », `?discussion=1` et `?edit=1` ouvrent le panneau (`store.show()`) ;
  - la relecture par différences lit `store.proposal` au lieu de la sortie du composant ;
  - « Revenir à la discussion » ouvre le panneau.
  Supprimer `discussion-panel.component.ts` et sa spec une fois repris. Mettre à jour
  `specification.page.spec.ts`.
- [X] T025 [US4] Lancer `E/us14-discussion.spec.ts` et l'adapter : le panneau remplace la colonne,
  avec les mêmes parcours (proposer, relire, accepter, refuser, nouvelle discussion, version
  implémentée : question acceptée, proposition refusée). Il doit être vert avant la suite.

## Phase 7: User Story 5 — Une question depuis l'accueil (P3)

- [X] T026 [US5] `F/features/home/home.page.ts` : `ask()` appelle `AgentPanelStore.ask(text)`
  (ouvre le panneau, conversation libre vide, envoi sans contexte) ; l'accueil reste affiché.
  Le questionnaire (`F/features/questionnaire/…`, « Discuter avec l'IA » d'une story non
  rédigée) ouvre le panneau sur la story au lieu de `/conversation`. Mettre à jour les specs
  Vitest. `history.state.ask` reste accepté par `/conversation`.

## Phase 8: Polish & Cross-Cutting

- [X] T027 Vue plein écran (R9) dans `F/features/conversation/conversation.page.ts` :
  - « Réduire » revient à la page précédente (`Location.back()`, sinon `/`) avec le panneau
    ouvert sur la même conversation ;
  - « Agrandir » du panneau mène à `/conversations/<id>` (sinon `/conversation`).
  Specs Vitest.
- [X] T028 Menu Accueil / Stories, sans « Conversation », dans
  `F/features/shell/nav.ts` et `main-nav` ; `/conversation` n'active plus d'entrée. Specs Vitest.
- [X] T029 [P] Visite guidée : l'arrêt « conversation » devient « agent » (cible `agent-toggle`
  sur l'accueil, texte sur le panneau et le contexte) dans `F/core/tour/tour-stops.ts`. On garde
  13 arrêts ; spec Vitest.
- [X] T030 Rejeux `e2e/fixtures/llm/28-agent-*.json` (marqueur `E2E-AGENT`, opération
  `converse-agent`) : réponse qui cite la version en contexte, et réponse simple pour le panneau
  persistant.
- [X] T031 E2E `E/us28-agent-partout.spec.ts`, d'après quickstart.md :
  - P1 : panneau persistant d'une page à l'autre, puis après rechargement ; Échap ;
  - P2 : contexte d'une version affiché, trace sur la question, retrait du contexte ;
  - P3 : conversation de story retrouvée et historique ;
  - P4 : proposition de version depuis le panneau ;
  - P5 : question depuis l'accueil ;
  - agrandir et réduire ;
  - écran étroit.
  Contrôle axe sur le panneau ouvert.
- [X] T032 Adapter les E2E qui passaient par la page Conversation, son entrée de menu ou la
  colonne de discussion : `E/us13-conversation.spec.ts`, `us15-navigation.spec.ts`,
  `us16-confluence.spec.ts`, `us16-perimetre.spec.ts`, `us18-visite.spec.ts`,
  `us21-interview.spec.ts`, `us27-accueil-stories.spec.ts`, et `us6`, `us8`, `us9`, `us11` s'ils
  cliquent « Discuter avec l'IA ».
- [X] T033 [P] Cas d'évaluation « cette version » dans
  `backend/src/test/resources/eval/discussion/cases.json` ou `conversation/cases.json` : une
  question qui désigne « cette spécification » avec un contexte VERSION, la réponse doit porter
  sur la bonne version (SC-002).
- [X] T034 [P] Documentation :
  - `README.md` : l'agent sur tous les écrans, le contexte, la vue plein écran ;
  - `CONTRIBUTING.md` : déclarer le contexte d'un nouvel écran ;
  - contrat MCP et contrats 010/011 si le comportement « story implémentée » y est décrit ;
  - `CLAUDE.md` (fait au plan, à compléter des écarts).
- [X] T035 Gates : `quarkus_stop` ; supprimer `backend/target/jacoco.exec` et
  `backend/target/test-data` ; `./mvnw -B verify -DskipDependencyCheck` ; E2E complets sur le
  jar ; taille du bundle initial ≤ 500 ko.
- [X] T036 Évaluation LLM : **demander l'accord du mainteneur**, puis `./mvnw -pl backend verify
  -Peval` (vrai Copilot), committer `last-run.json` ; `ci/check-eval.sh` vert.

## Dependencies & Execution Order

- **Setup (T001)** → **Foundational (T002–T007)** : T002 et T003 en parallèle ; T004 après T003 ;
  T005 après T002 ; T006 indépendant ; T007 après T005.
- **US2 backend (T008–T010)** après Foundational. **US2 front (T011–T014)** : T011 et T012 en
  parallèle, puis T013 et T014.
- **US1 (T015–T017)** après T011–T012 (le panneau envoie avec le contexte). On commence par US2
  côté backend parce que le panneau de US1 a besoin de l'envoi avec contexte. US1 et US2 sont
  livrées ensemble comme MVP.
- **US3 (T018–T022)** après US1 : T018–T020 côté backend, puis T021 et T022.
- **US4 (T023–T025)** après US3 (conversation de story) ; c'est l'étape risquée (R8).
- **US5 (T026)** après US1.
- **Polish (T027–T036)** : T027 et T028 après US1 ; T029, T033 et T034 en parallèle ; T030–T032
  après toutes les stories ; T035 puis T036 en dernier.

## Parallel Example

```text
T002 ScreenRef  ‖  T003 ContextTrace  ‖  T006 About + consigne
T011 modèle/API front  ‖  T012 AgentContext
T029 visite  ‖  T033 cas d'évaluation  ‖  T034 documentation
```

## Implementation Strategy

1. **MVP = US2 + US1** (T001–T017) : panneau partout, contexte affiché et transmis, trace. C'est
   déjà la demande principale (moins de clics, l'agent sait ce qu'on regarde).
2. **US3** : conversation de story et historique.
3. **US4** : discussion de spécification dans le panneau, étape risquée isolée, us14 vert avant
   la suite.
4. **US5**, puis polish : vue plein écran, menu, visite, E2E, évaluation, gates.

Commits par groupe logique : backend (contexte, story), front (panneau, page de spécification),
E2E, documentation, évaluation.

## Écarts relevés à l'implémentation

- **Consigne de l'agent** : le contexte d'écran s'ajoute (`<ecran-regarde>`, `AgentRequest.screen`)
  au lieu de remplacer `Discussed` ; sur une version de la story discutée, `Discussed` prend la
  version affichée. Les rejeux E2E et l'évaluation existants restent valables.
- **Version affichée** : le panneau y ouvre (et crée au besoin) la conversation de la story, comme la
  discussion 011 ; ailleurs, la conversation n'est créée qu'au premier envoi.
- **Route du libellé** : `GET /api/projects/{id}/screen-context` (projet explicite) ; erreurs 422 et
  non 400 pour une référence mal formée.
- **Coquille** : bouton et panneau chargés par import dynamique (`features/agent/agent-shell.ts`)
  plutôt que `@defer`, dont le runtime dépassait le seuil du bundle initial (499,85 ko).
- **ArchUnit** : `DiscussSpecification` quitte les cas d'usage gardés par le verrou (il n'écrit plus
  que des conversations) ; `ProposeRevision` reste gardé.
- **Échap** : dans le panneau, il referme d'abord ce qui y est ouvert (choix des changements, liste
  des mentions), puis le panneau.
