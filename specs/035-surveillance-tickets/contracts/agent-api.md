# Contrat : API des agents et outils MCP (035)

Tous les champs sont ajoutés ; aucun n'est retiré.

## `get_feature` (`GET /api/agent/features/{id}`)

Ajouts : `ticketChanged` (bool), `jiraDiff` (diff unifié ou nul).

- Feature liée ou ticket non repris, connexion qui l'avait déjà lu : `ticketChanged` vrai si le texte
  Jira diffère de sa lecture précédente ; `jiraDiff` = lecture précédente → texte actuel.
- Première lecture de la connexion : `ticketChanged` = changement en attente côté utilisateur,
  `jiraDiff` depuis la référence.
- La lecture est enregistrée (texte du ticket) pour la connexion `X-Agent-Connection`.

## `next_task`, `start_task`, `complete_task`

Ajouts : `ticketChanged`, `jiraDiff` (mêmes règles, sans enregistrer de lecture).

`start_task`, `complete_task` : connexion qui a lu la feature et texte Jira différent →
**409 `TICKET_CHANGED`** :

```json
{"code": "TICKET_CHANGED", "userMessage": "Le ticket AGD-42 a changé dans Jira depuis votre lecture : relisez la feature (get_feature) avant de continuer.",
 "issueKey": "AGD-42", "jiraDiff": "--- Lu\n+++ Jira\n@@ …"}
```

Le ticket est relu dans Jira avant la comparaison ; Jira injoignable : le dernier texte connu sert.

## Descriptions MCP

`get_feature`, `start_task`, `complete_task`, `next_task` : règle « relire la feature après
`TICKET_CHANGED` » ; la passerelle rend le texte du refus suivi du diff.
