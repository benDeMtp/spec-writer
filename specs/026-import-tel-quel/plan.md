# Implementation Plan: Import d'un ticket Jira tel quel

**Branch**: `feature/029-import-tel-quel` | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/026-import-tel-quel/spec.md`

## Summary

- **Import tel quel (US1)** : `POST /api/jira/issues/{key}/import` crée une story sans version
  (`Session.importedAsIs`, état `READY_TO_GENERATE`, R1), liée au ticket avec le texte complet
  (V38 `imported_text`, R3), sans consentement Copilot ni appel au modèle (R4). La page d'un
  ticket n'a plus qu'un bouton, « Importer », qui ouvre la story.
- **Story non rédigée (US2)** : les vues portent `written` (R2) ; la page de la story montre le
  texte du ticket, son lien, « Pas encore de spécification rédigée » ; listes et vue Jira la
  disent « Pas encore rédigée » (R10) ; `get_feature` la rend sans erreur (R9) ; un ticket modifié
  est signalé d'après l'index Jira, et son texte peut être repris (R7).
- **Rédaction (US3)** : « Rédiger la spécification » lance le questionnaire
  (`StartQuestioning`, R5) ; « Terminer le questionnaire » existe déjà pour passer les questions ;
  la v1 met le lien Jira en `LOCAL_AHEAD` (R8). « Discuter avec l'IA » ouvre une conversation de
  l'agent préremplie (R6).

## Technical Context

**Language/Version**: Java 25 (Quarkus 4.0.1), TypeScript (Angular 22)

**Primary Dependencies**: Quarkus REST, Hibernate ORM (SQLite natif), Flyway ; Angular Material

**Storage**: SQLite, migration V38 (une colonne)

**Testing**: JUnit 5 + AssertJ (domaine, application), `@QuarkusTest` + WireMock Jira (IT), Vitest
(front), Playwright + rejeu LLM (E2E)

**Target Platform**: outil local (macOS, Windows, Linux), navigateur

**Project Type**: application web locale (backend + frontend)

**Performance Goals**: import tel quel < 2 s, Jira joignable (SC-001)

**Constraints**: aucun appel LLM à l'import (SC-002) ; ne jamais modifier une migration appliquée ;
architecture hexagonale vérifiée par ArchUnit

**Scale/Scope**: une colonne, deux cas d'usage nouveaux (`StartQuestioning`, `RefreshImportedText`),
une méthode d'import, trois vues étendues, quatre écrans touchés

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | La rédaction passe par le questionnaire ; « Terminer le questionnaire » trace les questions passées en hypothèses ; messages d'erreur métier ; WCAG AA sur les écrans touchés (FR-013). ✅ |
| II. Scénarios structurés et traçables | La génération est inchangée ; la story non rédigée n'est jamais présentée comme une spécification. ✅ |
| III. Test-First | Tests écrits avant le code, par tâche ; domaine et application couverts par des tests unitaires (JaCoCo). ✅ |
| IV. Tests de bout en bout | E2E de l'import tel quel, de la story non rédigée et de la rédaction, avec rejeu LLM. ✅ |
| Sécurité, confidentialité | Moins d'envois qu'avant : l'import n'envoie plus rien au modèle ; rien n'est écrit dans Jira hors du label 024 existant. ✅ |

Aucune violation : pas de tableau de complexité.

## Project Structure

### Documentation (this feature)

```text
specs/026-import-tel-quel/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/rest-api.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/java/fr/kawamind/
├── domain/session/Session.java                 # importedAsIs
├── domain/jira/LinkedJiraTicket.java           # importedText, textRefreshed
├── application/jira/ImportJiraIssue.java       # asIs, existing() sans version
├── application/jira/RefreshImportedText.java   # nouveau (R7)
├── application/session/StartQuestioning.java   # nouveau (R5)
├── application/specification/GenerateSpecification.java  # lien LOCAL_AHEAD (R8)
├── application/agent/GetFeature.java           # story sans version (R9)
├── infrastructure/persistence/…                # imported_text, written (listes)
├── infrastructure/web/JiraIssueResource.java, SessionResource.java, SessionViews.java
└── infrastructure/config/UseCaseProducer.java
backend/src/main/resources/db/migration/V38__linked_jira_ticket_imported_text.sql

frontend/src/app/
├── features/search/item-detail.page.ts         # « Importer »
├── features/questionnaire/questionnaire.page.ts  # page de la story non rédigée
├── features/sessions/sessions.page.ts          # « Pas encore rédigée »
├── features/jira-issues/jira-issues.page.ts    # written, « Ouvrir la story »
├── features/specification/specification.page.ts  # « Retour au questionnaire »
└── core/sessions/sessions.model.ts, core/jira/jira.api.ts

e2e/tests/us26-import-tel-quel.spec.ts, e2e/fixtures/llm/84-…
```

**Structure Decision**: application web existante, architecture hexagonale ; les nouveaux cas
d'usage vont dans `application` et sont câblés dans `UseCaseProducer`.
