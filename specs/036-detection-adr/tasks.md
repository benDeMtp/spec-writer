# Tasks: Détection complète des ADR du projet

**Input**: Design documents from `specs/036-detection-adr/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/rest-api.md,
contracts/ui.md, quickstart.md

**Tests**: TDD obligatoire (constitution III) : chaque test est écrit et vu en échec avant le code
qu'il couvre.

Chemins Java relatifs à `backend/src/main/java/fr/kawamind/` (code) et
`backend/src/test/java/fr/kawamind/` (tests).

## Phase 1: Setup

Aucune migration ni dépendance (plan.md, Storage).

## Phase 2: Foundational (bloquant)

- [ ] T001 [P] Test `infrastructure/docs/AdrParserTest.java` (nouveau) : `isAdr` avec
  `AdrParser.Page(ref, title, headings, text, menus)` ; règles actuelles inchangées (titre `ADR-12`,
  « Architecture Decision Record », `adr-3.html`, `adr/0002-x.html`) ; `.md`, `.markdown` et `.adoc`
  acceptés par `FILE` et `NUMBERED` ; `index`, `readme`, `sommaire`, `template`, `0000-…` jamais ADR
- [ ] T002 Étendre `infrastructure/docs/AdrParser.java` : record `Page`, extensions `md|markdown|adoc`,
  exclusion des index et modèles (research.md R1, R4) ; adapter les appels de `Sections.java`

**Checkpoint** : `AdrParserTest`, `AntoraReaderTest`, `LocalDocumentFolderTest` verts.

## Phase 3: User Story 1 — ADR reconnu à sa forme (P1) 🎯 MVP

**Goal** : une page construite comme un ADR est listée, où qu'elle soit rangée.

**Independent Test** : quickstart 1 et 2.

- [ ] T003 [P] [US1] Tests de forme dans `infrastructure/docs/AdrParserTest.java` : Décision + Contexte
  + Statut → ADR ; Décision + Conséquences + ligne « Statut : Accepté » → ADR ; Décision seule → non ;
  Décision + Contexte seulement → non ; même cas sous un menu « Architecture decision record » ou
  « Décisions » → ADR ; variantes « Décision retenue », « Context », « Consequences and risks »,
  « Statut de la décision » ; FAQ avec rubrique « Décisions » et texte « décision » → non (FR-001,
  FR-002, FR-004)
- [ ] T004 [US1] Implémenter la forme dans `infrastructure/docs/AdrParser.java` (titres repliés, début
  de titre, marqueurs, seuil 2 ou 1 sous menu d'ADR, `menuOfAdrs`)
- [ ] T005 [P] [US1] Tests `infrastructure/docs/AntoraReaderTest.java` : `AntoraReader.page` lit les
  menus parents (`li.nav-item` ancêtres de l'entrée `is-current-page`, ou du lien vers le fichier ;
  sinon `nav.breadcrumbs`) ; une page « Choix du mode de persistance » sous « Conception » construite
  comme un ADR → un élément `ADR` avec statut Accepté ; sous « Architecture decision record » avec
  Décision et Statut → ADR ; page ordinaire avec « Décision » → sections de documentation
- [ ] T006 [US1] `infrastructure/docs/AntoraReader.java` et `Sections.java` : menus lus dans `page()`
  et passés à `Sections.of` ; titres de rubriques (h2) passés à `isAdr`
- [ ] T007 [P] [US1] Tests `infrastructure/docs/SectionsTest.java` (nouveau) : `Sections.ofText`
  reconnaît la forme d'après les titres `#`..`###` et `=`..`===` (AsciiDoc) ; un document Word
  construit comme un ADR (dossier de documents) devient un ADR
- [ ] T008 [US1] `infrastructure/docs/Sections.java` : titres AsciiDoc `^={1,3} ` dans `HEADING_LINE` ;
  titres de rubriques passés à `isAdr`

**Checkpoint** : US1 testable seule (page des ADR et compteurs inchangés par ailleurs).

## Phase 4: User Story 2 — ADR des racines de sources (P2)

**Goal** : les ADR versionnés dans le code sont indexés, avec leur statut et leur origine.

**Independent Test** : quickstart 3, 4 et 6.

- [ ] T009 [P] [US2] Port `domain/port/SourceAdrReader.java` : `Result read(SourceRoot root,
  SourceTree.Limits limits, BooleanSupplier cancelled)` ; `Result(List<DocumentationReader.Page>
  pages, List<Skipped> skipped, SourceTree.RootProblem problem)` ; `Skipped(String path, Reason
  reason)` avec `Reason {TOO_LARGE, BINARY, UNREADABLE}` ; ref `src:<rootId>/<chemin relatif>`
  (data-model.md) ; javadoc de `domain/sources/SourceRoot.java` : seuls les ADR sont indexés
- [ ] T010 [P] [US2] Test `infrastructure/sources/LocalSourceAdrsTest.java` (nouveau, dossier
  temporaire) : `docs/adr/0003-choix-du-cache.md` → page ADR titrée « Choix du cache », statut lu ;
  `doc/adr`, `adrs`, `decisions`, `docs/architecture/decisions`, `.adoc` ; `README.md`, `index.md`,
  `template.md` non ADR (pas de page) ; `src/Main.java` et `docs/guide.md` jamais lus ;
  `docs/adr/secret-0004.md` jamais lu (`SourceExclusions.sensitive`) ; dossier exclu par motif ou
  `.gitignore` ; lien symbolique non suivi ; fichier > `maxFileBytes` → `Skipped TOO_LARGE` ; binaire
  → `BINARY` ; racine absente → `problem NOT_FOUND`
- [ ] T011 [US2] `infrastructure/sources/LocalSourceAdrs.java` (nouveau) : parcours par
  `LocalSourceTree.Walk` (rendu réutilisable si besoin), filtre des dossiers d'ADR (segment `adr`,
  `adrs`, `decisions`, ou `architecture/decisions`), extensions `.md`, `.markdown`, `.adoc`, lecture
  par `SourceSearch.read`, titre = premier `#`/`=` sinon nom de fichier, `Sections.ofText` ; produit
  dans `infrastructure/docs/DocumentationReaderProducer.java`
- [ ] T012 [P] [US2] Tests `application/knowledge/IndexationScopeTest.java` : identifiant `SOURCES`
  accepté seulement si le projet a une racine ; `all()` inclut les sources
- [ ] T013 [US2] `application/knowledge/IndexationScope.java` (booléen `sources`),
  `IndexableSource.java` (`Kind.SOURCES`, id `SOURCES`, libellé « Sources du code (ADR) »),
  `IndexationProgress.java` (`Step.SOURCES`)
- [ ] T014 [P] [US2] Tests `application/knowledge/SynchronizeKnowledgeTest.java` (faux
  `SourceAdrReader` et `InMemorySourceRoots`) : étape `SOURCES` sauvegarde les ADR `src:` ; un ADR
  inchangé n'est pas réécrit ; un fichier disparu est retiré ; une racine illisible garde ses ADR et
  donne une erreur `SOURCE` ; une racine retirée du projet voit ses ADR supprimés ; fichiers ignorés en
  `WARNING` ; réindexation ciblée `SOURCES` ne relit ni Jira ni la documentation ; projet sans racine :
  rien ne change ; bilan 017 sous la clé `SOURCES`
- [ ] T015 [US2] `application/knowledge/SynchronizeKnowledge.java` : étape `sources(...)` après la
  documentation, `retainUnder(projectId, "src:<rootId>/", keep)` par racine lue, `sources(projectId)`
  et `scope(...)` ; câblage dans `infrastructure/config/UseCaseProducer.java` (`SourceRootRepository`,
  `SourceAdrReader`, `SourceTree.Limits`)
- [ ] T016 [P] [US2] Tests `application/knowledge/ProvenanceResolverTest.java` et `ListAdrsTest.java` :
  ADR `src:` → sorte `ARCHITECTURE` ; `AdrSummary.origin` `SOURCES`, `location`
  « <libellé de la racine>/<chemin> », `url` nul (research.md R6, R8)
- [ ] T017 [US2] `application/knowledge/ProvenanceResolver.java`, `ListAdrs.java`, `AdrList.java`
  (`origin`, `location`, `alsoIn`)
- [ ] T018 [P] [US2] Test `infrastructure/web/KnowledgeResourceIT.java` : une racine de sources avec
  `docs/adr/0003-choix-du-cache.md` ; `GET /knowledge` compte l'ADR et propose la source `SOURCES` ;
  `GET /knowledge/adrs` le liste avec `origin`, `location` (contracts/rest-api.md)
- [ ] T019 [P] [US2] Front : tests puis code de `features/project-knowledge/adrs.page.ts` (« Sources du
  code : … », « Aussi dans les sources : … ») et `core/projects/projects.model.ts` (`origin`,
  `location`, `alsoIn`) (contracts/ui.md)

**Checkpoint** : US2 testable seule sur une racine de sources.

## Phase 5: User Story 3 — Doublons réunis (P3)

**Goal** : un même ADR de la documentation et des sources n'apparaît qu'une fois.

**Independent Test** : quickstart 5.

- [ ] T020 [P] [US3] Test `domain/knowledge/AdrTwinsTest.java` (nouveau) : même numéro et même titre
  normalisé (« ADR-3 Choix du cache » / « Choix du cache ») → jumeaux, la documentation gardée, la
  source en autre emplacement ; même numéro, titres différents → deux ; sans numéro, même titre →
  jumeaux ; deux ADR de la documentation identiques → non réunis (même origine)
- [ ] T021 [US3] `domain/knowledge/AdrTwins.java` (research.md R7)
- [ ] T022 [P] [US3] Tests `ListAdrsTest.java` (`alsoIn`, `byStatus` sans le jumeau),
  `KnowledgeQueriesTest.java` (compteur `adrs` sans jumeau), `SelectKnowledgeTest.java` (le jumeau des
  sources n'est pas transmis en plus de la documentation)
- [ ] T023 [US3] Appliquer `AdrTwins` dans `application/knowledge/ListAdrs.java`,
  `KnowledgeQueries.java` et `SelectKnowledge.java`

**Checkpoint** : US1 à US3 vertes.

## Phase 6: Polish & Cross-Cutting

- [ ] T024 [P] E2E `e2e/tests/us36-detection-adr.spec.ts` : fixtures `e2e/fixtures/jira/__files/antora-adr/`
  (sitemap, page « Choix du mode de persistance » sous « Conception », FAQ, « ADR-3 Choix du cache »)
  et mapping WireMock ; racine `e2e/fixtures/sources/adr-demo/docs/adr/{0003-choix-du-cache.md,
  README.md, template.md}` ; page des ADR (forme, sources, réunion), compteur, réindexation
  « Sources du code (ADR) », axe
- [ ] T025 [P] Documentation : `README.md` (connaissance du projet, ADR), `CLAUDE.md` (feature en cours)
- [ ] T026 Gates : `rm backend/target/jacoco.exec`, `./mvnw -B verify -DskipDependencyCheck`, puis
  `npm --prefix e2e test` sur le jar construit

## Dependencies & Execution Order

- Phase 2 bloque tout. US1 ne dépend que de la phase 2. US2 dépend de la phase 2 (extensions `.md`,
  `.adoc`, index et modèles). US3 dépend d'US2 (origine des sources) ; ses tests unitaires de
  `AdrTwins` peuvent être écrits plus tôt.
- Dans chaque story : tests (vus en échec) → code → IT.

## Parallel Example

- US1 : T003, T005, T007 en parallèle (fichiers de test différents), puis T004, T006, T008.
- US2 : T009, T010, T012, T016 en parallèle, puis T011, T013, T015, T017, puis T018 et T019.
- US3 : T020 et T022 en parallèle, puis T021 et T023.

## Implementation Strategy

1. MVP : phase 2 puis US1 (forme et menu) ; vérifier sur le jeu d'essai de l'issue.
2. US2 : nouvelle source « Sources du code ».
3. US3 : réunion des doublons.
4. Polish : E2E, docs, gates ; une PR pour l'issue #46.

## Écarts

(à remplir pendant l'implémentation)
