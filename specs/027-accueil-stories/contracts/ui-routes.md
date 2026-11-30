# Routes de l'interface (027)

| Adresse | Écran | Avant |
|---|---|---|
| `/` | Accueil | Conversation |
| `/conversation` | Nouvelle conversation (accepte `history.state.ask`) | `/` |
| `/conversations/:cid` | Conversation | inchangé |
| `/stories` | Stories, onglet « Stories » | `/sessions` |
| `/stories/tickets` | Stories, onglet « Tickets Jira » | `/jira` |
| `/sessions` | redirection vers `/stories` | liste |
| `/jira` | redirection vers `/stories/tickets` | vue Jira |
| `/sessions/:id`, `/sessions/:id/versions/:n`, `/jira/:key`, `/nouveau` | inchangés | — |

Menu, bloc « Projet » : Accueil, Stories, Conversation, Connaissance du projet, Réglages du projet.
