# Contrat REST (036)

Champs ajoutés seulement ; aucun champ retiré.

## `GET /api/projects/{id}/knowledge/adrs`

Chaque élément de `adrs` gagne :

```json
{
  "origin": "SOURCES",
  "location": "demo-rv/docs/adr/0003-choix-du-cache.md",
  "alsoIn": null
}
```

- `origin` : `DOCUMENTATION` ou `SOURCES`.
- `location` : chemin dans la racine, préfixé du libellé de la racine ; `null` pour la documentation.
- `alsoIn` : pour un ADR de la documentation réuni avec son jumeau des sources, l'emplacement de
  celui-ci ; sinon `null`.
- Un jumeau des sources réuni n'apparaît pas comme élément propre ; `byStatus` ne le compte pas.

## `GET /api/projects/{id}/knowledge`

- `adrs` compte les ADR réunis (sans les jumeaux des sources).
- `sources` (sources indexables) contient `{ "id": "SOURCES", "kind": "SOURCES", "label": "Sources
  du code (ADR)" }` quand le projet a au moins une racine de sources.

## `POST /api/projects/{id}/knowledge/reindex` (005)

`sources` accepte l'identifiant `SOURCES`. Un projet sans racine qui le demande reçoit le refus
existant des identifiants inconnus.

## Indexation (bilan, 017)

Clé de source `SOURCES` dans `source_sync` ; erreurs de source `SOURCE` avec la racine en
`location` (`NOT_FOUND`, `NOT_A_FOLDER`, `ACCESS_DENIED`) ; fichiers ignorés en `WARNING`.
