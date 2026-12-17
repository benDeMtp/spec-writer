# Contrat d'interface : statut d'une story pas encore rédigée

## API (inchangée)

L'interface s'appuie sur deux appels existants.

### `PUT /api/sessions/{id}/status`

**Corps** : `{ "status": "IMPLEMENTED", "confirmUnlock": false }`

**Réponses** :

| Code | Cas |
|---|---|
| 200 | `ImplementationView`, avec ou sans version. |
| 409 `UNLOCK_CONFIRMATION_REQUIRED` | Pour quitter `IMPLEMENTED`, `confirmUnlock` doit valoir `true`. |
| 409 `STATUS_FOLLOWS_TASKS` | `IN_PROGRESS` ou `IMPLEMENTED` demandé alors que des tâches sont suivies. |

### `GET /api/sessions/{id}/tasks`

`progress.total > 0` signifie que des tâches sont suivies.

## Écritures refusées sur une story `IMPLEMENTED` (nouveau)

Ces deux appels répondent 409 `SPECIFICATION_LOCKED` sur une story `IMPLEMENTED` :
- l'appel de « Rédiger la spécification » (`StartQuestioning`) ;
- l'appel de « Reprendre le texte du ticket » (`RefreshImportedText`).

## Composant `sw-implementation-status`

**Entrées** :
- `session` : `{ id, name, implementationStatus, implementedAt }` ;
- `followsTasks` : booléen.

**Sorties** :
- `changed` : `ImplementationView` enregistré ;
- `announce` : texte « Statut : <libellé> ».

### Rendu

- Un `mat-select` étiqueté « Statut d'implémentation » propose quatre options : Brouillon, Prête,
  En cours, Implémentée.
- Avec des tâches suivies, « En cours » et « Implémentée » sont désactivés. Une aide explique alors
  que les tâches décident du statut.

### Comportement

- **Quitter « Implémentée »** : le dialogue « Rétablir un statut antérieur ? » rappelle la date
  d'implémentation.
  - « Rétablir » enregistre le nouveau statut avec `confirmUnlock: true`.
  - L'annulation remet la valeur enregistrée et n'appelle pas l'API.
- **Erreur** : la valeur enregistrée revient. L'erreur s'affiche en clair dans le bandeau de
  l'application, comme pour les autres actions.

## Page d'une story sans version (`/sessions/:id`, questionnaire ou « pas encore rédigée »)

- Le composant est posé en tête de la page, avant le questionnaire ou l'invitation à rédiger, et
  n'est pas affiché pour une story illisible.
- Le passage à « Implémentée » :
  - affiche le bandeau du verrou ;
  - désactive « Rédiger la spécification », les réponses et « Reprendre le texte du ticket ».
- Sortir d'« Implémentée » réactive ces actions.

## Page d'une version

Rendu et comportement inchangés. Le bloc de statut est remplacé par le composant.
