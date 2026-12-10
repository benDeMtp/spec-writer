# Contrat LLM : Story fonctionnelle ou technique

## Entrée (message utilisateur)

Les opérations `generate-specification`, `edit-specification`, `merge-conflict`,
`structure-imported-text` et `revise-specification` reçoivent, en tête des données :

```text
<nature-story>TECHNICAL</nature-story>
```

(`FUNCTIONAL` pour une story fonctionnelle.) Donnée, jamais consigne : le bloc est construit par
le code à partir de `Session.nature`.

## Consignes

- Nouvelle compétence `prompts/skills/nature-story.md`, incluse par `[skill:nature-story]` dans les
  cinq consignes.
- TECHNICAL :
  - le contenu va dans `summary` et `details` (contexte, réalisé, reste à faire, contraintes,
    décisions) et dans `requirements` (surtout TECHNICAL) ;
  - `useCases` et `scenarios` vides sauf si le besoin, les réponses ou la discussion les
    demandent explicitement ;
  - un cas d'acceptation sans use case : `useCaseIndex: -1` ;
  - `story` : trois parties vides et `assumed` vide (lu comme absent), `splitProposal` vide ;
  - rien d'inventé, sources et hypothèses comme pour une story fonctionnelle.
- FUNCTIONAL : règles actuelles ; `useCaseIndex: -1` interdit.

## Sortie

Schéma JSON inchangé (`LlmSchemas.SPECIFICATION`, `REVISION`). Seul `TASKS` change :
`basisKind` ∈ `MODULE | USE_CASE | NONE`, `NONE` admis seulement quand `<cas-usage>` et
`<modules>` sont vides.

## Correction renvoyée au modèle (`<correction>`)

Inchangée pour FUNCTIONAL. Pour TECHNICAL, plus de violation « au moins un use case » ni « scénario
sans use case » ; restent les violations de structure et de source.

## Rejeu

Fixtures des stories techniques : `userContains: ["<nature-story>TECHNICAL"]` plus un fragment du
besoin ; nommées pour passer avant les fixtures génériques de la même opération (ordre des noms).
