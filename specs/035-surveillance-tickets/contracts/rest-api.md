# Contrat : API de l'interface (035)

## Changement d'un ticket lié

`POST /api/sessions/{id}/ticket-change/check` : relit le ticket tout de suite (FR-003).
`GET /api/sessions/{id}/ticket-change` : dernier état connu, sans appel à Jira.

- 200 :
  ```json
  {"issueKey": "AGD-42", "pending": true, "changedAt": "…", "referenceKnown": true,
   "diff": "--- Référence\n+++ Jira\n@@ …", "jiraText": "# Relances…", "localAhead": false}
  ```
  `pending` faux : pas de changement (les autres champs peuvent être nuls).
- 404 `NOT_FOUND` : story inconnue ou non liée. 503 `JIRA_UNREACHABLE` (check seulement).

`POST /api/sessions/{id}/ticket-change/integrate` : « Je les intègre moi-même » → 200, vue ci-dessus
avec `pending` faux. 409 `NO_TICKET_CHANGE` s'il n'y a rien en attente.

`POST /api/sessions/{id}/ticket-change/take` : « Reprendre la version Jira » d'une story rédigée →
201 `{version}` (consentement Copilot requis : 428 `CONSENT_REQUIRED`). Story pas encore rédigée :
`POST /api/sessions/{id}/ticket-text` (inchangé) avance aussi la référence.

## Envoi vers Jira

`PUT /api/sessions/{id}/jira` : `conflictResolution` ∈ `OVERWRITE`, `TAKE_JIRA`, `INTEGRATE`.
`AI_MERGE` ou autre → 422 `VALIDATION_FAILED` (« OVERWRITE, TAKE_JIRA ou INTEGRATE »).
`INTEGRATE` → 200 `LinkedTicketView` (`syncState` LOCAL_AHEAD). 202 (proposition de fusion) disparaît.

409 `JIRA_CONFLICT` ajoute : `jiraDiff` (référence → Jira, diff unifié) et `referenceKnown`.

## Vues

- `SessionSummary.stage` : `TICKET_CHANGED` aussi pour une story rédigée ; `JIRA_CONFLICT` si en plus
  des modifications locales attendent.
- `SessionDetail.ticketChanged` : vrai aussi pour un changement surveillé.

## Événements (`GET /api/events`)

`event: ticket-changed`, `data: {"id","projectId","sessionId","issueKey","title","at"}`.

## Réglages

`GET/PUT /api/settings/notifications` : `{"sourceUpdates": bool, "ticketChanges": bool}` ;
`ticketChanges` vaut vrai par défaut ; absent d'un PUT : inchangé.
