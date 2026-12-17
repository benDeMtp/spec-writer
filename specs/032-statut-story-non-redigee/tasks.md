---
description: "Tâches de la feature 032 : statut d'une story pas encore rédigée"
---

# Tasks: Statut d'une story pas encore rédigée

**Input** : les documents de `specs/032-statut-story-non-redigee/` :
- `plan.md` et `spec.md` ;
- `research.md` et `data-model.md` ;
- `contracts/ui.md` ;
- `quickstart.md`.

**Tests** : obligatoires (constitution III, TDD). Chaque test est écrit et vu échouer avant le
code. `application` est couvert par des tests unitaires. ArchUnit se lance sous Maven : le dev mode
ne le voit pas.

**Évaluation LLM** : à ne pas relancer. Aucune consigne ni aucun code de `infrastructure/llm` ne
change (plan, principe IV).

**Abréviations** :

| Abréviation | Chemin |
|---|---|
| `BM` | `backend/src/main/java/fr/kawamind` |
| `BT` | `backend/src/test/java/fr/kawamind` |
| `F` | `frontend/src/app` |
| `E` | `e2e/tests` |

## Format: `[ID] [P?] [Story] Description`

- **[P]** : peut tourner en parallèle (fichiers différents, sans dépendance en cours).
- **[US1]** : la user story de la spec.

---

## Phase 1: Setup

- [X] T001 Vérifier que le worktree part de `origin/main` et que les tests ciblés passent avant tout changement :
  - `StartQuestioningTest`, `RefreshImportedTextTest` et `HexagonalArchitectureTest` sous Maven ;
  - `specification.page.spec.ts` et `questionnaire.page.spec.ts` par `npm --prefix frontend test`.

---

## Phase 2: Foundational (verrou d'une story implémentée sans version)

**Bloque US1** : le sélecteur ne doit pas permettre d'implémenter une story qu'on peut encore
rédiger.

- [X] T002 [P] Test `startQuestioningRefuseUneStoryImplementee` dans `BT/application/session/StartQuestioningTest.java`. Sur une session `IMPLEMENTED` sans version, `run` lève `DomainException(SPECIFICATION_LOCKED)`, et aucune session ni aucun questionnaire n'est enregistré. Le voir échouer.
- [X] T003 [P] Test `rafraichirLeTexteRefuseUneStoryImplementee` dans `BT/application/jira/RefreshImportedTextTest.java`. Sur une session liée `IMPLEMENTED`, `run` lève `SPECIFICATION_LOCKED` sans appeler Jira ni écrire le lien. Le voir échouer.
- [X] T004 Ajouter `StartQuestioning` et `RefreshImportedText` à `CAS_D_USAGE_D_ECRITURE` dans `BT/architecture/HexagonalArchitectureTest.java`. Lancer la règle sous Maven et la voir échouer.
- [X] T005 Appeler `SpecificationLock.requireEditable(...)` en tête de `run`, avant toute écriture et tout appel externe :
  - dans `BM/application/session/StartQuestioning.java` ;
  - dans `BM/application/jira/RefreshImportedText.java`.
  - Adapter le câblage dans `BM/infrastructure/config/UseCaseProducer.java` si le dépôt des sessions n'est pas déjà injecté.
  - T002 à T004 passent.

**Checkpoint** : une story implémentée ne se rédige plus et son texte ne se reprend plus, même par
l'API.

---

## Phase 3: User Story 1 - Changer le statut depuis la page d'une story pas encore rédigée (Priority: P1) 🎯 MVP

**Goal** : la page d'une story sans version montre le statut d'implémentation et permet de le
changer, avec les mêmes règles que sur une version (FR-001, FR-002, FR-005).

**Independent Test** : importer un ticket tel quel, ouvrir la story, la passer à « implémentée ».
La page se verrouille, l'accueil la dit terminée, puis la sortie d'« implémentée » se confirme.

### Tests for User Story 1 ⚠️

- [X] T006 [P] [US1] Vitest `F/shared/ui/implementation-status.component.spec.ts`, sur le contrat `contracts/ui.md`. Les tests suivants sont vus échouer :
  - **Rendu** : quatre options dans l'ordre Brouillon, Prête, En cours, Implémentée, et l'étiquette « Statut d'implémentation ».
  - **Tâches suivies** : avec `followsTasks`, « En cours » et « Implémentée » sont désactivés et l'aide sur le suivi des tâches s'affiche.
  - **Changement simple** : `api.setStatus(id, 'READY', false)` est appelé, puis `changed` et `announce` (« Statut : Prête ») sont émis.
  - **Sortie d'« Implémentée »** : le dialogue « Rétablir un statut antérieur ? » s'ouvre avec la date.
    - Confirmé : `setStatus(..., true)`.
    - Refusé : aucun appel, et la valeur enregistrée revient.
  - **Erreur d'API** : la valeur enregistrée revient et l'erreur s'affiche (`role="alert"`).
- [X] T007 [P] [US1] Vitest `F/features/questionnaire/questionnaire.page.spec.ts`. Les tests suivants sont vus échouer :
  - **Story sans version, pas encore rédigée** : le sélecteur est présent, avant l'invitation à rédiger.
  - **Passage à « Implémentée »** : le bandeau du verrou s'affiche, et « Rédiger la spécification » et « Reprendre le texte du ticket » sont désactivés.
  - **Questionnaire en cours** : le sélecteur est présent, et les réponses sont désactivées une fois la story implémentée.
  - **Tâches suivies** (`tasks` avec `progress.total > 0`) : les options sont désactivées.
  - **Story illisible** : pas de sélecteur.

### Implementation for User Story 1

- [X] T008 [US1] Créer le composant `F/shared/ui/implementation-status.component.ts`, standalone, `OnPush`, à base de signals.
  - **Code repris** de `F/features/specification/specification.page.ts` : le bloc `mat-select` d'environ la ligne 230, `statusOptions` et `changeStatus`.
  - **Entrées** : `session` et `followsTasks`.
  - **Sorties** : `changed: ImplementationView` et `announce: string`.
  - **Comportement** : remise de la valeur enregistrée en cas d'annulation ou d'erreur, erreur en `role="alert"`.
  - T006 passe.
- [X] T009 [US1] Remplacer, dans `F/features/specification/specification.page.ts`, le sélecteur et `changeStatus` par `<sw-implementation-status>`.
  - **Restent dans la page** : l'explication du verrou (`locked-reason`) et « Créer une évolution ».
  - **Sorties branchées** :
    - `changed` met à jour la session de la page ;
    - `announce` passe par la région `status` existante.
  - `specification.page.spec.ts` passe sans modification de ses attentes.
- [X] T010 [US1] Poser `<sw-implementation-status>` en tête du contenu de `F/features/questionnaire/questionnaire.page.ts`, pour toute session lisible (avant le questionnaire ou « Pas encore de spécification rédigée »).
  - **Chargement** : lire `followsTasks` par `TasksApi.list(id)` de `F/core/tasks/tasks.api.ts` (`progress.total > 0`), et ignorer une erreur de lecture (`false`).
  - **Sur `changed`** : mettre à jour `implementation` dans le signal `session`, ce qui recalcule `locked`.
  - **Sur `announce`** : alimenter la région `aria-live` de la page.
  - **Verrou** : ajouter `|| locked()` au `[disabled]` du bouton « Reprendre le texte du ticket » (ligne 84 environ).
  - T007 passe.
- [X] T011 [US1] E2E `E/us32-statut-story-non-redigee.spec.ts`, avec WireMock Jira et des aides reprises de `E/us26-import-tel-quel.spec.ts`. Scénarios :
  1. Un ticket importé tel quel montre « Brouillon » sur sa page.
  2. Le passage à « Implémentée » :
     - affiche le bandeau ;
     - désactive « Rédiger la spécification » ;
     - fait apparaître la story dite « Terminée » sur la page Stories, et plus parmi les stories en cours de l'accueil.
  3. Choisir « Prête » ouvre la confirmation.
     - Annuler laisse « Implémentée ».
     - « Rétablir » réactive la rédaction.
  4. axe sans violation sur la page de la story.
  - Le jeu de données vient des fixtures existantes de la 026, sans nouvelle fixture LLM.

**Checkpoint** : US1 complète et testable seule (SC-001 à SC-003).

### Ajout après la première livraison (FR-006)

L'utilisateur a constaté que le MCP ne servait toujours pas une story importée marquée « prête ».
`get_feature` la rendait déjà (026, R9), mais `ListFeatures` écartait toute story sans version.
La spec l'affirmait sans le vérifier, et aucune tâche ne le couvrait.

- [X] T015 [US1] Faire attendre à `BT/application/agent/AgentFeaturesTest.java` (`seulesLesFeaturesPretesOuEnCoursMemeSansVersion`) qu'une story prête sans version soit listée, avec son nom, `latestVersion` 0 et `written` faux. Le voir échouer.
- [X] T016 [US1] `BM/application/agent/ListFeatures.java` : ajouter le champ `written` à `Feature` ; une story sans version est listée sous son nom. Préciser la description de `list_features` dans `BM/mcp/Tools.java`, puis le README (« Agents de code »).
- [X] T017 [US1] Scénario P4 de `E/us32-statut-story-non-redigee.spec.ts` : la story passée à « Prête » est renvoyée par `/api/agent/projects/{id}/features` (`written: false`) et `get_feature` rend le texte de son ticket.

---

## Phase 4: Polish & Cross-Cutting Concerns

- [X] T012 [P] README : dans la partie sur le statut d'implémentation, dire qu'il se change aussi depuis une story pas encore rédigée et qu'il la verrouille. CLAUDE.md : ajouter la 032 en tête du résumé de la feature en cours (`CLAUDE.md`, `README.md`).
- [X] T013 Gates (CLAUDE.md), à lancer seulement quand la 031 n'occupe plus les ports 47699 et 47698 :
  1. `rm -f backend/target/jacoco.exec` ;
  2. `./mvnw -B verify -DskipDependencyCheck` (JaCoCo, ArchUnit, SpotBugs, PMD, front) ;
  3. `npm --prefix e2e test` sur le jar construit.
- [X] T014 Dérouler la vérification manuelle de `specs/032-statut-story-non-redigee/quickstart.md`, puis consigner les écarts éventuels dans une section « Écarts » de ce fichier.

---

## Dependencies & Execution Order

- **Phase 1 → Phase 2 → Phase 3 → Phase 4.**
- **Phase 2 :**
  - T002 et T003 sont en parallèle ;
  - T004 suit, puis T005, qui rend les trois verts.
- **US1 :**
  - T006 et T007 sont en parallèle ;
  - T008 vient avant T009 et T010 ;
  - T011 passe en dernier, une fois T005 et T010 terminés.
- **Phase 4 :** T012 peut se faire pendant T011. T013 et T014 viennent en dernier.

### Parallel Example: User Story 1

```text
T006 implementation-status.component.spec.ts   |   T007 questionnaire.page.spec.ts
```

## Implementation Strategy

- **MVP = US1**, la seule story de la feature, précédée du verrou de la phase 2.
- **Commits proposés :**
  1. `fix(story): une story implémentée ne se rédige plus` (T002 à T005) ;
  2. `feat(story): statut d'une story pas encore rédigée` (T006 à T010) ;
  3. `test(e2e): …` (T011) ;
  4. `docs: …` (T012).

## Écarts

- **T001** : la vérification de départ s'est faite au premier lancement de T002 à T004. Les tests
  existants des trois classes passaient ; seuls les trois nouveaux échouaient.
- **T006** : le composant a été écrit juste avant son test, au lieu d'après. Le test a quand même
  trouvé un défaut : une confirmation refusée sans délai laissait le choix refusé dans le sélecteur.
  Le composant repose désormais la valeur enregistrée directement sur le `mat-select`.
- **T006 et contrat** : l'erreur d'enregistrement s'affiche dans le bandeau de l'application, comme
  pour les autres actions, et non dans une alerte propre au composant (`contracts/ui.md` corrigé).
- **T007** : les tests de la page sont dans un fichier à part,
  `F/features/questionnaire/questionnaire.status.spec.ts`. `questionnaire.page.spec.ts` et
  `questionnaire.story.spec.ts` restent inchangés et passent.
- **T010** :
  - l'annonce du statut a sa propre région (`.status-announce`), pour ne pas se mêler à celle des
    révisions du questionnaire ;
  - l'explication du verrou (`#locked-reason`) remplace l'ancien bandeau du questionnaire et vaut
    aussi pour une story pas encore rédigée ; elle ne propose « Créer une évolution » que si la
    story est rédigée.

- **T011** : le premier import d'un ticket répond 201 et non 200 ; l'attente du test a été corrigée
  après un premier lancement.
- **T014** : la vérification manuelle du quickstart est couverte par l'E2E `us32`, qui en reprend les
  étapes sur le jar construit (import tel quel, passage à « Implémentée », accueil et page
  Stories, sortie confirmée ou annulée).
- **T017** : le premier lancement du scénario P4 a échoué (403). L'API des agents refuse les
  appels qui portent un en-tête `Origin`. Le scénario appelle maintenant l'API comme la passerelle
  MCP, sans cookie ni `Origin`.
