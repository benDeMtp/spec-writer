# Quickstart : sprint en cours

Ces scénarios se vérifient par l'E2E `us31-sprint-en-cours`, qui tourne sur le jar avec WireMock
pour Jira. On peut aussi les dérouler à la main en dev mode, avec un Jira simulé sur la boucle
locale (voir CLAUDE.md, boucle de développement).

## Prérequis

WireMock simule les réponses suivantes :

| Requête | Réponse |
|---|---|
| `GET /rest/agile/1.0/board?projectKeyOrId=SPR&type=scrum` | Un tableau `{ id: 7, name: "SPR board", type: "scrum" }`. |
| `GET /rest/agile/1.0/board/7/sprint?state=active` | Le sprint `{ id: 412, name: "Sprint 48", state: "active", endDate: "2026-12-19T17:00:00.000+01:00" }`. |
| `GET /rest/agile/1.0/board/7/sprint/412/issue?…` | Les clés `SPR-1`, `SPR-2` et `SPR-3`. |
| Recherche de tickets | `SPR-1`, `SPR-2`, `SPR-3`, ainsi que `SPR-4`, qui est hors sprint. |

Le projet courant a Jira configuré sur la clé `SPR`. `SPR-2` est importé tel quel, sans version.
`SPR-3` est lié à une story rédigée.

## 1. Accueil

1. Synchroniser le projet.
2. Ouvrir `/`.
3. **Attendu** :
   - la rubrique « Sprint en cours » montre « Sprint 48 » et sa date de fin ;
   - les tickets apparaissent dans cet ordre : `SPR-1` avec « Importer », `SPR-2` avec « Rédiger »,
     puis `SPR-3` avec son action suivante ;
   - `SPR-4` est absent ;
   - axe ne relève aucune violation.

## 2. Filtre de la page Stories

1. Ouvrir `/stories/tickets` et cocher « Sprint en cours ».
2. **Attendu** : seuls `SPR-1`, `SPR-2` et `SPR-3` restent.
3. Ouvrir `/stories` : le filtre est déjà coché dans cet onglet aussi. Seules les stories de `SPR-2`
   et `SPR-3` restent, chacune avec le badge « Sprint 48 ».
4. Recharger la page. **Attendu** : le filtre est toujours coché.

## 3. Absence de sprint

1. Faire rendre au tableau 7 une liste de sprints actifs vide, puis synchroniser.
2. **Attendu** :
   - l'accueil affiche « Aucun sprint n'est en cours pour ce projet. » ;
   - la case « Sprint en cours » est désactivée, avec son explication.

## 4. Jira sans sprints

1. Faire répondre 404 à `/rest/agile/1.0/board`, puis synchroniser.
2. **Attendu** : l'accueil affiche « Votre Jira ne gère pas les sprints. », sans aucune erreur.

## 5. Jira injoignable pendant la lecture des sprints

1. Faire répondre 500 aux appels Agile, puis synchroniser.
2. **Attendu** :
   - le bilan de synchronisation signale `SPRINTS_UNREADABLE` ;
   - l'accueil garde le sprint lu précédemment, avec sa date « Lu le … ».
