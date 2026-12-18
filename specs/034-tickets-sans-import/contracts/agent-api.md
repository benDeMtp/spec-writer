# Contrat : API des agents et outils MCP (034)

Authentification et en-têtes inchangés (`Authorization: Bearer`, `X-Agent-Name`,
`X-Agent-Connection`).

## `GET /api/agent/projects/{id}/features[?sprint=true]`

Liste de features ([data-model](../data-model.md#feature-listée-listfeaturesfeature)), ordonnée
sprint d'abord. `sprint=true` : seulement celles du sprint actif.

```json
[
  {"id": "AGD-42", "source": "TICKET", "key": "AGD-42", "title": "Relances des devis",
   "status": "READY", "trackerStatus": "À faire", "latestVersion": 0, "written": false,
   "sprint": "Sprint 12", "updatedAt": "2026-12-18T09:00:00Z"},
  {"id": "0b9c…", "source": "STORY", "key": "AGD-40", "title": "Export", "status": "IN_PROGRESS",
   "trackerStatus": "En cours", "latestVersion": 2, "written": true, "sprint": null,
   "updatedAt": "2026-12-17T16:00:00Z"}
]
```

## `{featureId}` des routes `/api/agent/features/{featureId}…`

UUID d'une story ou clé Jira. Erreurs : `NOT_FOUND` (404), `NOT_IN_JIRA_SCOPE` (403, 024).

| Route | Ticket non importé |
|---|---|
| `GET /features/{id}` | lu sans import ([data-model](../data-model.md#contenu-dune-feature-getfeaturefeaturecontent)) |
| `PUT /features/{id}/status` | import tel quel, puis transition (033) |
| `GET /features/{id}/tasks/next` | import tel quel, puis réponse d'une story sans tâches |
| `POST /features/{id}/tasks/{key}/start`, `/complete` | import tel quel, puis règles actuelles |

Import impossible (Jira injoignable, ticket introuvable) : erreur de l'import (`JIRA_UNREACHABLE`
503, `JIRA_ISSUE_NOT_FOUND` 404…), rien n'est créé.

## Outils MCP

- `featureId` : « Identifiant de la feature (list_features) ou clé Jira du ticket ».
- `list_features` : nouveau paramètre facultatif `sprint` (booléen) ; description : stories et
  tickets à implémenter, `source`, `sprint`, ordre, « traitez d'abord les features du sprint en
  cours » ; liste vide avec `sprint=true` : la raison est ajoutée au texte.
- `get_feature` : clé Jira acceptée ; `source` TICKET : texte du ticket, aucune spécification rédigée.
- Outils d'écriture : « un ticket non importé est importé tel quel à la première écriture ».
