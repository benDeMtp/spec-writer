# Data Model: Stories du sprint en cours

## Domaine

### `domain/sprint/Sprint` (record)

Un sprint actif d'un tableau Scrum.

| Champ | Type | Règle |
|---|---|---|
| `id` | `long` | Identifiant Jira du sprint. |
| `boardId` | `long` | Tableau d'origine. |
| `name` | `String` | Non vide. |
| `startAt` | `Instant` | Peut être nul. |
| `endAt` | `Instant` | Peut être nul : un sprint sans date de fin est affiché sans date. |

### `domain/sprint/SprintOutcome` (enum)

`AVAILABLE`, `NO_AGILE`, `NO_BOARD` (research R3).

### `domain/sprint/SprintSnapshot` (record)

Résultat d'une lecture réussie.

| Champ | Type | Règle |
|---|---|---|
| `outcome` | `SprintOutcome` | Obligatoire. |
| `sprints` | `List<Sprint>` | Vide si `outcome` ≠ `AVAILABLE`. |
| `members` | `Map<Long, Set<String>>` | Clés des tickets par sprint. Copie immuable. |
| `readAt` | `Instant` | Obligatoire. |

Méthode `sprintOf(key)` : premier sprint, par date de fin, qui contient la clé. Un ticket peut
appartenir à deux sprints actifs de tableaux différents.

### `domain/sprint/SprintRank` (enum, ordre de l'accueil)

1. `TO_IMPORT`
2. `TO_WRITE`
3. `ACTION`
4. `FOLLOW`
5. `DONE`

Calculé à partir du ticket et de l'étape de sa story (`StoryProgress`, 027). Les rangs sont
détaillés dans research R6.

### Ports

| Port | Méthode | Rôle |
|---|---|---|
| `domain/port/SprintReader` | `SprintSnapshot read(JiraEndpoint, String projectKey)` | Lève `IssueTrackerException` sur erreur réseau ou 5xx. Le 404 de l'API Agile devient `NO_AGILE`. |
| `domain/port/ProjectSprints` | `void replace(UUID projectId, SprintSnapshot)` | Remplace l'état des sprints du projet. |
| `domain/port/ProjectSprints` | `Optional<SprintSnapshot> current(UUID projectId)` | Vide si les sprints n'ont jamais été lus. |

`ListedIssue` gagne `Sprint sprint` (nul hors sprint). `IssueFilters` gagne `boolean sprint`.

## Persistance (V42__sprints.sql)

```text
project_sprint(project_id TEXT, sprint_id INTEGER, board_id INTEGER, name TEXT NOT NULL,
               start_at TEXT, end_at TEXT, PRIMARY KEY(project_id, sprint_id))
ticket_sprint(project_id TEXT, ticket_key TEXT, sprint_id INTEGER,
              PRIMARY KEY(project_id, ticket_key, sprint_id))
project_sprint_read(project_id TEXT PRIMARY KEY, outcome TEXT NOT NULL, read_at TEXT NOT NULL)
```

- La suppression d'un projet supprime ses lignes, comme pour les autres tables par projet.
- `replace` s'exécute en une transaction : DELETE des trois tables pour le projet, puis INSERT.

## Transitions

- **Lecture réussie** : l'état des sprints est remplacé et `read_at` est mis à jour.
- **Lecture en erreur** : l'état est inchangé et une `IndexationError(JIRA, SPRINTS_UNREADABLE)`,
  non bloquante, est produite.
- **Fin d'un sprint dans Jira** : à la lecture suivante, le sprint n'est plus actif. Il disparaît de
  `project_sprint`, et ses tickets reportés sont rattachés au sprint suivant dès que celui-ci est
  démarré.
