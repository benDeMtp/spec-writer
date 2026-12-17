# Quickstart : statut d'une story pas encore rédigée

## Prérequis

- `export JAVA_HOME=~/.sdkman/candidates/java/25.0.2.r25-mandrel PATH=$JAVA_HOME/bin:$PATH`
- Travailler dans le worktree `spec-writer-032`.

## Tests ciblés

### Backend

```bash
env -u JAVA_TOOL_OPTIONS ./mvnw -B -q -pl backend test -DskipDependencyCheck -Dskip.npm -Djacoco.skip=true \
  -Dtest='StartQuestioningTest,RefreshImportedTextTest,HexagonalArchitectureTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
```

Attendu : refus `SPECIFICATION_LOCKED` sur une story implémentée, et les deux cas d'usage présents
dans les écritures gardées.

### Frontend

```bash
npm --prefix frontend test -- implementation-status questionnaire.page specification.page
```

### E2E

```bash
npm --prefix e2e test -- us32
```

Ce scénario se lance après `./mvnw -B verify -DskipDependencyCheck`.

## Vérification manuelle (dev mode)

1. Importer un ticket Jira tel quel (vue Jira, « Importer tel quel »), puis ouvrir la story :
   le sélecteur « Statut d'implémentation » affiche « Brouillon ».
2. Choisir « Implémentée » :
   - le bandeau du verrou apparaît ;
   - « Rédiger la spécification » est désactivé.
3. Sur l'accueil, la story n'est plus parmi les stories en cours. La page Stories la dit
   « Terminée ».
4. Revenir sur la story et choisir « Prête » : le dialogue « Rétablir un statut antérieur ? »
   s'ouvre.
   - Annuler laisse « Implémentée ».
   - « Rétablir » enregistre « Prête » et réactive la rédaction.
5. Le ticket Jira est inchangé.

## Gates avant commit

1. `rm -f backend/target/jacoco.exec`
2. `./mvnw -B verify -DskipDependencyCheck`
3. `npm --prefix e2e test`

Ne pas lancer les E2E pendant que la 031 utilise les ports 47699 et 47698.
