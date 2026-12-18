# Implementation Plan: Statuts reliés à Jira

**Branch**: `feature/036-statuts-jira` | **Date**: 2026-12-18 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/033-statuts-jira/spec.md`

## Summary

Jira devient la référence du statut d'une story liée ; Brouillon est réservé au travail local.

- **Lecture** : le statut local d'une story liée est le reflet réconcilié du statut de son ticket,
  traduit par un réglage par projet (`StatusMapping`) ou par la catégorie Jira. Réconciliation à
  chaque synchronisation Jira (depuis l'index), à l'ouverture de la story et dans `get_feature`
  (relecture directe), à la création et à l'import (R1, R2, R5).
- **Écriture** : un changement par l'utilisateur, un agent ou les tâches passe par un port neutre
  `StoryTracker` qui fait la transition Jira ; le statut enregistré est celui relu après la
  transition. Un refus ne change rien (R3, R4).
- **Brouillon** : jamais pour une story liée ; seul statut d'une story non liée d'un projet relié à
  Jira, qui propose de créer son ticket (R6). Projets sans Jira : inchangés.

## Technical Context

**Language/Version** : Java 25 (Quarkus 4), TypeScript (Angular 22)

**Primary Dependencies** : existantes (`IssueTracker`, `TaskJira`, Angular Material)

**Storage** : SQLite, migration V43 (`project_status_mapping`, `story_tracker_status`)

**Testing** : JUnit 5 et AssertJ, IT WireMock sous Maven, ArchUnit, Vitest, Playwright (`us33`)

**Target Platform** : outil local, navigateur

**Project Type** : application web locale (backend et frontend)

**Performance Goals** : aucune lecture de liste n'appelle Jira ; un appel Jira léger par ouverture de
story (statut du ticket), non bloquant pour l'affichage.

**Constraints** :
- architecture hexagonale (ArchUnit) : le port dans `domain/port`, l'implémentation Jira dans
  `application/jira` (elle s'appuie sur `JiraAccess`) ;
- transitions : jamais d'annulation, au plus un détour (015, 023) ;
- RGAA et axe ;
- aucune consigne LLM modifiée : pas d'évaluation à relancer (R8).

**Scale/Scope** :
- backend : 2 objets de domaine, 3 ports, 4 classes nouvelles (`StoryStatuses`,
  `ReconcileStoryStatuses`, `ManageStatusMapping`, `JiraStoryTracker`) et 7 modifiées
  (`ChangeStatus`, `AgentChangeStatus`, `TaskSync`, `GetFeature`, `ForgetDeletedTickets`,
  `CreateJiraTicket`, `ImportJiraIssue`), 2 ressources ;
- front : sélecteur, deux pages, une rubrique de réglage ;
- E2E : `us33`.

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | Un seul statut qui fait foi, le statut Jira visible à côté ; refus expliqués (transition manquante, Jira injoignable) avec l'action possible ; Brouillon dit ce qu'il faut faire pour avancer. ✅ |
| II. Scénarios structurés | Ni la rédaction ni la structure d'une spécification ne changent. ✅ |
| III. Test-First | Domaine (`StatusMapping`) et transitions (`JiraStoryTracker`) testés avant le code ; chaque cas d'usage modifié a son test qui échoue d'abord. ✅ |
| IV. E2E et évaluation | E2E `us33` avec axe ; pas de consigne LLM modifiée, pas d'évaluation. ✅ |
| V. Sécurité | Aucune donnée sensible nouvelle ; écritures Jira seulement sur action de l'utilisateur, d'un agent autorisé ou des tâches ; consentement Jira respecté. ✅ |

Aucun amendement requis. Le contrôle reste valable après la conception (Phase 1).

## Project Structure

### Documentation (this feature)

```text
specs/033-statuts-jira/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/api.md
├── contracts/ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/resources/db/migration/V43__status_mapping.sql
backend/src/main/java/fr/kawamind/
├── domain/session/StatusMapping.java, TrackerStatus.java, ImplementationStatus.java (TRACKER)
├── domain/port/StatusMappingRepository.java, TrackerStatusRepository.java, StoryTracker.java
├── domain/error/ErrorCode.java (TICKET_REQUIRED)
├── application/jira/JiraStoryTracker.java
├── application/session/StoryStatuses.java, ReconcileStoryStatuses.java, ManageStatusMapping.java,
│   ChangeStatus.java
├── application/agent/AgentChangeStatus.java, GetFeature.java
├── application/task/TaskSync.java, ForgetDeletedTickets.java
├── application/jira/CreateJiraTicket.java, ImportJiraIssue.java
├── application/knowledge/SynchronizeKnowledge.java (crochet statuses)
├── infrastructure/persistence/session/SqliteStatusMappingRepository.java, SqliteTrackerStatusRepository.java
├── infrastructure/web/SessionResource.java (refresh, vue), StatusMappingResource.java, SessionViews.java
├── infrastructure/config/UseCaseProducer.java
└── mcp/Tools.java (descriptions)
frontend/src/app/
├── shared/ui/implementation-status.component.ts (+ spec)
├── core/sessions/sessions.model.ts, sessions.api.ts ; core/projects/status-mapping.api.ts
├── features/specification/specification.page.ts ; features/questionnaire/questionnaire.page.ts
└── features/project-settings/status-mapping.component.ts (+ spec), project-settings.page.ts
e2e/tests/us33-statuts-jira.spec.ts
```

**Structure Decision** : la logique de statut d'une story liée est rassemblée dans `StoryStatuses`
(changement) et `ReconcileStoryStatuses` (lecture), appelés par les cas d'usage existants, pour que
l'utilisateur, les agents et les tâches suivent les mêmes règles.

## Risques

1. **Tests existants qui supposent un statut local libre pour une story liée** (032, 015, 023, E2E
   us11, us15, us32). Mitigation : les adapter quand la spec l'impose (Brouillon d'une story liée) et
   le noter dans les écarts de `tasks.md` ; WireMock fournit statut et transitions.
2. **Recul d'une story dans Jira par les tâches** : interdit (R4) ; les tâches n'avancent que vers
   l'avant.
3. **Jira lent à l'ouverture** : la relecture est asynchrone côté page et bornée par le délai du
   client Jira ; la page s'affiche avec la valeur réconciliée.

## Complexity Tracking

Aucune violation.
