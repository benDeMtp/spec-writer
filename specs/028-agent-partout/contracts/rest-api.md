# Contrat REST (028)

## `POST /api/conversations/{cid}/messages` (modifié)

```json
{ "text": "Quelles règles manquent ?",
  "context": { "kind": "VERSION", "sessionId": "8f1…", "version": 3 } }
```

- `context` facultatif ; `kind` ∈ `STORY` (`sessionId`), `VERSION` (`sessionId`, `version`),
  `JIRA_ISSUE` (`key`).
- 422 `VALIDATION_FAILED` : référence mal formée.
- 404 `NOT_FOUND` : objet absent ou d'un autre projet que la conversation.
- Ticket hors périmètre (024) : 202 comme d'habitude, message gardé avec son contexte ;
  l'agent ne reçoit pas le ticket ; `context.label` finit par « (hors périmètre) ».
- **029** : `withoutContext: true` (contexte retiré dans le panneau) envoie la question sans écran
  ni feature ; refusé (422) avec `context`. La trace porte `withdrawn: true`, sans `kind` ni `ref`.
  Pour `STORY` et `VERSION`, le libellé finit par « · feature : <titre> » quand la story a une
  feature transmise.
- **Changement** : la conversation d'une story implémentée accepte les messages (plus de
  `SPECIFICATION_LOCKED` à l'envoi). La proposition de nouvelle version (`ProposeRevision`) le refuse toujours.

Réponse inchangée : `202 { "questionId", "answerId" }`.

## `GET /api/conversations/{cid}` (modifié)

Chaque message gagne `context` :

```json
{ "id": "…", "role": "USER", "text": "…",
  "context": { "kind": "VERSION", "ref": "8f1…@v3", "label": "Conflits, v3" } }
```

`null` sans contexte et pour les réponses de l'agent.

## `GET /api/projects/{id}/screen-context` (nouveau)

`?kind=VERSION&sessionId=…&version=3` | `?kind=STORY&sessionId=…` | `?kind=JIRA_ISSUE&key=AUR-9`

Rend `{ "kind", "ref", "label", "outOfScope": false }`. C'est le libellé que le panneau affiche
avant l'envoi (FR-007), calculé comme pour le message. Lecture locale seule, ni LLM ni Jira.
Mêmes erreurs 422 / 404.

## `GET /api/sessions/{id}/discussion` (modifié)

Rend la conversation de la story même sans version : `{ "conversationId", "specificationName",
"version": null }`. 204 si la story n'a pas encore de conversation.

## `POST /api/sessions/{id}/discussion` (modifié)

Crée (ou rend) la conversation de la story, avec ou sans version. Le corps `{ "fresh": true }`
crée une nouvelle conversation de story. Ce n'est plus refusé pour une story sans version.

## `GET /api/projects/{id}/conversations` (inchangé)

`specification` (nom, sessionId) dit déjà à quelle story une conversation est rattachée.
