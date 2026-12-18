# Contrats API : statuts reliés à Jira

## Vue du statut (`ImplementationView`)

Réponse de `PUT /api/sessions/{id}/status` et champ `implementation` de `GET /api/sessions/{id}` :

```json
{
  "status": "IN_PROGRESS",
  "implementedAt": null,
  "evolvedFromSessionId": null,
  "tracker": {                      // null si la story n'est pas liée
    "issueKey": "AGD-42",
    "status": "En revue",
    "category": "indeterminate",
    "readAt": "2026-12-18T10:00:00Z",
    "stale": false                  // true : la dernière relecture a échoué
  },
  "trackerLinked": true             // projet relié à Jira (R6)
}
```

## `PUT /api/sessions/{id}/status` `{status, confirmUnlock}`

Inchangé pour un projet non relié. Story liée : transition Jira puis statut relu.

| Cas | Réponse |
|---|---|
| transition faite ou déjà au statut | 200, vue ci-dessus |
| DRAFT sur une story liée | 409 `TRANSITION_NOT_ALLOWED` |
| autre que DRAFT, story non liée d'un projet relié | 409 `TICKET_REQUIRED` |
| aucune transition possible | 409 `NO_TRANSITION` (statut de départ et cible dans le message) |
| refus de Jira | 409 `JIRA_REFUSED` |
| Jira injoignable | 503 `JIRA_UNREACHABLE` |
| quitter IMPLEMENTED sans confirmation | 409 `UNLOCK_CONFIRMATION_REQUIRED` (inchangé) |
| tâches suivies, IN_PROGRESS ou IMPLEMENTED | 409 `STATUS_FOLLOWS_TASKS` (inchangé) |

## `POST /api/sessions/{id}/status/refresh` (nouveau)

Relit le statut du ticket dans Jira et le réconcilie. Toujours 200 avec la vue ; `tracker.stale`
vaut `true` si Jira n'a pas répondu (le dernier statut connu est gardé). Story non liée : vue
inchangée, `tracker: null`. Ne demande pas le consentement Copilot ; demande le consentement Jira
comme toute lecture Jira (428 sinon, le front l'ignore silencieusement).

## Correspondance des statuts : `/api/projects/{id}/status-mapping` (nouveau)

Calquée sur `/api/projects/{id}/task-workflow` (023).

- `GET` → `{ "ready": [..], "inProgress": [..], "implemented": [..], "configured": bool,
  "known": [{ "name", "category", "seen" }] }` (statuts connus de l'index, plus ceux du réglage).
- `PUT` `{ready, inProgress, implemented}` → même vue ; 422 `VALIDATION_FAILED` pour un nom vide,
  trop long ou en double (le message nomme le statut).
- `DELETE` → 204, retour aux catégories.

Enregistrer ou supprimer le réglage réconcilie les stories liées du projet depuis l'index.

## Agents (MCP)

- `set_feature_status` : pour une feature liée, la transition est faite dans Jira ; un refus rend
  `NO_TRANSITION`, `JIRA_REFUSED` (409) ou `SPEC_WRITER_UNAVAILABLE` (503), et rien ne change. Le
  champ `story` de la réponse (023) reste pour les features à tâches ; pour une feature sans tâches,
  il vaut `null` (la transition est le changement lui-même).
- `get_feature` : `status` est relu dans Jira ; nouveau champ `trackerStatus` (nom du statut Jira),
  nul pour une feature non liée.
- `list_features` : `status` est la valeur réconciliée.
