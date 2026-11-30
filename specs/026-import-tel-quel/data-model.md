# Modèle de données : import d'un ticket Jira tel quel (026)

## Migration V38 `linked_jira_ticket_imported_text`

```sql
alter table linked_jira_ticket add column imported_text text
  check (imported_text is null or length(imported_text) <= 100000);
```

- Nul pour les liens antérieurs à la 026 et pour les imports avec structuration.
- Écrit à l'import tel quel et à chaque « Reprendre le texte du ticket ».

## Session (inchangée en base)

Story reprise telle quelle, créée par `Session.importedAsIs(id, projectId, need, title, now)` :

| Champ | Valeur |
|---|---|
| `origin` | `JIRA_IMPORT` |
| `state` | `READY_TO_GENERATE` |
| `need` | début du texte du ticket (≤ 10 000), titre en tête si la description seule est trop courte |
| questionnaire | vide |
| versions | aucune |

Transitions :

```
importedAsIs ──StartQuestioning──▶ QUESTIONING ──(réponses / Terminer)──▶ READY_TO_GENERATE
      │                                                                        │
      └───────────────(rien à demander) ───────────────────────────────────────┤
                                                                               ▼
                                                     GenerateSpecification ─▶ GENERATED (v1)
```

## LinkedJiraTicket

| Champ | Import tel quel | Après la v1 |
|---|---|---|
| `linked_version_number` | 0 | 0 (aucune version n'est celle de Jira) |
| `sync_state` | `IN_SYNC` | `LOCAL_AHEAD` |
| `last_known_updated`, empreinte | ceux du ticket à l'import (ou à la reprise du texte) | inchangés |
| `imported_text` | description convertie, entière | inchangé |

## Vues

- `SessionDetail` : + `written` (booléen), + `ticketText` (texte complet si `imported_text`, sinon
  absent), + `ticketChanged` (booléen, story sans version seulement).
- `SessionSummary` (liste) : + `written`.
- `ListedIssue` (vue Jira) : + `written` (null si le ticket n'est pas lié).
- Agents (MCP) `get_feature` : `version: 0` et `written: false` pour une story sans version.
