# Implementation Plan: Statut d'une story pas encore rédigée

**Branch**: `feature/035-statut-story-non-redigee` | **Date**: 2026-12-17 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/032-statut-story-non-redigee/spec.md`

## Summary

- **Constat** : le statut d'implémentation appartient déjà à la story, et le backend accepte de le
  changer sans version (`ChangeStatus`, `PUT /api/sessions/{id}/status`). Le sélecteur n'est affiché
  que sur la page d'une version (`specification.page`) (R1).
- **Front (FR-001, FR-002, FR-005)** : le sélecteur, la confirmation pour quitter « implémentée » et
  l'explication du suivi des tâches sortent de `specification.page`. Ils forment un composant
  partagé `sw-implementation-status`, posé aussi sur la page d'une story sans version
  (`questionnaire.page`) (R2).
- **Verrou (FR-004)** : deux écritures ne vérifiaient pas le verrou ; elles passent désormais par
  `SpecificationLock` et rejoignent les écritures gardées de la règle ArchUnit (R3) :
  - `StartQuestioning`, l'action « Rédiger la spécification » (026) ;
  - `RefreshImportedText`, l'action « Reprendre le texte du ticket ».
- **Étape (FR-003)** : rien à changer. `StoryProgress` dit déjà « Terminée » d'une story
  implémentée, avec ou sans version (R4).

## Technical Context

**Language/Version** : Java 25 (Quarkus 4), TypeScript (Angular 22)

**Primary Dependencies** : Angular Material (`mat-select`, `ConfirmDialogComponent` existant)

**Storage** : aucun changement, pas de migration

**Testing** : JUnit 5 et AssertJ (cas d'usage), ArchUnit, Vitest, Playwright (E2E `us32`)

**Target Platform** : outil local, navigateur

**Project Type** : application web locale (backend et frontend)

**Performance Goals** : aucun appel nouveau. La page d'une story sans version lit les tâches par
`GET /api/sessions/{id}/tasks`, que la page d'une version appelle déjà.

**Constraints** :
- architecture hexagonale vérifiée par ArchUnit ;
- RGAA et axe ;
- aucune consigne ni code de `infrastructure/llm` modifié, donc pas d'évaluation à relancer.

**Scale/Scope** :
- backend : deux cas d'usage et une règle ArchUnit ;
- front : un composant extrait et deux pages qui l'utilisent ;
- E2E : un scénario.

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | Le statut se change là où l'utilisateur regarde la story, avec la même confirmation et les mêmes explications que sur une version. Une story implémentée dit pourquoi elle ne se rédige plus et comment en sortir. ✅ |
| II. Scénarios structurés et traçables | Ni la rédaction ni la structure d'une spécification ne changent. ✅ |
| III. Test-First | Le verrou est testé avant d'être ajouté (cas d'usage, ArchUnit). Le composant et les pages sont testés avant d'être modifiés. ✅ |
| IV. E2E et évaluation | Un E2E `us32` avec axe. Aucune consigne ni aucun code LLM ne change, donc l'évaluation n'est pas relancée. ✅ |
| V. Sécurité | Aucune donnée nouvelle, aucun appel externe nouveau. Le statut reste local et rien n'est écrit dans Jira. ✅ |

Aucun amendement requis. Le contrôle reste valable après la conception (Phase 1).

## Project Structure

### Documentation (this feature)

```text
specs/032-statut-story-non-redigee/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/java/fr/kawamind/application/
├── session/StartQuestioning.java          (verrou)
└── jira/RefreshImportedText.java          (verrou)
backend/src/test/java/fr/kawamind/
├── application/session/StartQuestioningTest.java
├── application/jira/RefreshImportedTextTest.java
└── architecture/HexagonalArchitectureTest.java  (écritures gardées)

frontend/src/app/
├── shared/ui/implementation-status.component.ts (+ .spec.ts, nouveau)
├── features/specification/specification.page.ts (utilise le composant)
└── features/questionnaire/questionnaire.page.ts (+ .spec.ts, utilise le composant)

e2e/tests/us32-statut-story-non-redigee.spec.ts
```

**Structure Decision** : un composant partagé plutôt qu'une copie, pour que les deux pages gardent
les mêmes règles (SC-003).

## Risques

1. **Aspect de la page d'une version** : l'extraction ne doit changer ni son rendu ni ses tests.
   Mitigation : les tests Vitest et E2E existants passent sans modification.
2. **Story implémentée pendant son questionnaire** : les réponses sont déjà refusées par le verrou,
   et la page affiche déjà son bandeau `locked`. Le sélecteur s'ajoute sans autre changement.

## Complexity Tracking

Aucune violation.
