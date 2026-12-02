# Contrats REST (027)

## `GET /api/sessions` (étendu)

Chaque élément gagne :

```json
{
  "stage": "NOT_WRITTEN",
  "nextAction": "WRITE",
  "lastActivityAt": "2026-11-30T09:00:00Z"
}
```

Liste triée par `lastActivityAt` décroissante. Champs existants inchangés.

## `GET /api/projects/{projectId}/jira-issues` (étendu)

Nouveau paramètre `unlinked` (booléen, défaut `false`) : ne garde que les tickets sans story liée
dans le projet. Combinable avec `labelled`, `done`, `sort`, `dir`, `startAt`, `size`. Réponse
inchangée (`total` compte les tickets filtrés).

Aucune autre route nouvelle ou modifiée.
