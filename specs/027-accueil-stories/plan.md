# Implementation Plan: Accueil « où j'en suis » et une seule liste des stories

**Branch**: `feature/030-accueil-stories` | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/027-accueil-stories/spec.md`

## Summary

- **État et action suivante d'une story (US1)** : règle pure du domaine `StoryProgress.of(...)`
  (état de session, versions, lien Jira, ticket modifié, lien perdu, statut d'implémentation) qui
  rend un `StoryStage` et une `NextAction`. Exposés dans `SessionSummary` (`stage`, `nextAction`,
  `lastActivityAt`) : le front n'a aucune règle à recalculer.
- **Accueil (US1, US2)** : nouvelle page `/` (`HomePage`) : zone « Demander à l'agent… » (nouvelle
  conversation préremplie et envoyée, mécanisme `history.state` de la 026), stories en cours (10,
  par dernière activité), tickets arrivés (10, total, `unlinked=true` sur la vue Jira existante).
  Aucune nouvelle route d'API pour l'accueil : `GET /api/sessions` et
  `GET /api/projects/{id}/jira-issues?unlinked=true&size=10`.
- **Page Stories (US3)** : la page Spécifications devient `StoriesPage` (`/stories`) avec deux
  onglets : « Stories » (liste actuelle, filtre par étape) et « Tickets Jira » (`/stories/tickets`,
  la vue Jira actuelle sans changement de comportement). Redirections `/sessions` → `/stories`,
  `/jira` → `/stories/tickets`.
- **Conversation** : passe de `/` à `/conversation` (`/conversations/:cid` inchangé).
- **Vocabulaire (US4)** : menu « Accueil », « Stories », « Conversation » ; libellés « story »
  pour l'objet de travail, « spécification » pour le contenu ; visite guidée (018) mise à jour.

## Technical Context

**Language/Version**: Java 25 (Quarkus 4.0.1), TypeScript (Angular 22)

**Primary Dependencies**: Quarkus REST, Hibernate ORM (SQLite natif), Flyway ; Angular Material
(onglets `mat-tab-nav-bar`)

**Storage**: SQLite, aucune migration

**Testing**: JUnit 5 + AssertJ (domaine, application), `@QuarkusTest` (IT), Vitest (front),
Playwright + rejeu LLM (E2E)

**Target Platform**: outil local (macOS, Windows, Linux), navigateur

**Project Type**: application web locale (backend + frontend)

**Performance Goals**: accueil < 1 s pour 500 stories et 5 000 tickets (SC-004) : deux requêtes
locales, la seconde paginée en base

**Constraints**: aucun appel LLM ni Jira à l'affichage de l'accueil (FR-015) ; architecture
hexagonale vérifiée par ArchUnit ; RGAA / axe sans violation (FR-014)

**Scale/Scope**: une règle de domaine, un filtre de la vue Jira, deux champs de vue ; une page
nouvelle (accueil), une page renommée à onglets, menu, routes, visite guidée, E2E qui ouvrent `/`

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | L'accueil dit l'état et l'action suivante de chaque story en mots simples ; accessible au clavier et au lecteur d'écran (FR-014). ✅ |
| II. Scénarios structurés et traçables | Aucun changement de la génération ni du contenu des spécifications. ✅ |
| III. Test-First | `StoryProgress` couvert par des tests unitaires de table (chaque combinaison) avant le code ; specs Vitest des pages. ✅ |
| IV. Tests de bout en bout | E2E de l'accueil (stories, tickets arrivés, import, question à l'agent) et de la page Stories à onglets ; E2E existants adaptés aux nouvelles routes. ✅ |
| Sécurité, confidentialité | Rien de nouveau n'est envoyé hors de la machine ; la question à l'agent passe par la conversation existante (consentement Copilot inchangé). ✅ |

Aucune violation : pas de tableau de complexité.

## Project Structure

### Documentation (this feature)

```text
specs/027-accueil-stories/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/rest-api.md
├── contracts/ui-routes.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/java/fr/kawamind/
├── domain/session/StoryProgress.java        # nouveau : StoryStage, NextAction, of(...)
├── domain/jira/IssueFilters.java            # + unlinked
├── infrastructure/knowledge/SqliteListedIssues.java   # filtre « non lié »
├── infrastructure/web/SessionViews.java     # SessionSummary + stage, nextAction, lastActivityAt
├── infrastructure/web/SessionResource.java  # liste : sync, ticket modifié, lien perdu, dernière version
└── infrastructure/web/ProjectIssuesResource.java     # paramètre unlinked

frontend/src/app/
├── features/home/home.page.ts               # nouveau
├── features/stories/stories.page.ts         # onglets (ex-sessions.page.ts déplacée)
├── features/jira-issues/jira-issues.page.ts # contenu de l'onglet « Tickets Jira »
├── features/conversation/                   # route /conversation, envoi auto de la question
├── features/shell/main-nav.component.ts, nav.ts
├── features/projects/project-switcher.component.ts
├── core/tour/tour-stops.ts, tour.service.ts
└── app.routes.ts

e2e/tests/us27-accueil-stories.spec.ts       # nouveau ; E2E qui ouvrent « / » pour la conversation adaptés
```

**Structure Decision**: structure existante (backend hexagonal, front par features).
