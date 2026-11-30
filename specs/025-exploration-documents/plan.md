# Implementation Plan: Exploration des documents par des sous-agents

**Branch**: `feature/028-exploration-documents` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/025-exploration-documents/spec.md`

## Summary

**Exploration déléguée (US1, US2)**
- `SelectKnowledge` garde ses règles. Chaque document qu'il coupe ou écarte faute de place
  devient une demande d'exploration (R1).
- `ExploreKnowledge` traite ces demandes dans les opérations qui rédigent : génération,
  modification, révision 011 et 021, import Jira.
  - Il cherche d'abord l'exploration dans le cache (R8). Sinon, il lance une exploration par
    document, en parallèle sur des threads virtuels (R5).
  - L'exploration envoie le document découpé en sections numérotées (R2) à l'opération
    `explore-document` (R6, R7). Elle reçoit des passages et le numéro de leur section.
  - `PassageCheck` vérifie chaque passage contre la source (R3) : le hub ne reçoit que du texte
    pris dans la source.
- L'agent de la conversation gagne l'outil `explore_document` (R9).
- La version enregistre ses explorations, et la page de la spécification les affiche dans
  l'encart « Documents lus par extraction ciblée » (R10).

**Modèle d'exploration (US3)**
- Un réglage `copilot_settings.exploration_model` choisit le modèle. `ExplorationModel.resolve()`
  n'accepte qu'un modèle disponible et qualifié ; sinon, il se replie sur le modèle de la
  génération, en donnant le motif (R11).
- Le modèle est passé appel par appel (`ChatRequestParameters.modelName`, déjà respecté par
  `CopilotSdkChatModel`).

**Qualification (US4, US5)**
- Les qualifications du mainteneur sont livrées dans `exploration/qualifications.json`, et les
  qualifications locales sont dans `model_qualification` (R12).
- L'empreinte `ExplorationFingerprint` (consigne, schéma, seuils) rend « à requalifier » les
  qualifications faites avant un changement.
- L'évaluation du mainteneur, `ExplorationQualificationEval` avec `ci/qualify-exploration.sh`,
  tourne sur le vrai Copilot, hors CI (R13).
- La qualification locale utilise un corpus synthétique embarqué. Elle annonce son coût et attend
  une confirmation (R14).

## Technical Context

**Language/Version**: Java 25 (Quarkus 4.0.1), TypeScript (Angular 22).

**Primary Dependencies**: aucune nouvelle (quarkus-langchain4j 2.0.0.CR1, SDK Copilot déjà là).

**Storage**: SQLite, migration V37 :
- table `document_exploration` ;
- table `model_qualification` ;
- colonne `copilot_settings.exploration_model`.

**Testing**:
- unitaires :
  - `PassageCheckTest` (normalisation, ancre corrigée, écarté) ;
  - `DemandTest` (empreinte, focus par @) ;
  - `QualificationTest` (verdict, empreinte) ;
  - `ExploreKnowledgeTest` (cache, parallélisme, échec, plafond, morceaux) ;
  - `ExplorationModelTest` (replis) ;
  - `SelectKnowledgeTest` (demandes d'exploration) ;
  - `MentionQueriesTest` (`EXPLORED`) ;
  - `QualifyModelTest` ;
  - `AgentToolsTest` et `ConverseTest` (outil, étapes) ;
  - test d'injection (R7) ;
- IT :
  - `MigrationV37IT` ;
  - `SqliteExplorationCacheIT` (clé unique, purge à 200) ;
  - `ExplorationSettingsResourceIT` ;
  - rejeu `explore-document` dans `LangChainLlmClient` ;
- Vitest : encart de la version, réglage du modèle, qualification locale ;
- Playwright : `us25-exploration` (P1 à P4, P6 en rejeu, clavier, axe) ;
- évaluation : `ExplorationQualificationEval` (tag `eval`, mainteneur).

**Target Platform**: outil local, macOS, Linux, Windows.

**Project Type**: web application (backend + frontend).

**Performance Goals**:
- génération avec 4 documents à explorer : au plus le temps sans exploration plus 1,5 fois la plus
  longue exploration (SC-003) ;
- exploration retrouvée dans le cache : sans appel, en moins de 50 ms.

**Constraints**:
- **Mot pour mot** : aucun texte de modèle n'atteint le hub comme passage (R3).
- **Journal** : aucun contenu de document ni de passage, seulement des identifiants, des nombres
  et des motifs.
- **Accessibilité** : WCAG 2.1 AA.
- **Repli** : il n'empêche jamais une génération.
- **Évaluation** : l'empreinte de l'évaluation de la génération change. Le mainteneur relance
  `-Peval` avant la fusion.

**Scale/Scope**: au plus 11 documents explorés par génération (4 désignés, 5 joints, 2 trouvés),
4 en parallèle ; 200 explorations gardées par projet ; une dizaine de modèles par compte.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principe | Vérification | État |
|---|---|---|
| I. Expérience guidée | **Messages** : l'échec d'exploration, le repli et un modèle non qualifié sont expliqués en vocabulaire métier, avec la suite (« coupé à la fin d'une section », « le modèle de la génération est utilisé »). **Coût** : la qualification locale annonce le nombre de requêtes avant de lancer. **Accessibilité** : encart et réglage accessibles au clavier, libellés et annonces de progression (WCAG 2.1 AA). | OK |
| II. Traçabilité | **Sources** : chaque passage est cité à sa section, avec la provenance de la 016, et le hub ne reçoit que du texte de la source (R3). **Pas d'invention** : la consigne de génération traite un document exploré comme connu par ses seuls passages ; un manque devient un point ouvert. **Reproductibilité** : le cache rend une régénération à entrées identiques sans nouvel appel, et la structure reste identique. | OK |
| III. Test-First | Le domaine (`PassageCheck`, `Demand`, `Qualification`) et l'application (`ExploreKnowledge`, `ExplorationModel`, `QualifyModel`) sont testés en unitaire avant le code. Le LLM est derrière `LlmClient` et simulé. La couverture du cœur reste à 80 % ou plus. | OK |
| IV. E2E et qualité | **E2E** : `us25-exploration` couvre la génération avec exploration, le cache, l'échec, l'outil de l'agent et le réglage. **Évaluation** : la nouvelle consigne change l'empreinte de l'évaluation, que le mainteneur relance, et l'exploration a sa propre évaluation, avec ses seuils (R13). | OK, avec relance de l'évaluation par le mainteneur |
| V. Sécurité | **Injection** : les documents sont entre balises, distincts de la consigne, et l'injection est testée (R7). **Entrées bornées** : 40 passages de 3 000 caractères au plus, question de 3 à 500 caractères. **Données** : aucun contenu au journal. Les documents partent vers le même service, déjà accepté pour la rédaction ; la qualification locale n'envoie que le corpus synthétique. **Origine** : `Origin` vérifié sur PUT et POST. | OK |
| Complexité | Un service d'application, un port de cache, une opération LLM, un outil, deux tables. Les alternatives plus simples (décorateur, cache en mémoire, similarité) sont écartées en R1 et R8. | OK |

Re-check après la phase 1 : inchangé, OK.

## Project Structure

### Documentation (this feature)

```text
specs/025-exploration-documents/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── rest-api.md
│   └── llm-exploration.md
├── checklists/requirements.md
└── tasks.md            # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/resources/
├── db/migration/V37__document_exploration.sql
├── prompts/explore-document.txt
└── exploration/{qualifications.json, local-corpus/}
backend/src/main/java/fr/kawamind/
├── domain/exploration/{ExplorationRequest,Demand,Passage,PassageCheck,Exploration,
│                       Qualification,QualificationThresholds,ExplorationFingerprint}.java
├── domain/port/{ExplorationCache,QualificationStore}.java ; LlmClient (exploreDocument)
├── domain/knowledge/ProjectKnowledge.java          # toExplore, entrée explorée
├── application/knowledge/SelectKnowledge.java      # demandes d'exploration (R1)
├── application/knowledge/MentionQueries.java       # état EXPLORED
├── application/exploration/{ExploreKnowledge,ExplorationModel,ManageExplorationModel,QualifyModel}.java
├── application/specification/{GenerateSpecification,ProposeAiEdit}.java
├── application/conversation/{ProposeRevision,Converse}.java   # Converse.Tools.explore
├── application/jira/ImportJiraIssue.java
├── domain/port/TurnTools.java ; domain/conversation/SearchStep.java (genre d'étape)
├── infrastructure/llm/{LangChainLlmClient,UserMessages,LlmSchemas}.java
├── infrastructure/llm/ai/{ExplorationAi,AgentTools,LlmOutputs}.java
├── infrastructure/persistence/exploration/{SqliteExplorationCache,SqliteQualificationStore}.java
├── infrastructure/persistence/specification/SpecificationJpaRepository.java  # explorations
├── infrastructure/web/{SettingsResource,ExplorationQualificationResource,SessionViews}.java
└── infrastructure/config/UseCaseProducer.java
backend/src/test/java/fr/kawamind/eval/ExplorationQualificationEval.java
backend/src/test/resources/eval/exploration/
ci/qualify-exploration.sh ; ci/check-eval.sh
frontend/src/app/
├── features/specification/explorations.component.ts (+ spec)
├── features/settings/exploration-model.component.ts (+ spec)
├── features/conversation/conversation-thread.component.ts    # étape d'exploration
└── shared/ui/mention-status.component.ts                       # état EXPLORED
e2e/tests/us25-exploration.spec.ts ; e2e/fixtures/llm/*explore-document*.json ; fixture de document long
README.md ; CONTRIBUTING.md (capacité LLM : exploration)
```

**Structure Decision**: application web existante, architecture hexagonale.
- **Ce qui ne change pas** : la sélection reste dans `SelectKnowledge`.
- **Où vit l'exploration** : c'est une étape d'application distincte, appelée explicitement par
  les cas d'usage qui rédigent.
- **Où vit la vérification** : elle est dans le domaine (`PassageCheck`), pour que la règle « mot
  pour mot » ne dépende d'aucun adaptateur.

**Livraison** : trois incréments, chacun livrable :
1. US1 et US2, avec le repli et le cache ;
2. US3 et US4 ;
3. US5.

## Complexity Tracking

Aucune violation de la constitution à justifier.
