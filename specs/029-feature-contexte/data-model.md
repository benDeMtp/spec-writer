# Data Model: La feature comme contexte

## Migration V40 (`V40__story_feature.sql`)

### `story_feature` (nouvelle) — la feature d'une story (R4)

| Colonne | Type | Contraintes |
|---|---|---|
| `session_id` | TEXT | PK, `REFERENCES session (id) ON DELETE CASCADE` |
| `mode` | TEXT | NOT NULL, `CHECK (mode IN ('AUTO','CHOSEN','EXCLUDED'))` |
| `state` | TEXT | NOT NULL, `CHECK (state IN ('FOUND','CHOSEN','EXCLUDED','AMBIGUOUS','NONE','UNREADABLE'))` |
| `reason` | TEXT | NULL. Pour `NONE` et `UNREADABLE`, `CHECK (reason IN ('NO_TICKET','NO_EPIC','EPIC_UNREADABLE','NO_PAGE','OTHER_HOST','PAGE_UNREADABLE','CONFLUENCE_NOT_CONFIGURED','JIRA_NOT_CONFIGURED'))` |
| `epic_key` | TEXT | NULL, `[A-Z][A-Z0-9_]+-\d+` |
| `epic_summary` | TEXT | NULL, 255 caractères au plus |
| `page_id` | TEXT | NULL, chiffres seulement |
| `page_title` | TEXT | NULL, 255 caractères au plus |
| `candidates` | TEXT | NULL, JSON `[{pageId,title}]`, 20 au plus |
| `checked_at` | TEXT | NOT NULL, ISO-8601 |

### `feature_page` (nouvelle) — texte lu d'une page de feature (R3, R8)

| Colonne | Type | Contraintes |
|---|---|---|
| `project_id` | TEXT | `REFERENCES project (id) ON DELETE CASCADE` |
| `page_id` | TEXT | chiffres seulement |
| `title` | TEXT | NOT NULL |
| `version` | INTEGER | NOT NULL, `CHECK (version >= 1)` |
| `updated_at` | TEXT | NULL (date de la version dans Confluence) |
| `sections` | TEXT | NOT NULL, JSON `[{anchor,title,text}]`, 600 000 caractères au plus |
| `read_at` | TEXT | NOT NULL |
| `verified_at` | TEXT | NOT NULL (dernière vérification de version réussie) |

La clé primaire est `(project_id, page_id)`.

### `project_source_reliability` (reconstruite) — R5

Même table, avec `FEATURE` en plus dans la contrainte `CHECK (origin IN (...))`. Les lignes sont
recopiées telles quelles.

### `conversation_message` — R9

`ALTER TABLE conversation_message ADD COLUMN context_withdrawn INTEGER NOT NULL DEFAULT 0 CHECK (context_withdrawn IN (0,1));`

## Domaine (`domain/feature`)

- **`FeatureMode`** : `AUTO`, `CHOSEN`, `EXCLUDED`.
- **`FeatureState`** : `FOUND`, `CHOSEN`, `EXCLUDED`, `AMBIGUOUS`, `NONE`, `UNREADABLE`.
  Seuls `FOUND` et `CHOSEN` sont transmissibles.
- **`FeatureReason`** : les valeurs de la colonne `reason`.
- **`FeaturePageRef(pageId, title)`** : `pageId` ne contient que des chiffres.
- **`StoryFeature(sessionId, mode, state, reason, epicKey, epicSummary, page, candidates, checkedAt)`**.
  Fabriques :
  - `found(epic, page)` ;
  - `ambiguous(epic, candidates)` ;
  - `none(reason, epic?)` ;
  - `chosen(page)` ;
  - `excluded()` ;
  - `unreadable(reason, epic?, page)`.

  Règle : en mode `CHOSEN` ou `EXCLUDED`, une nouvelle résolution automatique ne change ni le mode
  ni la page. Seul l'état peut passer de `CHOSEN` à `UNREADABLE` puis revenir.
- **`FeaturePage(projectId, pageId, title, version, updatedAt, sections, readAt, verifiedAt)`** :
  - `text(room)` rend les sections dans l'ordre jusqu'à `room`, avec l'indicateur « coupée » ;
  - `stale(now)` est vrai si `verifiedAt` a plus de 60 s (R8).
- **`SourceOrigin.FEATURE`** (`feature`, « Feature ») : réglable, défaut `REFERENCE`.
- **`ContextTrace`** : nouveau champ `withdrawn` (booléen).

## Ports

- **`IssueTracker`** gagne deux méthodes :
  - `epicOf(endpoint, key)` rend `Optional<EpicRef(key, summary, description)>`. Il suit le lien
    d'Epic, puis le parent Epic, puis le parent d'une sous-tâche (R1).
  - `confluenceLinks(endpoint, epicKey)` rend les URL des liens distants (R2).
- **`ConfluenceClient`** : inchangé. On réutilise `resolve`, `page` et `content`.
- **`StoryFeatureRepository`** : `find(sessionId)`, `save(StoryFeature)`.
- **`FeaturePageRepository`** : `find(projectId, pageId)`, `save(FeaturePage)`.

## Application (`application/feature`)

- **`ResolveStoryFeature`** : `run(sessionId)` applique R1, R2 et R3 selon le mode et rend
  `StoryFeature`. `current(sessionId)` rend la résolution gardée, et en lance une en arrière-plan
  si elle a plus de 5 minutes (R7).
- **`ChooseStoryFeature`** : `choose(sessionId, address | pageId)`, `exclude(sessionId)` et
  `automatic(sessionId)` (R10).
- **`ReadFeaturePage`** : lit la page, avec cache et vérification de version (R3, R8).
- **`StoryFeatures`** (port de lecture pour la rédaction et la conversation) :
  `forStory(session, room)` rend `Optional<FeatureText(ref, title, url, version, updatedAt, level, verified, sections, truncated, fullText)>` (R6).

## Transitions d'état

```text
(aucune ligne) ──ouverture──▶ AUTO / FOUND | AMBIGUOUS | NONE | UNREADABLE
AUTO/AMBIGUOUS ──choix──▶ CHOSEN/CHOSEN
AUTO/* ──écarter──▶ EXCLUDED/EXCLUDED
CHOSEN|EXCLUDED ──revenir à l'automatique──▶ AUTO/(résolution)
CHOSEN/CHOSEN ──page 404/403──▶ CHOSEN/UNREADABLE ──page relue──▶ CHOSEN/CHOSEN
AUTO/FOUND ──Epic changé à la réouverture──▶ AUTO/(résolution)
```
