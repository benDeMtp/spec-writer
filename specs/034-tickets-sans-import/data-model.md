# Data Model: Tickets Jira servis aux agents sans import

Aucune table nouvelle. Une migration : **V44** reconstruit `agent_access_log` pour ajouter
l'opération `IMPORT_TICKET` à sa contrainte `CHECK (operation IN (...))` (même méthode que V26 :
table `_new`, copie, `DROP`, `RENAME`, index `agent_access_log_at`).

## AgentOperation (domaine)

- Nouvelle valeur `IMPORT_TICKET` : import tel quel d'un ticket par un agent, à sa première
  écriture. `task_key` porte la clé du ticket, `session_id` la story créée, `project_id` le projet.

## Référence d'une feature (application, `AgentFeatures.Ref`)

| Variante | Champs | Origine |
|---|---|---|
| `Story` | `UUID sessionId` | UUID, ou clé d'un ticket lié à une story |
| `Ticket` | `UUID projectId`, `ListedIssue issue` | clé d'un ticket servi (R1), non repris |

Règles :
- une clé suit le motif `[A-Z][A-Z0-9_]+-\d+` ; un UUID suit le format standard ; autre → `NOT_FOUND` ;
- clé d'un ticket lié → `Story`, même si le ticket n'est plus servi (statut, label) : la story garde
  ses règles actuelles (périmètre 024 compris) ;
- clé d'un ticket non lié : projet dont la clé Jira effective est le préfixe ; ticket servi (premier
  niveau, label, non terminé, statut traduit READY ou IN_PROGRESS) → `Ticket` ; ticket de l'index
  hors label → `NOT_IN_JIRA_SCOPE` ; autre → `NOT_FOUND`.

## Feature listée (`ListFeatures.Feature`)

| Champ | Type | Story | Ticket |
|---|---|---|---|
| `id` | chaîne | UUID | clé Jira |
| `source` | `STORY` \| `TICKET` | `STORY` | `TICKET` |
| `key` | chaîne ou null | clé du ticket lié | clé |
| `title` | chaîne | titre de la version, ou nom | résumé du ticket |
| `status` | `READY` \| `IN_PROGRESS` | statut de la story | statut traduit |
| `trackerStatus` | chaîne ou null | statut Jira (033) | statut Jira |
| `latestVersion` | entier | comme aujourd'hui | 0 |
| `written` | booléen | comme aujourd'hui | faux |
| `sprint` | chaîne ou null | sprint actif du ticket lié | sprint actif |
| `updatedAt` | instant | comme aujourd'hui | date Jira du ticket |

Ordre : sprint d'abord (rang `SprintRank`, puis clé), puis `updatedAt` décroissant.

## Contenu d'une feature (`GetFeature.FeatureContent`)

Nouveau champ `source` (`STORY` | `TICKET`) ; `id` devient une chaîne (UUID ou clé). Pour un ticket :
`version` 0, `written` faux, `markdown` = titre puis texte relu dans Jira, `jiraIssueKey` et
`jiraTicket` renseignés, `tasks` vide, `progress` 0/0, `tracking` `ACTIVE`, `readProblem`
`JIRA_UNREACHABLE` si le texte vient de l'index.
