---
description: "Tâches de la feature 029 : la feature comme contexte"
---

# Tasks: La feature comme contexte

**Input**: `specs/029-feature-contexte/` : plan.md, spec.md, research.md, data-model.md,
contracts/rest-api.md, contracts/external.md, contracts/ui.md, quickstart.md.

**Tests** : obligatoires (constitution III, TDD). Chaque test est écrit et vu échouer avant le
code. `domain` et `application` sont couverts par des tests unitaires, car JaCoCo ne compte pas
les `@QuarkusTest`.

**Évaluation** : la consigne `converse-agent` change (R9). L'évaluation est relancée avec le vrai
Copilot (`-Peval`), **avec l'accord du mainteneur**, avant le commit final (T037).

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

- [X] T001 Vérifier le risque 2 du plan : l'outil d'exploration de l'agent (`BM/application/conversation/Converse`, exploration 025) et `ExplorationRequest` / `ExploringKnowledge` acceptent-ils un texte qui n'est pas dans l'index ? Noter la réponse en tête de la section « Écarts » de ce fichier. Elle décide de T020 et T024.
- [X] T002 Migration `BR/db/migration/V40__story_feature.sql` selon data-model.md :
  - table `story_feature` : `session_id` PK avec `ON DELETE CASCADE`, contraintes `CHECK` de
    `mode`, `state` et `reason` ;
  - table `feature_page` : PK `(project_id, page_id)`, `version >= 1` ;
  - reconstruction de `project_source_reliability` avec `FEATURE` dans `CHECK (origin IN (...))`,
    lignes recopiées ;
  - `conversation_message.context_withdrawn INTEGER NOT NULL DEFAULT 0 CHECK (context_withdrawn IN (0,1))`.

  Vérifier par un IT de migration (base remplie avec une fiabilité réglée) que les lignes de
  fiabilité survivent.

## Phase 2: Foundational

- [X] T003 [P] Domaine `BM/domain/feature/` : `FeatureMode`, `FeatureState`, `FeatureReason`,
  `FeaturePageRef` (pageId numérique), `StoryFeature` (fabriques, `transmissible()` vrai pour
  FOUND et CHOSEN seulement, règle « une résolution automatique ne change ni le mode ni la page
  en CHOSEN ou EXCLUDED », candidates ≤ 20, titres ≤ 255), `FeaturePage` (`text(room)` dans
  l'ordre des sections avec indicateur « coupée », `stale(now)` à 60 s). Tests d'abord :
  `BT/domain/feature/StoryFeatureTest`, `FeaturePageTest`.
- [X] T004 [P] `SourceOrigin.FEATURE("feature", "Feature")` réglable ; `ReliabilitySettings.defaultLevel(FEATURE) = REFERENCE` ; `KnowledgeBudget.feature()` = `mentionedPart`. Tests : `ReliabilitySettingsTest`, `KnowledgeBudgetTest`. Vérifier que la liste des sortes de `ReliabilityResource` (et le front des réglages) montre « Feature » sans autre changement ; sinon l'ajouter.
- [X] T005 [P] `ContextTrace` gagne `withdrawn` (booléen ; ni kind ni ref quand vrai). `ConversationMessage` le garde. `SqliteConversationRepository` lit et écrit `context_withdrawn`. Tests : `ContextTraceTest`, `ConversationPersistenceIT`.
- [X] T006 Ports `BM/domain/port/` :
  - `IssueTracker.epicOf(endpoint, key)` et `IssueTracker.confluenceLinks(endpoint, epicKey)`
    (data-model.md, record `EpicRef`) ;
  - `StoryFeatureRepository` et `FeaturePageRepository`.

  Mettre à jour les doubles de test existants de `IssueTracker`.
- [X] T007 Jira (contracts/external.md) dans `BM/infrastructure/jira/` :
  - `JiraApi` : `GET /field`, `GET /issue/{key}/remotelink` ;
  - `JiraRestClient.epicOf` : champ « Epic Link » retrouvé par `schema.custom`
    `com.pyxis.greenhopper.jira:gh-epic-link`, sinon par le nom, gardé en mémoire par point
    d'accès ; lien d'Epic, puis parent Epic, puis parent d'une sous-tâche (deux niveaux) ; 403/404
    sur l'Epic rendus distincts d'un ticket sans Epic ;
  - `JiraRestClient.confluenceLinks`.

  Tests WireMock d'abord dans `BT/infrastructure/jira/JiraEpicIT` : lien d'Epic, parent Epic,
  sous-tâche, pas d'Epic, Epic 403, champ absent, liens distants.
- [X] T008 [P] Persistance `BM/infrastructure/persistence/feature/` : entités et dépôts SQLite
  de `story_feature` (candidates en JSON) et de `feature_page` (sections en JSON). IT
  `BT/infrastructure/persistence/StoryFeaturePersistenceIT` : aller-retour, cascade à la
  suppression de la story.
- [X] T009 `ReadFeaturePage` (`BM/application/feature/`), selon R3 et R8 :
  - lecture par `ConfluenceClient.page` puis `content` ;
  - cache `feature_page` relu seulement si la version change ;
  - vérification au plus une fois par minute ;
  - réseau en panne : cache marqué non vérifié ;
  - 404/403 : illisible.

  Tests unitaires d'abord (`ReadFeaturePageTest`, horloge simulée).

**Checkpoint** : domaine, ports, Jira, cache de page prêts.

## Phase 3: User Story 1 — La feature retrouvée et montrée (P1) 🎯 MVP

**Goal**: ouvrir une story montre sa feature, ou la raison de son absence.

**Independent Test**: quickstart 1 et 2.

- [X] T010 [US1] Tests d'abord, `ResolveStoryFeatureTest`, une méthode par raison de FR-006 et par
  cas de R2 : un lien distant, adresse dans la description (`[titre|url]` et URL nue),
  `/display/…` résolu, autre hôte, plusieurs pages (`AMBIGUOUS`, rien de retenu), doublons, pas de
  ticket, pas d'Epic, Epic illisible, Confluence ou Jira non configuré, page illisible, mode
  CHOSEN/EXCLUDED respecté.
- [X] T011 [US1] `ResolveStoryFeature` (`BM/application/feature/`) : `run(sessionId)`, et
  `current(sessionId)` avec résolution en arrière-plan si la dernière a plus de 5 min (fil
  virtuel, une seule à la fois par story) (R7). Extraction des adresses Confluence d'un texte
  dans une classe à part du domaine (`ConfluenceAddresses`) avec ses tests. Câblage dans
  `UseCaseProducer`.
- [X] T012 [US1] `StoryFeatureResource` : `GET /api/sessions/{id}/feature` (contracts/rest-api.md,
  vue avec `epic.url`, `page.url`, `level`, `refreshing`). IT `StoryFeatureResourceIT` avec
  WireMock (Jira et Confluence) : FOUND, AMBIGUOUS, NONE et story d'un autre projet (404).
  Vérifier que la vue Jira et l'index ne contiennent pas l'Epic (SC-006).
- [X] T013 [P] [US1] Front `F/core/story-feature/story-feature.model.ts` et `story-feature.api.ts`
  (get, put) avec leurs tests.
- [X] T014 [US1] `F/features/story-feature/story-feature.component.ts` (contracts/ui.md) : tous
  les états et raisons, liens externes, `refreshing` (relecture unique après 2 s), région
  `aria-label` et `aria-live`. Test d'abord, `story-feature.component.spec.ts`.
- [X] T015 [US1] Placer `sw-story-feature` sur la page de la story (questionnaire et story non
  rédigée de la 026) et sur `specification.page.ts`, sous le titre. Ajuster les specs des pages.

**Checkpoint** : US1 démontrable seule.

## Phase 4: User Story 2 — La feature donnée d'office (P1)

**Goal**: la feature part avec la rédaction et la conversation de la story.

**Independent Test**: quickstart 4, 5 et 8.

- [X] T016 [US2] Port `StoryFeatures.forStory(session, room)` (`BM/application/feature/`) :
  feature transmissible seulement ; texte par `ReadFeaturePage` ; provenance (titre, adresse,
  version, date, niveau FEATURE du projet, `verified`) ; texte complet pour l'exploration. Tests
  d'abord, `StoryFeaturesTest`.
- [X] T017 [US2] `SelectKnowledge.select` : entrée feature juste après la fiche et les rôles, avant
  les documents désignés, dans `KnowledgeBudget.feature()`, comptée dans `left(...)` ; sa
  référence (`pageRef` sans ancre) dans `designated` (pas de doublon, FR-016). Tests d'abord dans
  `SelectKnowledgeTest` :
  - présente en tête des documents ;
  - toujours là avec un budget serré (SC-003) ;
  - pas de doublon quand la page est aussi indexée ;
  - absente en AMBIGUOUS, EXCLUDED et UNREADABLE.
- [X] T018 [US2] Provenance : la feature part avec `source="feature"` et `fiabilite` du niveau
  FEATURE. Vérifier le rendu des balises de source (`infrastructure/llm`, contrat des balises 016)
  et ajouter `feature` à la liste des sources connues. Test sur le rendu du message utilisateur.
- [X] T019 [US2] Page coupée en rédaction : demande d'exploration `FOUND` sur le texte complet
  (selon T001). Test dans `SelectKnowledgeTest` ou `ExploringKnowledgeTest`.
- [X] T020 [US2] `Converse` :
  - feature de la story de la question (écran STORY/VERSION, sinon story de la conversation),
    sauf `withdrawn` ;
  - sources dans l'ordre écran, feature, spécification discutée, documents désignés (R9) ;
  - part `feature()` du budget de conversation ;
  - page coupée signalée et explorable (selon T001).

  Tests d'abord, `ConverseFeatureTest` : sur version, story sans écran, retrait du contexte,
  conversation libre.
- [X] T021 [US2] `ConversationResource.MessageInput.withoutContext` (422 avec `context`) et trace
  `withdrawn` ; `ResolveScreenContext.label` ajoute « · feature : <titre> » pour STORY et VERSION
  quand la feature est transmissible. Tests : `ResolveScreenContextTest`,
  `ConversationResourceIT`.
- [X] T022 [US2] Consigne `BR/prompts/converse-agent.txt` : une phrase sur la source
  `source="feature"` (description métier de la feature dont la story fait partie, référence pour
  la story, à citer). Faire de même dans les consignes de rédaction qui énumèrent les sources si
  elles en ont une liste (vérifier `prompts/`).
- [X] T023 [P] [US2] Front, panneau de l'agent : « Retirer » envoie `withoutContext: true` (au lieu
  de `context: null`) ; la trace `withdrawn` est affichée « sans contexte ». Specs
  `agent-panel.component.spec.ts` et `conversation-thread`.
- [X] T024 [US2] Évaluation : un cas « réponse seulement dans la feature » dans
  `backend/src/test/resources/eval/discussion/cases.json` (ou la suite de conversation), avec une
  page de feature dans le monde de l'évaluation, branché dans le lanceur (comme `screen` en 028).
  Mettre à jour `DiscussionRunsTest`.

**Checkpoint** : US1 et US2 donnent la valeur attendue.

## Phase 5: User Story 3 — Corriger ou écarter (P2)

**Goal**: choisir une autre page, écarter, revenir à l'automatique.

**Independent Test**: quickstart 3 et 6.

- [X] T025 [US3] Tests d'abord, `ChooseStoryFeatureTest` :
  - choix par adresse : résolution, et refus `OTHER_HOST`, `NOT_A_PAGE`, `ACCESS_DENIED`,
    `UNREACHABLE` en 422 avec le texte de la 016 ;
  - choix par identifiant ;
  - écarter ;
  - revenir à l'automatique (nouvelle résolution) ;
  - Confluence non configuré (409).
- [X] T026 [US3] `ChooseStoryFeature` (`BM/application/feature/`) et
  `PUT /api/sessions/{id}/feature` (corps exclusifs, 422 sinon). IT dans `StoryFeatureResourceIT`.
- [X] T027 [US3] Front `F/features/story-feature/choose-feature.dialog.ts` (CDK Dialog,
  `cdkTrapFocus`) : adresse, candidates, recherche par les suggestions de mentions filtrées sur
  Confluence, erreurs sous le champ. Menu du composant : changer, écarter, revenir à
  l'automatique ; candidates d'AMBIGUOUS en un clic. Tests d'abord.

## Phase 6: User Story 4 — Tenue à jour (P2)

**Goal**: page à jour, Epic suivi, hors ligne.

**Independent Test**: quickstart 7.

- [X] T028 [US4] `ResolveStoryFeature` à la réouverture : Epic changé → nouvelle feature en AUTO,
  inchangée en CHOSEN ou EXCLUDED ; page CHOSEN redevenue lisible → CHOSEN. Tests.
- [X] T029 [US4] Vue « non vérifiée » : `page.verified=false` dans la vue REST quand la dernière
  vérification a échoué ; la provenance transmise porte la date de la version gardée. Le
  composant affiche « (non vérifiée : Confluence injoignable) ». Tests backend et front.
- [X] T030 [US4] IT `StoryFeatureFreshnessIT` (WireMock) :
  - version 7 puis 8 : le texte transmis est celui de la version 8 ;
  - Confluence en 500 : le cache sert ;
  - 404 : UNREADABLE, rien n'est transmis.

## Phase 7: Polish & Cross-Cutting

- [X] T031 [P] ArchUnit : `application/feature` ne dépend ni de `application/agent` ni de `mcp` ;
  les outils MCP sont inchangés (R11). `HexagonalArchitectureTest`.
- [X] T032 E2E `E/us29-feature-contexte.spec.ts` (quickstart 1 à 7) avec les bouchons WireMock
  (champ « Epic Link », Epic d'un autre projet, liens distants, page Confluence en deux versions)
  et les fixtures `e2e/fixtures/llm/29-*.json` (question « E2E-FEATURE »). axe sans violation sur
  la story et dans la boîte de choix.
- [X] T033 Adapter les E2E existants qui comparent des sources transmises ou la ligne
  « L'agent voit » (us28, us11, us14), ainsi que les fixtures dont `userContains` dépend de
  l'ordre des sources.
- [X] T034 [P] Docs :
  - README : « La feature de la story » ;
  - CONTRIBUTING : feature d'une story, Epic Link ;
  - contrats 016 (sorte `feature`) et 028 (`withoutContext`) ;
  - CLAUDE.md : feature en cours 029.
- [X] T035 Gates : `rm -rf backend/target/jacoco.exec backend/target/test-data`, `./mvnw -B verify
  -DskipDependencyCheck` (JaCoCo, ArchUnit, SpotBugs, PMD, front), puis les E2E sur le jar.
- [X] T036 Relever les écarts à l'implémentation en fin de ce fichier.
- [X] T037 Évaluation LLM (`./mvnw -pl backend test -Peval`) **avec l'accord du mainteneur**, puis
  `ci/check-eval.sh` et commit de `last-run.json`.

## Dependencies & Execution Order

- **Setup** (T001, T002) avant tout.
- **Foundational** (T003 à T009) : T003, T004, T005 et T008 sont parallèles ; T006 vient avant
  T007 et T009.
- **US1** (T010 à T015) : après Foundational ; c'est le MVP.
- **US2** (T016 à T024) : après T011, car `StoryFeatures` lit la feature résolue.
- **US3** (T025 à T027) : après US1 ; elle peut suivre US2 en parallèle.
- **US4** (T028 à T030) : après US1 et T016.
- **Polish** : à la fin. T037 en dernier.

## Parallel Example

```text
T003 domaine feature  |  T004 fiabilité et budget  |  T005 trace withdrawn  |  T008 persistance
T013 api front        |  T023 panneau sans contexte
```

## Implementation Strategy

1. **MVP** : US1, la feature retrouvée et visible, sans transmission. C'est déjà utile pour
   vérifier les liens.
2. **US2** : la valeur principale, la feature donnée d'office.
3. **US3, puis US4** : corrections et fraîcheur.
4. **Gates**, puis l'évaluation avec l'accord du mainteneur.

## Écarts relevés à l'implémentation

- **T001** : la rédaction accepte un texte hors index (la demande d'exploration porte le texte
  entier). L'outil d'exploration de la conversation passe par l'index : il retombe sur la page de
  feature gardée (`StoryFeatureKnowledge.whole`), seulement pour une page lue comme feature.
- **Port Jira** : un port à part, `EpicLookup` (`epicKeyOf`, `epic`, `remoteLinks`), implémenté par
  `JiraRestClient`, au lieu d'étendre `IssueTracker` : les doubles de test existants ne changent pas.
- **Nom** : `StoryFeatureKnowledge` au lieu de `FeatureKnowledge`, déjà pris par la passerelle MCP
  (`application/agent`).
- **Choix d'une page** (T027) : formulaire dans la région de la feature (adresse, candidates en
  boutons), pas de boîte de dialogue ni de recherche parmi les pages du projet ; les suggestions de
  mentions ne donnent pas l'adresse d'une page.
- **Route** : `GET/PUT /api/sessions/{id}/feature` vérifient l'existence de la story, pas son
  appartenance au projet courant (comme les autres routes de session).
- **Fraîcheur** (T030) : couverte par `ReadFeaturePageTest` et `ResolveStoryFeatureTest` (horloge
  simulée) plutôt que par un IT WireMock à part ; l'E2E us29 lit la page par Confluence simulé.
- **Doublon en conversation** : un extrait de la même page trouvé par la recherche de l'agent n'est
  pas écarté (seule la sélection de la rédaction l'écarte, FR-016) ; il porte alors la même
  référence avec une ancre.
- **Réglages** : la ligne de fiabilité « Feature » s'affiche toujours dans les réglages du projet.
- **Consigne** : la phrase sur la source `feature` est dans la compétence partagée
  `skills/fiabilite-sources.md` (toutes les opérations qui rédigent) et dans `converse-agent.txt`.
