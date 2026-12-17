# Contrat d'interface : sprint en cours

## Accueil (`/`) : rubrique « Sprint en cours »

La rubrique est une `section` avec `aria-labelledby` et un titre `h2` « Sprint en cours ». Elle se
place en tête de l'accueil, avant « Stories en cours ».

### Un sprint actif

- **Sous-titre :** le nom du sprint, puis « fin le {date} » (date au format `swDate`, en français).
- **Liste :** chaque ticket est un `li`, avec dans l'ordre :
  - la clé, en lien vers la page du ticket (`/jira/{clé}`) ;
  - le titre ;
  - le statut Jira ;
  - l'étape de la story, en texte ;
  - un bouton d'action suivante : « Importer », « Rédiger », « Relire », « Proposer les tâches »…
    Il réutilise les libellés de « Stories en cours ».
- **Tickets terminés :** ils sont en fin de liste, avec la mention « Terminé ».

### Plusieurs sprints actifs

Chaque sprint a un groupe, introduit par un `h3` à son nom.

### Aucun sprint lisible

| `outcome` | Message affiché |
|---|---|
| `AVAILABLE` sans sprint | « Aucun sprint n'est en cours pour ce projet. » |
| `NO_BOARD` | « Le projet n'a pas de tableau Scrum dans Jira. » |
| `NO_AGILE` | « Votre Jira ne gère pas les sprints. » |
| `NOT_READ` | « Les sprints seront lus à la prochaine synchronisation. », suivi d'un lien vers la synchronisation |
| `NO_JIRA` | La rubrique est absente. |

### Pied de rubrique

Le pied indique « Lu le {date} », d'après `readAt`.

## Page Stories (`/stories`, `/stories/tickets`)

### Filtre « Sprint en cours »

- **Forme :** case à cocher « Sprint en cours », placée avec les autres filtres de chaque onglet.
- **Désactivation :** la case est désactivée s'il n'y a aucun sprint actif. Une explication est
  reliée par `aria-describedby`, par exemple « Aucun sprint n'est en cours ».
- **Mémoire :** l'état est gardé dans `sessionStorage`, sous les clés `stories.sprint` et
  `tickets.sprint`.

### Marque de sprint

- **Où :** sur chaque ligne d'une story ou d'un ticket qui appartient à un sprint actif.
- **Forme :** un badge discret, au style du badge de nature (030), dont le texte est le nom du
  sprint.
- **Accessibilité :** le badge est lisible par les lecteurs d'écran, par exemple « Sprint 48 ».

## Accessibilité

- axe ne doit relever aucune violation sur l'accueil et sur les deux onglets.
- Les messages d'absence de sprint sont du texte simple, pas des alertes.
