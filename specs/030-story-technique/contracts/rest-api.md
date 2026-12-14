# Contrats REST : Story fonctionnelle ou technique

## Vues (champ ajouté)

- `SessionSummary` (`GET /api/sessions`, accueil, liste des stories) : `nature: "FUNCTIONAL" | "TECHNICAL"`.
- `SessionDetail` (`GET /api/sessions/{id}`) : `nature`.
- MCP `get_feature` (`GET /api/agent/features/{id}`) : `nature`.

## Créer une story

`POST /api/sessions` — corps existant `{ need, name?, attachmentIds? }` + `nature?` (défaut
`FUNCTIONAL`). Valeur inconnue → 400 `VALIDATION_FAILED`.

## Importer un ticket Jira

`POST /api/jira/issues/{key}/import` — inchangé côté requête. La story créée a la nature proposée
(R10) ; la réponse porte `nature`.

## Changer la nature

`PUT /api/sessions/{id}/nature`

```json
{ "nature": "TECHNICAL" }
```

- 200 : `SessionDetail` à jour.
- 400 `VALIDATION_FAILED` : nature absente ou inconnue.
- 404 `SESSION_NOT_FOUND`.
- Les versions existantes ne changent pas.

## Types Jira techniques du projet

`GET /api/projects/{id}/technical-issue-types` → `{ "issueTypes": ["Tâche technique", "Spike"], "available": ["Story", "Bug", "Tâche technique", "Spike"] }`
(`available` : types de l'instance Jira, vide si Jira injoignable ou non configuré).

`PUT /api/projects/{id}/technical-issue-types` `{ "issueTypes": [...] }` → 200 même corps.
400 `VALIDATION_FAILED` : plus de 20 types, type vide ou de plus de 100 caractères. Doublons
retirés sans erreur.

## Erreurs de rédaction

- `USE_CASE_REQUIRED` (422) : rédaction d'une story fonctionnelle refusée faute de use case. Envoyée
  aussi comme événement `error` du flux d'une proposition (`code`, `userMessage`).
- `LLM_INVALID_OUTPUT` (502) : inchangé pour les autres échecs.
