# Quickstart : statuts reliés à Jira

Validation de bout en bout, avec Jira simulé (WireMock), comme la CI.

## Prérequis

- JDK 25 (`export JAVA_HOME=~/.sdkman/candidates/java/25.0.2.r25-mandrel PATH=$JAVA_HOME/bin:$PATH`)
- `rm backend/target/jacoco.exec && ./mvnw -B verify -DskipDependencyCheck`, puis
  `npm --prefix e2e test` (ou `npx playwright test tests/us33-statuts-jira.spec.ts` depuis `e2e/`).

## Scénarios (E2E `us33-statuts-jira`)

1. **Lecture** : un ticket importé au statut Jira « À faire » → la page de la story montre
   « Prête à implémenter » et « Jira : À faire » ; le ticket passe à « En revue » (catégorie en
   cours) dans WireMock, l'ouverture relit → « En cours », « Jira : En revue ».
2. **Écriture** : choisir « Implémentée » → WireMock reçoit la transition vers le statut terminé ;
   la story est verrouillée (« Rédiger la spécification » désactivé). Revenir à « Prête » demande la
   confirmation, puis envoie la transition.
3. **Refus** : WireMock n'offre aucune transition → message `NO_TRANSITION` dans le bandeau, statut
   inchangé.
4. **Brouillon** : une story liée ne propose pas Brouillon ; une story locale du même projet ne
   propose que Brouillon et « créer le ticket Jira ».
5. **Réglage** : associer « En recette » à « Implémentée » ; le ticket en « En recette » → la story
   est Implémentée.
6. **Agent** : `set_feature_status` IN_PROGRESS sur une feature liée sans tâches → transition reçue
   par WireMock ; refus WireMock → l'agent reçoit `NO_TRANSITION`, statut inchangé.
7. **Accessibilité** : axe sans violation sur la page de la story et la rubrique de réglage.

## Vérifications unitaires clés

- `StatusMappingTest` (traduction, doublons, repli sur les catégories).
- `JiraStoryTrackerTest` (choix de la transition, détour unique, jamais d'annulation, erreurs).
- `StoryStatusesTest`, `ChangeStatusTest`, `AgentChangeStatusTest`, `TaskSyncTest`,
  `ReconcileStoryStatusesTest`, `ForgetDeletedTicketsTest`.
- Projet non relié : tests existants de `ChangeStatus` inchangés (SC-006).
