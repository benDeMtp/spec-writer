# Implementation Plan: Stories du sprint en cours

**Branch**: `feature/034-sprint-en-cours` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/031-sprint-en-cours/spec.md`

## Summary

- **Lecture des sprints (FR-001, FR-002)** :
  - L'outil lit les sprints actifs du projet par l'API Agile de Jira Software : tableaux Scrum,
    sprints actifs, clés des tickets de chaque sprint (R1).
  - La lecture est une étape de la synchronisation Jira existante, en mode complet comme en mode
    incrémental, y compris la synchronisation automatique (R2).
  - Chaque lecture réussie remplace l'état local (tables V42). Une erreur garde l'état connu et
    produit une erreur de synchronisation non bloquante `SPRINTS_UNREADABLE` (R3, R4).
- **Accueil (US1)** :
  - `GET /api/projects/{id}/sprint` sert la rubrique « Sprint en cours ».
  - Il donne les tickets du premier niveau dans le périmètre (R5), avec l'étape et l'action
    suivante de leur story (`StoryProgress`, 027) ou « Importer », triés par rang (R6).
- **Page Stories (US2)** :
  - Les stories (`GET /api/sessions`) et la vue Jira (`jira-issues`) portent le champ `sprint`.
  - La vue Jira gagne le filtre `sprint=true`. Côté front, une case « Sprint en cours » s'ajoute
    dans les deux onglets, avec un badge de sprint sur les lignes (R7).
- **Agent et MCP (FR-008)** : le sprint s'ajoute à `get_feature` et au contexte d'écran. Les
  consignes LLM ne changent pas (R8).
- **Agent conversationnel (US3, FR-010)** : un outil `current_sprint` rend le sprint en cours en
  sources citables (R10). La consigne `converse-agent` change : l'évaluation LLM est relancée.

## Technical Context

**Language/Version** : Java 25 (Quarkus 4.0.1), TypeScript (Angular 22)

**Primary Dependencies** : REST Client Jira existant (nouvelle interface `JiraAgileApi` sur
`/rest/agile/1.0`), Hibernate ORM (SQLite), Flyway, Angular signals

**Storage** : SQLite, migration V42 avec trois tables : `project_sprint`, `ticket_sprint` et
`project_sprint_read` (data-model.md).

**Testing** : JUnit 5, AssertJ, `@QuarkusTest` avec WireMock pour Jira, Vitest, Playwright
(E2E `us31`)

**Target Platform** : outil local, navigateur

**Project Type** : application web locale (backend et frontend)

**Performance Goals** :
- L'accueil ne fait aucune lecture de Jira (SC-004).
- L'étape « sprints » ajoute environ 1 + T + S×P appels à chaque synchronisation :
  - T tableaux Scrum ;
  - S sprints actifs ;
  - P pages de clés, avec `maxResults` à 100.

**Constraints** :
- architecture hexagonale vérifiée par ArchUnit ;
- `JiraThrottle` et `RateLimitHandler` appliqués aux nouveaux appels ;
- bundle initial ≤ 500 ko ;
- RGAA et axe ;
- une seule consigne LLM modifiée (`converse-agent`, US3) : évaluation relancée.

**Scale/Scope** :
- **Backend** :
  - domaine `sprint` : `Sprint`, `SprintSnapshot`, `SprintOutcome`, `SprintRank` ;
  - ports `SprintReader` et `ProjectSprints` ;
  - étape de `SynchronizeKnowledge` ;
  - cas d'usage `CurrentSprint` ;
  - `SqliteListedIssues` : champ et filtre `sprint` ;
  - `SessionViews` : champ `sprint` ;
  - nouvelle ressource `SprintResource` ;
  - `GetFeature` et `ResolveScreenContext`.
- **Front** :
  - `core/sprint/sprint.api.ts` ;
  - rubrique de l'accueil ;
  - filtre et badge de `stories-list.page` et de la vue des tickets ;
  - composant `sw-sprint-badge`.
- **Tests** :
  - unitaires, IT avec WireMock et Vitest ;
  - un E2E (`us31`).

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | L'accueil dit quoi faire pour chaque ticket du sprint, en un clic. L'absence de sprint est expliquée sans erreur : on sait pourquoi et quoi faire. ✅ |
| II. Scénarios structurés et traçables | Ni la rédaction ni la structure des spécifications ne changent. ✅ |
| III. Test-First | Chaque élément est testé avant son code : lecture Agile (WireMock), remplacement de l'état, erreur non bloquante, rangs, filtre, vues et composants. ✅ |
| IV. E2E et évaluation | Un nouvel E2E, `us31`, avec axe. US3 change la consigne `converse-agent` et ajoute un outil dans `infrastructure/llm` : deux cas d'évaluation sur le sprint, fixture de rejeu de l'E2E, évaluation réelle relancée avec l'accord du mainteneur. ✅ |
| V. Sécurité | Même jeton et mêmes droits Jira que la lecture des tickets. Seuls des clés, des noms et des dates de sprint sont stockés en local. Aucun texte utilisateur ne va vers Jira, et la JQL est construite par le code à partir de la clé de projet validée (`JqlBuilder`). ✅ |

Aucun amendement n'est requis.

## Project Structure

### Documentation (this feature)

```text
specs/031-sprint-en-cours/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/rest-api.md
├── contracts/ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/resources/db/migration/V42__sprints.sql
backend/src/main/java/fr/kawamind/
├── domain/sprint/Sprint, SprintSnapshot, SprintOutcome, SprintRank
├── domain/port/SprintReader, ProjectSprints
├── domain/jira/ListedIssue (sprint), IssueFilters (sprint)
├── application/knowledge/SynchronizeKnowledge (étape sprints)
├── application/sprint/CurrentSprint (nouveau)
├── application/agent/GetFeature, application/conversation/ResolveScreenContext
├── infrastructure/jira/JiraAgileApi (nouveau), JiraRestClient (SprintReader)
├── infrastructure/persistence/sprint/SqliteProjectSprints (nouveau)
├── infrastructure/knowledge/SqliteListedIssues (jointure ticket_sprint)
├── infrastructure/web/SprintResource (nouveau), SessionViews, JiraIssuesResource (filtre)
└── infrastructure/config/UseCaseProducer

frontend/src/app/
├── core/sprint/sprint.api.ts, sprint.model.ts (nouveaux)
├── core/jira/jira.api.ts (filtre sprint), core/sessions/sessions.model.ts (sprint)
├── shared/ui/sprint-badge.component.ts (nouveau)
├── features/home/home.page.ts (rubrique)
└── features/stories/stories-list.page.ts et vue des tickets (filtre, badge)

e2e/tests/us31-sprint-en-cours.spec.ts
```

**Structure Decision** : un sous-domaine `sprint` est créé, car le sprint est une notion
d'organisation du travail, distincte du ticket. Le lien avec les tickets se fait par la clé, comme
pour les labels (024).

## Risques

1. **API Agile absente ou restreinte** : Jira sans Software, ou jeton sans accès aux tableaux.
   Mitigation : le 404 donne `NO_AGILE` et le 403 donne `NO_BOARD`, chacun avec un message clair.
   Le reste de l'outil n'est pas touché.
2. **Tableau multi-projets** : le filtre `jql=project=KEY` sur les tickets du sprint garde seulement
   ceux du projet.
3. **Ticket dans deux sprints actifs** (deux tableaux) : le badge prend le sprint qui finit le plus
   tôt, et l'accueil liste le ticket dans chaque groupe.
4. **Proxy et TLS** : les nouveaux appels passent par le même client et la même configuration que
   les appels Jira existants (`JiraTlsConfigurer`, `ProxySettings`).

## Complexity Tracking

Aucune violation.
