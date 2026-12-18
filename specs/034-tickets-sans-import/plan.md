# Implementation Plan: Tickets Jira servis aux agents sans import

**Branch**: `feature/037-tickets-sans-import` | **Date**: 2026-12-18 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/034-tickets-sans-import/spec.md`

## Summary

Un ticket Jira du périmètre se traite par un agent sans import préalable, et le sprint en cours
ordonne le travail.

- **Liste** : `list_features` ajoute aux stories les tickets de la vue Jira de l'index (premier
  niveau, label, non repris, non terminés) dont le statut traduit (033) est Prête ou En cours ;
  chaque feature dit sa source et son sprint ; sprint d'abord, puis par date ; `sprint=true` (R1, R2).
- **Clé Jira** : toute opération d'un agent accepte un UUID ou une clé ; la clé désigne la story liée
  si elle existe, sinon le ticket (R3).
- **Lecture** d'un ticket : texte relu dans Jira, rien n'est créé (R4).
- **Écriture** sur un ticket : import tel quel dans le projet du ticket, journalisé
  `IMPORT_TICKET`, sérialisé par clé, puis l'opération continue (R5).
- **Interface** : « Traiter » dans l'onglet Tickets importe tel quel et ouvre la story (R6).

## Technical Context

**Language/Version** : Java 25 (Quarkus 4), TypeScript (Angular 22)

**Primary Dependencies** : existantes (`ListedIssues`, `ProjectSprints`, `ImportJiraIssue`,
`ReconcileStoryStatuses`)

**Storage** : SQLite, migration V44 (contrainte du journal des agents)

**Testing** : JUnit 5 et AssertJ, IT WireMock sous Maven, ArchUnit, Vitest, Playwright (`us34`)

**Target Platform** : outil local, navigateur, passerelle MCP

**Project Type** : application web locale (backend et frontend) et passerelle MCP

**Performance Goals** : lister sans appel à Jira, moins de 2 s pour 500 tickets indexés (SC-003) ;
une lecture Jira par `get_feature` d'un ticket.

**Constraints** :
- architecture hexagonale (ArchUnit) ; le résolveur dans `application/agent` ;
- compatibilité des passerelles installées : `list_features` reste une liste, les UUID restent
  acceptés, les champs ajoutés sont nouveaux ;
- RGAA et axe pour l'onglet Tickets ;
- aucune consigne LLM modifiée : pas d'évaluation (R7).

**Scale/Scope** :
- backend : 1 cas d'usage nouveau (`AgentFeatures`), modifiés : `ListFeatures`, `GetFeature`,
  `AgentChangeStatus`, `AgentTasks` (par le résolveur), `ImportJiraIssue` (projet donné),
  `AgentJournal` ; `AgentResource`, `Tools`, `UseCaseProducer`, V44 ;
- front : une colonne de l'onglet Tickets ;
- E2E : `us34`.

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | Une étape inutile disparaît (import manuel) ; l'agent sait par quoi commencer (sprint) ; refus expliqués (hors label, Jira injoignable). ✅ |
| II. Scénarios structurés | La rédaction d'une spécification ne change pas ; un ticket non rédigé est dit `written=false`. ✅ |
| III. Test-First | Résolveur, liste et import implicite testés avant le code ; IT de l'API agent sous WireMock. ✅ |
| IV. E2E et évaluation | E2E `us34` avec axe ; pas de consigne LLM modifiée, pas d'évaluation. ✅ |
| V. Sécurité | Mêmes contrôles d'accès (accès des agents, consentement Jira, label) ; une lecture n'écrit rien ; l'import implicite est journalisé avec l'agent. ✅ |

Aucun amendement requis. Le contrôle reste valable après la conception (Phase 1).

## Project Structure

### Documentation (this feature)

```text
specs/034-tickets-sans-import/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/agent-api.md
├── contracts/ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/resources/db/migration/V44__agent_import_ticket.sql
backend/src/main/java/fr/kawamind/
├── domain/agent/AgentOperation.java (IMPORT_TICKET)
├── application/agent/AgentFeatures.java (nouveau : résolution, import implicite)
├── application/agent/ListFeatures.java, GetFeature.java, AgentChangeStatus.java, AgentJournal.java
├── application/task/AgentTasks.java (featureId résolu en amont)
├── application/jira/ImportJiraIssue.java (asIs dans un projet donné)
├── infrastructure/web/AgentResource.java (featureId chaîne, ?sprint)
├── infrastructure/config/UseCaseProducer.java
└── mcp/Tools.java (id ou clé, sprint, descriptions)
frontend/src/app/features/jira-issues/jira-issues.page.ts (+ spec)
e2e/tests/us34-tickets-sans-import.spec.ts
```

**Structure Decision** : `AgentFeatures` est le seul point qui sait qu'une feature peut être un
ticket ; les cas d'usage d'écriture reçoivent toujours une story (UUID), ce qui garde inchangées les
règles de la 033, des tâches et du périmètre.

## Risques

1. **Liste plus longue et plus lente** : bornée par la vue de l'index (pas d'appel Jira) ; test de
   latence existant (`AgentLatencyIT`) étendu avec des tickets.
2. **Import dans le mauvais projet** : `asIs` prend aujourd'hui le projet courant de l'interface ;
   la surcharge par projet évite qu'un agent importe dans un autre projet.
3. **Écritures concurrentes** : verrou par clé et `asIs` idempotent (story existante rendue).
4. **Passerelles anciennes** : le motif d'identifiant de `Tools.id()` est élargi côté passerelle ;
   une passerelle ancienne refuse les clés mais continue de fonctionner avec les UUID.

## Complexity Tracking

Aucune violation.
