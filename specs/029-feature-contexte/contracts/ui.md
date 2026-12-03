# Contrat d'interface : feature d'une story (029)

## `sw-story-feature`

Placé sous le titre de la story, sur la page de la story (questionnaire, story non rédigée de la
026) et sur la page de spécification d'une version.

| État | Affichage | Actions |
|---|---|---|
| `FOUND` | « Feature : <titre> » (lien vers la page, nouvel onglet), « par l'Epic <KEY> · <titre> » (lien), « version du <date> » | menu « Changer de page », « Écarter » |
| `CHOSEN` | « Feature : <titre> » · « choisie » · date | « Changer de page », « Écarter », « Revenir à l'automatique » |
| `AMBIGUOUS` | « Plusieurs pages possibles pour l'Epic <KEY> » et la liste des candidates en boutons | un clic choisit |
| `NONE` | phrase de la raison (ci-dessous) | « Choisir une page » |
| `UNREADABLE` | « La page <titre> n'est plus lisible (supprimée ou protégée). Rien n'est transmis. » | « Choisir une autre page », « Écarter » |
| `EXCLUDED` | « Feature écartée : rien n'est transmis. » | « Revenir à l'automatique », « Choisir une page » |
| page non vérifiée | ajout « (non vérifiée : Confluence injoignable) » | — |
| `refreshing` | indicateur discret « vérification… » sans masquer le reste | — |

Raisons de `NONE` :

| Raison | Phrase |
|---|---|
| `NO_TICKET` | « La story n'est liée à aucun ticket Jira. » |
| `NO_EPIC` | « Le ticket <KEY> n'est rattaché à aucun Epic. » |
| `EPIC_UNREADABLE` | « L'Epic <KEY> ne peut pas être lu avec votre compte Jira. » |
| `NO_PAGE` | « L'Epic <KEY> ne pointe vers aucune page Confluence. » (lien vers l'Epic) |
| `OTHER_HOST` | « L'Epic <KEY> pointe vers une page d'un autre serveur Confluence. » |
| `CONFLUENCE_NOT_CONFIGURED` | « Confluence n'est pas configuré. » (lien vers la Configuration) |
| `JIRA_NOT_CONFIGURED` | « Jira n'est pas configuré. » (lien vers la Configuration) |

**Boîte « Choisir la page de la feature »** (`role="dialog"`, `cdkTrapFocus`, Échap ferme) :
- un champ « Adresse de la page Confluence » ;
- les candidates s'il y en a ;
- une recherche « Chercher dans les pages du projet » (suggestions de mentions filtrées sur
  Confluence) ;
- les boutons « Choisir » et « Annuler ».

Les erreurs de la 016 s'affichent sous le champ (`aria-describedby`).

**Accessibilité** :
- la région porte `aria-label="Feature de la story"` ;
- les changements d'état sont annoncés par une zone `aria-live="polite"` ;
- les liens externes indiquent « (nouvel onglet) ».

## Panneau de l'agent (028)

- La ligne « L'agent voit » reprend le libellé du serveur, qui finit par « · feature : <titre> »
  quand la feature est transmise.
- « Retirer » envoie `withoutContext: true` : ni l'écran ni la feature ne partent.

## Réglages du projet, fiabilité (016)

Une ligne de plus, « Feature », dans la rubrique « Fiabilité des sources ». Elle est à « Référence »
par défaut, avec les mêmes niveaux que les autres.
