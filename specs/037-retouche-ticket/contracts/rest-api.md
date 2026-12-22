# Contrat REST (037)

Champs et routes ajoutés ; aucun champ retiré. Erreurs au format existant `{code, message}`.

## Texte du ticket d'une story

### `GET /api/sessions/{id}/ticket-text`

```json
{
  "text": "## Contexte\n…",
  "hash": "9f2c…",
  "syncState": "LOCAL_AHEAD",
  "editable": true,
  "edits": [
    { "at": "2026-12-21T10:00:00Z", "origin": "AI", "unifiedDiff": "--- …" }
  ]
}
```

- `editable` : faux si la story a une spécification, n'est pas liée, ou est Implémentée.
- `edits` : 50 dernières retouches, la plus récente d'abord ; `unifiedDiff` entre avant et après.
- 409 `TICKET_TEXT_UNAVAILABLE` si la story n'est pas liée à un ticket ou a une version.

### `PUT /api/sessions/{id}/ticket-text`

Corps `{ "text": "…", "baseHash": "9f2c…" }` → 200 avec la vue ci-dessus.
422 `VALIDATION_FAILED` (vide ou > 100 000), 409 `STALE_PROPOSAL`, 409 `SPECIFICATION_LOCKED`.

### `POST /api/sessions/{id}/ticket-text/push`

Corps `{ "confirm": true, "conflictResolution": null | "OVERWRITE" | "TAKE_JIRA" }`.

- Succès : la vue `ticket-text` (`syncState: "IN_SYNC"`).
- Conflit : 409 `JIRA_CONFLICT` avec le corps existant de la 035 (`jiraDescriptionMarkdown`, `localMarkdown`,
  `jiraUpdated`, `jiraDiff`, `referenceKnown`).
- `TAKE_JIRA` : le texte devient le texte Jira (sans modèle), retouche `JIRA` dans l'historique.

## Propositions de l'IA sur le texte

### `POST /api/conversations/{cid}/proposals` (existant)

Inchangé pour une story rédigée. Pour une story liée sans version, le tour produit une proposition
de texte : l'événement `done` du tour porte `proposalId` et `proposalKind: "TICKET_TEXT"`
(`"SPECIFICATION"` sinon).

### `GET /api/sessions/{id}/ticket-text/proposals/{pid}`

```json
{ "id": "…", "text": "…", "unifiedDiff": "--- Texte actuel\n+++ Proposition\n…", "summary": "…",
  "stale": false, "origin": "DISCUSSION" }
```

404 `NOT_FOUND` si expirée ou inconnue.

### `POST /api/sessions/{id}/ticket-text/proposals/{pid}/accept`

→ vue `ticket-text`. 409 `STALE_PROPOSAL` si le texte a changé depuis la proposition.

### `DELETE /api/sessions/{id}/ticket-text/proposals/{pid}` → 204.

## Séances de relecture (021)

- `GET /api/sessions` : chaque story gagne `reviewable` (booléen) ; la case de sélection suit ce
  champ.
- `POST /api/interviews` : une `SpecChoice` peut désigner une story liée sans version ; `excluded`
  doit être vide.
- `SpecView` : `version: 0` et `ticketText: "…"` (instantané) pour un texte de ticket ; les arrêts
  (`StopView`) ont `kind: "PASSAGE"`, `anchor: "P-03"`, `label: "Passage 3 — Règles de gestion"`.
- Points sur un texte de ticket : origine `REMARK` ou `QUESTION` ; ancre `P-nn` existante.
- `POST /api/interviews/{id}/specs/{sid}/revision` : produit une proposition de texte
  (`proposalKind: "TICKET_TEXT"`).

## Agents (MCP)

- `get_feature` d'une story sans version : `text` = texte retouché ; nouveau champ `localChanges`
  (booléen) vrai quand le texte n'a pas encore été envoyé dans Jira.
