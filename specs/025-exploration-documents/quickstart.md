# Quickstart: exploration des documents (025)

## Prérequis

- JDK 25 en tête du `PATH` (CLAUDE.md, « Pièges de l'environnement »).
- Le dev mode (`quarkus_start`) avec le LLM rejoué, ou le jar construit par `verify` pour les
  E2E.
- Un document de test plus long que sa part, avec un fait situé après la coupure. Le dossier E2E
  en fournit un, avec « conflit d'agenda » vers la fin (R15).

## P1 — Un document trop long est exploré (US1)

1. Désigner le document par @ dans le besoin, répondre au questionnaire, puis générer.
2. Résultats attendus :
   - la spécification cite le fait de fin de document avec sa section ;
   - l'encart « Documents lus par extraction ciblée » liste le document, avec le modèle et le
     nombre de passages ;
   - aucune mention « document tronqué » n'apparaît.
3. Régénérer sans rien changer : l'encart indique « réutilisée du … ». Le journal ne montre
   aucun appel `explore-document`.
4. Ouvrir la discussion (011) et demander une révision : aucune nouvelle exploration (SC-008).
5. Modifier le document dans le dossier synchronisé, puis régénérer : une nouvelle exploration a
   lieu.

## P2 — Échec d'exploration (US1, scénario 5)

- Faire échouer le rejeu (aucune fixture `explore-document` pour la demande), puis générer.
- Résultats attendus :
  - la génération aboutit ;
  - l'encart affiche « coupé à la fin d'une section : exploration impossible… » ;
  - le document est transmis coupé, comme avant.

## P3 — Outil de l'agent (US2)

- Dans la conversation, demander ce que dit le long document sur les conflits d'agenda.
- Résultats attendus :
  - l'étape « Exploration de <titre> » est visible ;
  - la réponse cite une source `extraction-ciblee`.

## P4 — Modèle d'exploration (US3)

1. Dans Réglages › Copilot, ouvrir « Exploration des documents ».
2. Résultats attendus :
   - les modèles disponibles sont listés avec leur verdict ;
   - seuls les modèles qualifiés sont sélectionnables ;
   - sans choix, l'écran indique « le modèle de la génération est utilisé ».
3. Choisir un modèle qualifié, puis générer : l'encart indique ce modèle.
4. Retirer ce modèle de `available_models` (rejeu ou base de test), puis générer :
   - le modèle de la génération est utilisé ;
   - le repli est signalé dans l'encart et dans les réglages.

## P5 — Qualification du mainteneur (US4, vrai Copilot, mainteneur seul)

```bash
ci/qualify-exploration.sh claude-haiku-5.5
bash ci/check-eval.sh     # signale des qualifications à refaire si la consigne a changé
```

- Résultats attendus :
  - `qualifications.json` contient l'entrée du modèle : mesures, date et empreinte ;
  - l'outil reconstruit montre ce modèle comme qualifié.

## P6 — Qualification locale (US5)

1. Sur un modèle « non qualifié », cliquer sur « Qualifier ce modèle pour l'exploration ».
2. L'écran annonce le nombre de requêtes et attend la confirmation.
3. Après confirmation :
   - la progression s'affiche ;
   - le résultat (score, faits manqués, verdict) apparaît ;
   - il est toujours là après un redémarrage.
4. En E2E, le corpus est réduit à 2 cas, rejoués.

## Gates

- `./mvnw -B verify -DskipDependencyCheck`, puis `npm --prefix e2e test` sur le jar.
- `bash ci/check-eval.sh` : l'empreinte de l'évaluation de la génération change (nouvelle
  consigne, adaptateur LLM). Le mainteneur relance l'évaluation (`-Peval`) avant la fusion (R13).
