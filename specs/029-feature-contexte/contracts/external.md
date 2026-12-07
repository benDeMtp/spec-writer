# Appels sortants : Jira et Confluence (029)

Lecture seule, avec les comptes et points d'accès déjà configurés (Jira 002, Confluence 016), à
travers les mêmes clients (proxy, TLS, débit `JiraThrottle`).

## Jira (`/rest/api/2`)

| Appel | Quand | Champs lus |
|---|---|---|
| `GET /field` | une fois par point d'accès, gardé en mémoire | `id`, `name`, `schema.custom` (`com.pyxis.greenhopper.jira:gh-epic-link`) |
| `GET /issue/{key}?fields=<epicLink>,parent,issuetype` | résolution (R1), ticket de la story puis son parent si sous-tâche | lien d'Epic, `parent.key`, `parent.fields.issuetype`, `issuetype.subtask` |
| `GET /issue/{epic}?fields=summary,issuetype,description` | résolution, l'Epic seul | titre, type, description |
| `GET /issue/{epic}/remotelink` | résolution (R2) | `object.url`, `object.title`, `application.type` |

- 401 : `JIRA_UNAUTHORIZED` (existant), la story garde sa dernière résolution.
- 403 ou 404 sur l'Epic : `NONE` avec la raison `EPIC_UNREADABLE`.
- Réseau : la dernière résolution est gardée, avec `verified: false` sur la page.

## Confluence (`/rest/api/content`)

| Appel | Quand |
|---|---|
| `resolve(address)` (existant) | adresse `/display/…` d'un lien distant ou d'une description, choix par adresse |
| `page(id)` (existant) | vérification de version avant usage, au plus une fois par minute et par page (R8) |
| `content(id, ref)` (existant) | lecture du texte quand la version a changé ou n'est pas en cache |

## Ce qui n'est pas fait

- Aucune JQL sur le projet des features.
- Rien n'est écrit dans Jira ni dans Confluence.
- L'Epic n'entre ni dans l'index ni dans `ticket_link`.
