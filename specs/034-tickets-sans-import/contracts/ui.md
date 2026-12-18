# Contrat : interface (034)

## Onglet « Tickets Jira » (`/stories/tickets`)

Dernière colonne de chaque ticket du premier niveau :

| Ticket | Action principale | Action secondaire |
|---|---|---|
| repris par une story | lien « Ouvrir la story » | — |
| non repris | bouton « Traiter » (`aria-label` « Traiter AGD-42 ») : import tel quel, puis `/sessions/{id}` | lien « Voir le ticket » (`/jira/{key}`) |

Pendant l'import, le bouton est désactivé ; un échec s'affiche dans un `role="alert"` sous le
tableau, avec le message du serveur. Les sous-tâches gardent leur lien vers la fiche du ticket.
