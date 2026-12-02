# Modèle de données : accueil et stories (027)

Aucune migration.

## StoryProgress (domaine, `domain/session`)

Entrées : état de session, numéro de la dernière version (0 si aucune), état de synchro du lien
(nul si non liée), ticket modifié (story liée sans version), lien perdu, statut d'implémentation,
lisible.

| Condition (dans l'ordre) | `StoryStage` | `NextAction` |
|---|---|---|
| illisible | `DAMAGED` | `NONE` |
| implémentation `IMPLEMENTED` | `DONE` | `OPEN` |
| lien perdu (024) | `JIRA_LINK_LOST` | `OPEN` |
| aucune version, ticket modifié | `TICKET_CHANGED` | `REFRESH_TICKET` |
| aucune version, état `QUESTIONING` | `QUESTIONING` | `ANSWER` |
| aucune version, liée (origine Jira) | `NOT_WRITTEN` | `WRITE` |
| aucune version | `READY_TO_GENERATE` | `GENERATE` |
| lien `CONFLICT` | `JIRA_CONFLICT` | `RESOLVE_CONFLICT` |
| lien `LOCAL_AHEAD` | `CHANGES_TO_SEND` | `SEND_TO_JIRA` |
| implémentation `IN_PROGRESS` | `IN_PROGRESS` | `FOLLOW_TASKS` |
| implémentation `READY` | `READY_TO_IMPLEMENT` | `FOLLOW_TASKS` |
| sinon (rédigée) | `WRITTEN` | `REVIEW` |

Une story est « en cours » si son étape n'est ni `DONE` ni `DAMAGED`.

## Libellés et destinations (front)

| `NextAction` | Libellé | Destination |
|---|---|---|
| `WRITE`, `REFRESH_TICKET`, `ANSWER`, `GENERATE` | Rédiger la spécification, Reprendre le texte du ticket, Répondre aux questions, Générer la spécification | `/sessions/:id` |
| `SEND_TO_JIRA`, `RESOLVE_CONFLICT`, `REVIEW`, `FOLLOW_TASKS`, `OPEN` | Envoyer vers Jira, Résoudre l'écart avec Jira, Relire la spécification, Suivre les tâches, Ouvrir | `/sessions/:id/versions/:n` (ou `/sessions/:id` sans version) |

## Vues

- `SessionSummary` : + `stage`, `nextAction`, `lastActivityAt` ; liste triée par
  `lastActivityAt` décroissante.
- `IssueFilters` : + `unlinked` (garde les tickets sans story liée dans le projet).
