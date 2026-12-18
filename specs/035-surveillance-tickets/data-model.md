# Data Model: 035

## Migration V45

### `ticket_watch` (nouvelle)

| Colonne | Type | Règle |
|---|---|---|
| `session_id` | TEXT PK | FK `session(id)` ON DELETE CASCADE |
| `issue_key` | TEXT NOT NULL | clé du ticket lié |
| `reference_text` | TEXT | ≤ 100 000 car. ; nul : référence inconnue (lien antérieur) |
| `reference_updated` | TEXT | date Jira de la référence |
| `jira_text` | TEXT | ≤ 100 000 car. ; dernier texte lu dans Jira |
| `jira_updated` | TEXT | date Jira du dernier texte lu |
| `changed_at` | TEXT | nul : pas de changement en attente |
| `checked_at` | TEXT | dernière relecture |

### `agent_feature_read` (nouvelle)

| Colonne | Type | Règle |
|---|---|---|
| `connection` | TEXT NOT NULL | `<pid>-<début ms>` (015) |
| `issue_key` | TEXT NOT NULL | PK (`connection`, `issue_key`) |
| `ticket_text` | TEXT NOT NULL | ≤ 100 000 car. |
| `read_at` | TEXT NOT NULL | index `agent_feature_read_key_at (issue_key, read_at)` |

### `app_settings`

- `notify_ticket_changes INTEGER NOT NULL DEFAULT 1`.

## Domaine

- `TicketWatch(sessionId, issueKey, referenceText, referenceUpdated, jiraText, jiraUpdated, changedAt,
  checkedAt)` (domain/jira) : `pending()` = `changedAt != null` ; `exchanged(text, updated, at)` ;
  `observed(text, updated, at)` → pose ou efface `changedAt` selon `text.equals(referenceText)`.
- `TicketText.of(summary, markdown)` = `"# " + summary + "\n\n" + markdown`, coupé à 100 000.
- `TicketChanged(id, projectId, sessionId, issueKey, title, at)` (domain/sync) : événement.
- `ConflictResolution { OVERWRITE, TAKE_JIRA, INTEGRATE }`.
- `AgentFeatureRead(connection, issueKey, ticketText, readAt)`.

## Ports

- `TicketWatchRepository` : `find(sessionId)`, `save(TicketWatch)`, `all()`.
- `AgentFeatureReads` : `find(connection, key)`, `save(AgentFeatureRead)`, `readSince(key, instant)`,
  `purgeBefore(instant)`.
- `AppEvents` : `publish(SourceUpdated)`, `publish(TicketChanged)`.
- `SettingsRepository` : `ticketChangeNotifications()`, `saveTicketChangeNotifications(boolean)`.

## États vus par l'utilisateur

| Lien | `ticket_watch.changed_at` | Étape |
|---|---|---|
| IN_SYNC | nul | (inchangée) |
| IN_SYNC | posé | Ticket modifié dans Jira |
| LOCAL_AHEAD | posé | Conflit avec Jira |
| CONFLICT | — | Conflit avec Jira (inchangé) |
