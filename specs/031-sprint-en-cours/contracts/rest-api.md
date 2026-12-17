# Contrats REST : sprint en cours

## `GET /api/projects/{id}/sprint` (nouveau)

Il renvoie la rubrique « Sprint en cours » de l'accueil pour le projet courant. Il lit seulement
l'état local et n'appelle jamais Jira.

```json
{
  "outcome": "AVAILABLE",
  "readAt": "2026-12-14T08:00:00Z",
  "sprints": [
    {
      "id": 412,
      "name": "Sprint 48",
      "endAt": "2026-12-19T17:00:00Z",
      "items": [
        { "key": "RIS-3010", "title": "…", "status": "À faire", "statusCategory": "new",
          "sessionId": null, "rank": "TO_IMPORT", "step": null, "nextAction": "IMPORT" },
        { "key": "RIS-2970", "title": "…", "status": "En cours", "statusCategory": "indeterminate",
          "sessionId": "…", "rank": "ACTION", "step": "WRITTEN", "nextAction": "PROPOSE_TASKS" }
      ]
    }
  ]
}
```

### Valeurs de `outcome`

| `outcome` | Condition | Contenu |
|---|---|---|
| `AVAILABLE` | Le projet a au moins un tableau Scrum. | `sprints` peut être vide : aucun sprint n'est en cours. |
| `NO_AGILE` | Jira n'a pas Jira Software. | `sprints` est vide. |
| `NO_BOARD` | Le projet n'a aucun tableau Scrum. | `sprints` est vide. |
| `NOT_READ` | Les sprints n'ont jamais été lus. | `readAt` est nul. |
| `NO_JIRA` | Le projet n'a pas de Jira configuré. | L'accueil masque la rubrique. |

### Champs de chaque élément

- **Ordre :** les éléments sont triés par `rank` (research R6), puis par clé numérique.
- **`step` et `nextAction` :** ils reprennent les valeurs de `progress` de `GET /api/sessions`
  (027). Pour un ticket sans story, ils valent `null` et `"IMPORT"`.

## `GET /api/sessions` (étendu)

Chaque élément gagne `sprint: { "id": 412, "name": "Sprint 48" } | null`.

Le champ est non nul seulement si la story est liée à un ticket d'un sprint actif.

## `GET /api/projects/{id}/jira-issues` (vue Jira, étendue)

- **Nouveau paramètre :** `sprint=true`. Il ne garde que les tickets du premier niveau d'un
  sprint actif, et il se combine avec `labelled`, `done` et `unlinked`.
- **Nouveau champ par ligne :** `sprint: { id, name } | null`.
- **Sans sprint actif :** `sprint=true` renvoie une liste vide, avec un statut 200.

## Synchronisation (`IndexationError`)

Une nouvelle erreur non bloquante peut être produite : `kind=JIRA`, `code=SPRINTS_UNREADABLE`.

Son message utilisateur : « Les sprints du projet n'ont pas pu être lus : la dernière information
connue est gardée. »
