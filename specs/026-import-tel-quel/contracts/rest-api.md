# Contrat REST : import d'un ticket Jira tel quel (026)

Routes sous cookie de session ; écritures vérifiées par `Origin`.

## `POST /api/jira/issues/{key}/import` (modifiée)

- Import tel quel : aucun appel au modèle, consentement Copilot non requis (Jira seulement).
- 201 : story créée ; 200 : ticket déjà lié, sa story est rendue.
- Corps : `SessionDetail`, avec `latestVersion: null`, `written: false`, `ticketText`.
- Avertissements (`warnings`) : celui de l’étiquetage 024 en cas d’échec, comme aujourd’hui (l’import reste).
- Erreurs : `JIRA_NOT_CONFIGURED`, `NOT_FOUND` (ticket introuvable), `NOT_IN_JIRA_SCOPE`,
  `IMPORT_UNSTRUCTURABLE` (description et titre trop courts), `JIRA_UNREACHABLE`.

## `POST /api/sessions/{id}/questioning` (nouvelle)

- Lance la rédaction d'une story sans version : premier lot de questions.
- 200 : `SessionDetail` (état `QUESTIONING`, ou `READY_TO_GENERATE` s'il n'y a rien à demander).
- 422 `VALIDATION_FAILED` : la session a déjà des questions ou une version.
- 422 `CONSENT_REQUIRED` : consentement Copilot absent.

## `POST /api/sessions/{id}/ticket-text` (nouvelle)

- Reprend le texte actuel du ticket dans une story sans version.
- 200 : `SessionDetail` mis à jour (`ticketChanged: false`).
- 422 `VALIDATION_FAILED` : la story a déjà une version.
- Erreurs Jira : comme l'import.

## Vues modifiées

- `GET /api/sessions/{id}` : `written`, `ticketText`, `ticketChanged`.
- `GET /api/sessions` : `written` par session.
- `GET /api/jira/issues` : `written` par ticket lié.

## Agents de code : `get_feature`

- Story sans version : `{ title, jiraIssueKey, jiraTicket, version: null, written: false,
  markdown: <texte du ticket>, tasks: [] }`, jamais `NOT_FOUND`.
