# Implementation Plan: Surveillance des tickets en travail et conflit montré par le diff Jira

**Branch**: `feature/038-surveillance-tickets` | **Date**: 2026-12-18 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/035-surveillance-tickets/spec.md`

## Summary

Les tickets liés en travail sont relus toutes les 2 minutes, et à l'ouverture de la page de leur
story. Un changement de titre ou de description est comparé à un texte de référence posé à chaque
échange. Il donne une alerte : événement, notification, bandeau avec le diff, étape de l'accueil.
Les agents reçoivent le diff depuis leur propre lecture, et `start_task` ou `complete_task` sont
refusés tant qu'ils n'ont pas relu. Le conflit à l'envoi montre le diff Jira ; la fusion par l'IA est
retirée, au profit de « Je les intègre moi-même ».

- Texte comparé et référence dans une table propre : R1, R2, R3.
- Cycle et tickets en travail : R4.
- Événement et notification : R5.
- Lectures des agents : R6.
- Conflit : R7.
- Étape de l'accueil : R8.

## Technical Context

**Language/Version** : Java 25 (Quarkus 4), TypeScript (Angular 22)

**Primary Dependencies** : existantes (`IssueTracker`, `WikiMarkup`, `TextDiff`, quarkus-scheduler,
flux SSE de la 017, `sw-unified-diff`)

**Storage** : SQLite, migration V45 (`ticket_watch`, `agent_feature_read`,
`app_settings.notify_ticket_changes`)

**Testing** : JUnit 5 et AssertJ, IT WireMock sous Maven, ArchUnit, Vitest, Playwright (`us35`)

**Target Platform** : outil local, navigateur, passerelle MCP

**Project Type** : application web locale et passerelle MCP

**Performance Goals** : 200 tickets en travail en au plus 4 lectures groupées par cycle (SC-004) ;
alerte en moins de 3 minutes (SC-001)

**Constraints** :
- architecture hexagonale ;
- compatibilité des passerelles (champs ajoutés seulement) ;
- RGAA et axe ;
- aucune consigne LLM modifiée, une supprimée (fusion).

**Scale/Scope** :
- backend : 2 cas d'usage nouveaux (`WatchTickets`, `TicketReferences`), un job, 2 ports ;
- modifiés : `PushToJira`, `CreateJiraTicket`, `ImportJiraIssue`, `RefreshImportedText`, `GetFeature`,
  `AgentTasks`, `StoryProgress`, `StorySummaries`, `AppEvents`/`SourceUpdates`, `ManageNotifications` ;
- suppressions de la fusion ;
- front : bandeau, boîte de conflit, confirmation, notifications, réglage ;
- E2E `us35` ; adaptation de `us6` V13.

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | Alerte claire, diff lisible, trois sorties nommées ; refus des agents expliqués. ✅ |
| II. Scénarios structurés | La rédaction ne change pas ; « Reprendre la version Jira » passe par la structuration existante. ✅ |
| III. Test-First | Domaine (`TicketWatch`), cas d'usage et IT WireMock d'abord. ✅ |
| IV. E2E et évaluation | E2E `us35`. Aucune consigne modifiée : celle de fusion est supprimée avec son opération, ce qui ne touche ni le moteur de questions ni le générateur. Pas d'évaluation. ✅ |
| V. Sécurité | Aucune donnée nouvelle hors de la base locale ; lectures des agents purgées à 7 jours ; mêmes contrôles d'accès. ✅ |

Aucun amendement requis.

## Project Structure

### Documentation (this feature)

```text
specs/035-surveillance-tickets/
├── plan.md, research.md, data-model.md, quickstart.md
├── contracts/rest-api.md, contracts/agent-api.md, contracts/ui.md
└── tasks.md
```

### Source Code (repository root)

```text
backend/src/main/resources/db/migration/V45__ticket_watch.sql
backend/src/main/java/fr/kawamind/
├── domain/jira/TicketWatch.java, TicketText.java, ConflictResolution.java
├── domain/sync/TicketChanged.java
├── domain/agent/AgentFeatureRead.java
├── domain/port/TicketWatchRepository.java, AgentFeatureReads.java, AppEvents.java
├── application/jira/WatchTickets.java, TicketReferences.java, PushToJira.java, CreateJiraTicket.java,
│   ImportJiraIssue.java, RefreshImportedText.java
├── application/agent/GetFeature.java ; application/task/AgentTasks.java
├── domain/session/StoryProgress.java ; application/session/StorySummaries.java
├── infrastructure/persistence/jira/… (JPA des deux tables)
├── infrastructure/scheduling/TicketWatchJob.java
├── infrastructure/events/SourceUpdates.java ; infrastructure/web/TicketChangeResource.java,
│   EventsResource.java, JiraLinkResource.java, AgentResource.java
└── mcp/Tools.java
frontend/src/app/
├── shared/ui/ticket-change-banner.component.ts (+ spec)
├── features/jira/conflict-dialog.component.ts (+ spec)
├── features/questionnaire/questionnaire.page.ts ; features/specification/specification.page.ts
├── core/events/app-events.service.ts ; core/jira/jira.api.ts, jira.model.ts
└── features/settings/notifications-card.component.ts
e2e/tests/us35-surveillance-tickets.spec.ts
```

**Structure Decision** : la surveillance est un cas d'usage applicatif appelé par un job, par une
route de l'interface et par les opérations des agents. La référence vit à part du lien, ce qui laisse
la détection de conflit de l'envoi telle quelle.

## Risques

1. **Appels Jira** : 4 lectures groupées au plus par cycle, puis une par ticket modifié. Rien n'est
   lu quand aucun ticket n'est en travail.
2. **Faux positifs** : la conversion wiki → Markdown est déterministe ; les espaces de fin sont
   normalisés avant la comparaison.
3. **Suppression de la fusion** : tests, fixtures et E2E `us6` V13 sont adaptés ; un appel ancien qui
   la demande reçoit un 400 explicite.
4. **Job pendant les tests** : le scheduler est coupé en `%test` ; un IT dédié l'active, comme
   `SourceSyncJobIT`.

## Complexity Tracking

Aucune violation.
