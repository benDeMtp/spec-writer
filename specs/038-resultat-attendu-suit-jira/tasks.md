# Tasks: Le résultat attendu d'une tâche suit sa description Jira

**Input**: `specs/038-resultat-attendu-suit-jira/` (spec.md, plan.md)

**Tests**: TDD obligatoire (constitution III) : chaque test est écrit et vu en échec avant le code.

## Phase 1: Foundational (domaine)

- [ ] T001 Tests `followingJira` dans backend/src/test/java/fr/kawamind/domain/task/SpecTaskTest.java : description différente → résultat attendu remplacé ; identique, nulle ou blanche → même instance ; tâche non créée → inchangée ; description > 300 caractères → 300 caractères au plus terminés par « … »
- [ ] T002 `SpecTask.followingJira(String description)` dans backend/src/main/java/fr/kawamind/domain/task/SpecTask.java

## Phase 2: User Story 1 - Un agent reçoit un résultat attendu conforme à Jira (P1) 🎯 MVP

- [ ] T003 [US1] Tests dans backend/src/test/java/fr/kawamind/application/task/AgentTasksTest.java : description modifiée dans Jira → `TaskInfo.outcome` de `next`, `start` et `forFeature` = description ; description déjà relue avant (outcome périmé en base) → corrigée à la lecture suivante ; Jira injoignable ou description vidée → outcome inchangé
- [ ] T004 [US1] Appliquer `followingJira` dans `TaskSync.reread` (backend/src/main/java/fr/kawamind/application/task/TaskSync.java), écrit par l'`update` existant
- [ ] T005 [US1] Description de `next_task` dans backend/src/main/java/fr/kawamind/mcp/Tools.java : le résultat attendu d'une tâche créée reprend sa description Jira

## Phase 3: User Story 2 - L'écran des tâches montre le même texte (P2)

- [ ] T006 [US2] E2E dans e2e/tests/us15-taches.spec.ts : description modifiée dans le Jira simulé → l'écran des tâches et l'API des agents montrent le nouveau résultat attendu

## Phase 4: Polish

- [ ] T007 README (rubrique des tâches) et docs/jira-et-mcp.md : le résultat attendu suit Jira une fois la tâche créée ; CLAUDE.md : feature en cours
- [ ] T008 Gates : `rm backend/target/jacoco.exec`, `./mvnw -B verify -DskipDependencyCheck`, `npm --prefix e2e test`

## Dependencies

T001 → T002 → T003 → T004 → T005 ; T006 après T004 ; T007, T008 en dernier.
