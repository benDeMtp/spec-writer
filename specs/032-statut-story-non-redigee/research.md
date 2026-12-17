# Research: Statut d'une story pas encore rédigée

## R1. Ce qui manque : l'écran, pas la règle

**Decision** : ne pas toucher au domaine ni à l'API du statut.

**Rationale** :
- `Implementation` est porté par la session (`session.implementation_status`), pas par une version.
- `ChangeStatus` ne vérifie pas l'existence d'une version : transitions de l'utilisateur, sortie de
  « implémentée » confirmée (`UNLOCK_CONFIRMATION_REQUIRED`), « en cours » et « implémentée »
  refusées avec des tâches suivies (`STATUS_FOLLOWS_TASKS`).
- `PUT /api/sessions/{id}/status` est déjà appelé par la page d'une version.
- Seule `specification.page` affiche le sélecteur. `questionnaire.page`, qui montre une story
  sans version, lit déjà le statut pour son bandeau « implémentée » (`locked`) mais ne permet pas
  de le changer.

**Alternatives considered** : un menu de statut sur les lignes de la page Stories. Rejeté pour ce
chantier : la spec demande le changement depuis la page de la story, et les deux pages doivent
avoir les mêmes règles.

## R2. Un composant partagé `sw-implementation-status`

**Decision** : extraire de `specification.page` le sélecteur, la confirmation et l'explication du
suivi des tâches.
- **Entrées** : la session (identifiant, nom, statut et date d'implémentation) et `followsTasks`.
- **Sortie** : `changed`, avec le nouveau statut enregistré (`ImplementationView`).
- **Comportement** :
  - quitter « implémentée » ouvre le dialogue de confirmation existant, qui rappelle la date ;
  - un refus de confirmation remet la valeur enregistrée ;
  - « en cours » et « implémentée » sont désactivés si des tâches sont suivies ;
  - l'annonce « Statut : … » passe par la région `aria-live` de la page (sortie `announce`).
- **Ce qui reste dans `specification.page`** : l'explication du verrou d'une version et
  « Créer une évolution », qui demandent une version.
- **`questionnaire.page`** : pose le composant au-dessus du questionnaire ou de « Pas encore de
  spécification rédigée », lit `followsTasks` par l'API des tâches (déjà utilisée par la page
  d'une version), et met à jour sa session, donc `locked`, à chaque changement.

**Rationale** : une seule implémentation des règles d'écran (SC-003), et la page d'une version ne
change pas d'aspect.

**Alternatives considered** : recopier le bloc dans `questionnaire.page`. Rejeté : deux copies des
mêmes règles divergeraient.

## R3. Verrou des écritures d'une story sans version

**Decision** :
- `StartQuestioning.run` appelle `SpecificationLock.requireEditable(sessions, sessionId)` avant
  toute autre écriture : une story implémentée ne se rédige pas (`SPECIFICATION_LOCKED`).
- `RefreshImportedText.run` fait de même : le texte d'une story implémentée ne change plus.
- Les deux classes rejoignent `CAS_D_USAGE_D_ECRITURE` de `HexagonalArchitectureTest`.

**Rationale** : FR-004. Les réponses (`AnswerQuestion`), la conclusion du questionnaire et la
génération sont déjà gardées ; ces deux écritures de la 026 ne l'étaient pas, parce qu'une story
sans version ne pouvait pas être implémentée depuis l'écran.

**Alternatives considered** : désactiver seulement les boutons à l'écran. Rejeté : le verrou est une
règle du domaine, vérifiée côté serveur pour toutes les écritures.

## R4. Étape d'une story sans version implémentée

**Decision** : aucun changement. `StoryProgress.of` teste « implémentée » avant l'absence de
version : la story est `DONE` (« Terminée ») sur l'accueil, la page Stories, la rubrique du sprint
en cours et pour l'agent.

## R5. Tests

**Decision** :
- **Unitaires** : `StartQuestioningTest` et `RefreshImportedTextTest`, refus d'une story
  implémentée ; ArchUnit sous Maven.
- **Vitest** : `implementation-status.component.spec.ts` (options, tâches suivies, confirmation et
  refus, annonce) ; `questionnaire.page.spec.ts` (sélecteur présent, passage à « implémentée »
  qui verrouille la page) ; `specification.page.spec.ts` inchangé et vert.
- **E2E `us32`** : un ticket importé tel quel passe à « implémentée » depuis sa page, la page se
  verrouille, l'accueil le compte parmi les terminées, puis la sortie d'« implémentée » se confirme
  ; axe.
