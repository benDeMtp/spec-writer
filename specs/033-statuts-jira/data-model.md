# Data Model: Statuts reliés à Jira

## Migration V43__status_mapping.sql

```sql
create table project_status_mapping (
    project_id   text primary key references project(id) on delete cascade,
    ready        text not null,   -- JSON : liste ordonnée de noms de statuts Jira
    in_progress  text not null,
    implemented  text not null,
    updated_at   text not null
);

create table story_tracker_status (
    session_id   text primary key references session(id) on delete cascade,
    issue_key    text not null,
    status       text not null,   -- nom du statut Jira lu
    category     text,            -- new | indeterminate | done
    read_at      text not null
);
```

Aucune colonne existante ne change ; `session.implementation_status` garde son CHECK.

## Domaine

### `StatusMapping` (`domain/session/StatusMapping`)

- `ready`, `inProgress`, `implemented` : `List<String>`, chacune de 0 à 50 noms, 1 à 100 caractères,
  sans doublon dans l'ensemble (comparaison `StatusName.same`) → sinon `VALIDATION_FAILED` qui nomme
  le statut.
- `NONE` : trois listes vides (repli sur les catégories).
- `statusOf(String name, String category)` → `ImplementationStatus` (jamais DRAFT) ; catégorie
  inconnue et nom hors listes → `READY`.
- `target(ImplementationStatus)` → premier nom de la liste, ou vide.

### `TrackerStatus` (`domain/session/TrackerStatus`)

`(String issueKey, String name, String category, Instant readAt)`.

### `ImplementationStatus.Actor`

Ajout de `TRACKER` : toute transition sauf vers DRAFT ; pas de confirmation pour quitter
IMPLEMENTED.

## Ports

- `StatusMappingRepository` : `find(projectId)`, `save(projectId, mapping, now)`, `delete(projectId)`.
- `TrackerStatusRepository` : `find(sessionId)`, `save(sessionId, TrackerStatus)`, `delete(sessionId)`.
- `StoryTracker` : `read(UUID projectId, String key)` → `TrackerStatus` ;
  `move(UUID projectId, String key, ImplementationStatus target, StatusMapping mapping)` →
  `TrackerStatus`. Lève `JIRA_UNREACHABLE`, `JIRA_REFUSED`, `NO_TRANSITION`.

## Règles d'état (story liée)

```text
lecture du ticket (synchro, ouverture, get_feature, création, import)
    → statut = mapping.statusOf(ticket) → Implementation.change(..., TRACKER) → enregistré

changement demandé (USER | AGENT | TASKS-avant)
    → règles Implementation.change(acteur) (sans enregistrer)
    → StoryTracker.move(cible) → TrackerStatus relu
    → statut = mapping.statusOf(relu) → enregistré (TRACKER)
    échec → exception, rien d'enregistré

lien perdu → DRAFT, story_tracker_status supprimé
```

Story non liée, projet relié à Jira : seul DRAFT est accepté (`TICKET_REQUIRED` sinon).
Projet non relié : règles actuelles.

## Nouveaux codes d'erreur

- `TICKET_REQUIRED` (409) : « Créez d'abord le ticket Jira de cette story : ses statuts suivent
  Jira. »
- `NO_TRANSITION` : message élargi aux stories (aujourd'hui : « de la sous-tâche »).
