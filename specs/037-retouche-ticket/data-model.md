# Data Model: 037 retouche du texte d'un ticket

## LinkedJiraTicket (existant, `domain/jira`)

| Champ | Changement |
|---|---|
| `importedText` | Devient le **texte de travail** du ticket : repris de Jira puis retouché. ≤ 100 000 caractères (inchangé). |
| `syncState` | `textEdited` → `LOCAL_AHEAD` (garde `CONFLICT`). Envoi réussi → `IN_SYNC`. |

Nouvelle transition `textEdited(String text)` : remplace `importedText`, état comme ci-dessus ; ne
change ni `linkedVersionNumber` (0), ni `lastKnownUpdated`, ni `lastKnownDescriptionHash`.
Refusée si la story a une version (texte du ticket figé une fois la spécification rédigée).

Le besoin de la session (`Need`) suit le texte retouché, tronqué à `Need.MAX_LENGTH`.

## TicketTextEdit (nouveau, `domain/jira`) — table `ticket_text_edit` (V46)

| Colonne | Type | Règle |
|---|---|---|
| `id` | TEXT (UUID) | PK |
| `session_id` | TEXT | FK `session(id)` ON DELETE CASCADE |
| `at` | TEXT (instant ISO) | NOT NULL |
| `origin` | TEXT | CHECK IN (`AI`, `MANUAL`, `INTERVIEW`, `JIRA`) |
| `before_text` | TEXT | NOT NULL, ≤ 100 000 |
| `after_text` | TEXT | NOT NULL, 1..100 000 |
| `conversation_id` | TEXT | nullable (origine `AI`) |
| `interview_id` | TEXT | nullable (origine `INTERVIEW`) |

Index `(session_id, at)`. Lecture : les 50 dernières retouches d'une story, de la plus récente à la
plus ancienne.

## TicketTextProposal (nouveau, application, en mémoire)

`id`, `sessionId`, `baseHash` (SHA-256 du texte de départ), `text`, `unifiedDiff`, `summary`,
`origin` (`DISCUSSION` | `INTERVIEW`), `conversationId`, `interviewId`, `createdAt`. TTL 30 min.
Acceptée seulement si `baseHash` = empreinte du texte courant (sinon `STALE_PROPOSAL`).

## InterviewSpec / `interview_spec` (existant, V46)

| Champ | Changement |
|---|---|
| `version` | `0` = texte du ticket (au démarrage) ; ≥ 1 inchangé. |
| `ticket_text` | **Nouveau**, TEXT nullable ≤ 100 000 : instantané du texte relu, posé au démarrage quand `version = 0`. |
| `applied_version` | `0` = révision du texte du ticket acceptée. |

## Passage (nouveau, `domain/interview`, calculé)

`key` (`P-01`…`P-99`), `title` (titre Markdown ou premiers mots, ≤ 80 caractères), `text`.
Découpage : sections sous titres `#`, `##`, `###` (le texte avant le premier titre est un passage) ;
sans titre, paragraphes séparés par une ligne vide. Au plus 99 passages (au-delà, le dernier passage
regroupe la fin).

Arrêt de séance `PASSAGE` ; ancre `Anchor("P-nn", null, null)` ; points `REMARK` / `QUESTION`
seulement.

## Codes d'erreur (nouveaux)

- `STALE_PROPOSAL` : le texte du ticket a changé depuis la proposition ou l'ouverture de l'éditeur.
- `TICKET_TEXT_UNAVAILABLE` : la story n'est pas liée à un ticket, ou a déjà une spécification.
