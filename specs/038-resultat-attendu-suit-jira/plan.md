# Implementation Plan: Le résultat attendu d'une tâche suit sa description Jira

**Branch**: `feature/041-resultat-attendu-suit-jira` | **Date**: 2026-12-22 | **Spec**: [spec.md](spec.md)

## Summary

La relecture des sous-tâches (`TaskSync.reread`, appelée par `TaskSync.refresh` à chaque appel d'un
agent et à chaque lecture de l'écran des tâches) relit déjà la description de chaque tâche créée.
Le résultat attendu de la tâche en est désormais tiré par une méthode de domaine
`SpecTask.followingJira(description)` : description non vide et différente → nouveau résultat
attendu (coupé à 300 caractères avec « … »), sinon la tâche est rendue telle quelle. La tâche mise à
jour est écrite par l'`update` existant, qui enregistre déjà `outcome`. Aucune migration, aucune
route, aucun appel Jira de plus.

## Technical Context

**Language/Version**: Java 25 (Mandrel)
**Primary Dependencies**: Quarkus 4 (aucune nouvelle)
**Storage**: SQLite, colonne `spec_task.outcome` existante (aucune migration)
**Testing**: JUnit 5 + AssertJ (`SpecTaskTest`, `AgentTasksTest`), E2E Playwright `us15-taches`
**Target Platform**: application locale
**Project Type**: web (backend + frontend) ; front inchangé
**Constraints**: résultat attendu ≤ 300 caractères (`SpecTask.MAX_OUTCOME`)
**Scale/Scope**: une tâche relue = au plus une écriture locale de plus

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | Un seul texte cohérent pour l'utilisateur et les agents. ✅ |
| II. Scénarios structurés | Hors spécification : rien ne change dans les versions. ✅ |
| III. Test-First | `SpecTaskTest` (domaine) et `AgentTasksTest` (application) d'abord. ✅ |
| IV. E2E et évaluation | Assertion ajoutée à `us15-taches` ; aucune consigne ni code LLM touché : pas d'évaluation. ✅ |
| V. Sécurité | Texte Jira traité comme donnée, jamais journalisé ; borné à 300 caractères. ✅ |

## Project Structure

```text
backend/src/main/java/fr/kawamind/
├── domain/task/SpecTask.java          # followingJira
├── application/task/TaskSync.java     # reread applique followingJira
└── mcp/Tools.java                     # description de next_task
backend/src/test/java/fr/kawamind/
├── domain/task/SpecTaskTest.java
└── application/task/AgentTasksTest.java
e2e/tests/us15-taches.spec.ts
```

**Structure Decision**: projet existant, aucune nouvelle classe.
