# Contrat REST : exploration des documents (025)

Toutes les routes exigent le cookie de session. Les écritures (PUT, POST) vérifient `Origin`,
comme le reste de l'API.

## `GET /api/settings/exploration`

Écart avec le plan : une ressource à part, plutôt qu'un champ de `GET /api/settings`, pour ne pas
alourdir la vue Copilot.

```json
{
  "chosen": "claude-haiku-5.5",
  "effective": "claude-haiku-5.5",
  "fallback": null,
  "fingerprint": "9f2c…",
  "models": [
    { "id": "claude-haiku-5.5", "name": "Claude Haiku 5.5", "verdict": "QUALIFIED",
      "origin": "SHIPPED", "recall": 0.97, "date": "2026-11-28", "requests": 10 },
    { "id": "kimi-k3", "name": "Kimi K3", "verdict": "NONE", "origin": null,
      "recall": null, "date": null, "requests": 10 }
  ]
}
```

- `models` liste les modèles disponibles sur le compte (`available_models`), sauf `auto`.
- `verdict` vaut `QUALIFIED`, `NOT_RELIABLE`, `STALE` ou `NONE`.
- `fallback` vaut `null`, `NOT_SET`, `UNAVAILABLE` ou `NOT_QUALIFIED`. Avec un repli, `effective`
  est le modèle de la génération.
- `requests` est le nombre de requêtes qu'une qualification locale consommerait (R14).

## `PUT /api/settings/exploration/model`

- Corps : `{"model": "claude-haiku-5.5"}`, ou `{"model": null}` pour revenir au modèle de la
  génération.
- 200 : la vue `GET /api/settings/exploration` ci-dessus.
- 422 `MODEL_NOT_QUALIFIED` : le modèle n'est pas qualifié sur l'empreinte en vigueur.
- 422 `MODEL_UNAVAILABLE` : le modèle n'est pas dans les modèles disponibles.

## `POST /api/settings/exploration/qualifications`

- Corps : `{"model": "kimi-k3", "confirmed": true}`.
- 202 : `{"model": "kimi-k3", "requests": 10, "done": 0}`. La qualification démarre.
- 409 `QUALIFICATION_RUNNING` : une qualification est déjà en cours.
- 422 `CONFIRMATION_REQUIRED` : `confirmed` est absent ou faux. Le corps rend `requests`, pour que
  l'écran l'annonce.
- 422 `MODEL_UNAVAILABLE`.

## `GET /api/settings/exploration/qualifications/current`

- 200 :
  - pendant la qualification : `{"model", "requests", "done", "state": "RUNNING"}` ;
  - à la fin : `{"state": "DONE", "result": {verdict, recall, fidelity, anchors, inventions,
    missed}}` ;
  - en cas d'échec : `{"state": "FAILED", "reason"}`.
- 204 : aucune qualification depuis le démarrage.

## Progression

Écart avec le plan : la carte de réglage interroge `GET …/qualifications/current` chaque seconde
pendant la qualification, au lieu d'un événement du flux `/api/events` de la 017. Ce flux ne
porte que les mises à jour de sources, et l'étendre pour une opération rare n'apporte rien.

## Vue d'une version de spécification (`SessionDetail.versions[]`)

- Champ ajouté : `explorations`, au format de `KnowledgeSelection.explorations` (data-model).
  C'est une liste vide quand aucun document n'a été exploré.

## Mentions (`MentionState`)

- Champ ajouté : `explored` (booléen). Pour un document, pas un ADR, en `PARTIAL` ou `NO_ROOM`
  parmi les 4 premiers désignés, hors conversation, il vaut `true` : « sera lu par extraction
  ciblée ». L'état reste `PARTIAL` ou `NO_ROOM`, et `betterModel` reste proposé : un plus grand
  modèle le lirait en entier (008).
