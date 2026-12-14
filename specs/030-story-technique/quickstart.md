# Quickstart : Story fonctionnelle ou technique

Boucle de développement : dev mode piloté par le MCP Quarkus (CLAUDE.md), LLM rejoué depuis
`e2e/fixtures/llm`.

## Scénarios à valider

1. **Story technique rédigée sans use case** : créer une story « Migrer la CD des modules vers
   GitLab CI » en nature Technique, répondre au questionnaire, générer : la version n'a ni use
   case, ni scénario, ni énoncé de story ; le badge « Technique » est affiché.
2. **Révision qui retire les use cases** : sur une story technique dont la version a des use
   cases, demander dans la discussion de retirer use cases, scénarios et « En tant que… »,
   proposer une nouvelle version : elle s'applique.
3. **Story fonctionnelle protégée** : même demande sur une story fonctionnelle : erreur « Une
   story fonctionnelle garde au moins un use case… » avec « Passer en story technique » ; le
   journal liste les raisons du refus.
4. **Changer la nature** : passer une story en technique puis en fonctionnelle : badge mis à jour,
   versions intactes, confirmation affichée au retour en fonctionnelle.
5. **Import Jira** : régler « Tâche technique » dans les réglages du projet, importer un ticket de
   ce type : la story est technique.
6. **Suite de l'outil** : sur une story technique sans use case : export Markdown sans rubrique
   vide, aperçu Jira, proposition de tâches, préparation d'une séance de relecture.

## Commandes

```bash
./mvnw -B verify -DskipDependencyCheck      # tests, ArchUnit, analyses, front
npm --prefix e2e test                        # E2E sur le jar construit (us30-story-technique)
./mvnw -pl backend verify -Peval             # évaluation LLM, avec l'accord du mainteneur
```
