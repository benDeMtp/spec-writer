# Contrat : interface (035)

## Bandeau « Le ticket a changé dans Jira »

Pages `sessions/:id` (story pas encore rédigée) et `sessions/:id/versions/:n` (story rédigée),
au-dessus du contenu, `role="region"` nommée « Ticket modifié dans Jira » :

- titre « Le ticket AGD-42 a changé dans Jira » et la date du changement ;
- diff du texte Jira (`sw-unified-diff`, libellé « Changements dans Jira ») ; référence inconnue :
  « L'ancien texte n'est pas connu » et le texte Jira entier ;
- actions : « Reprendre le texte du ticket » (pas rédigée) ou « Reprendre la version Jira »
  (rédigée), et « Je les intègre moi-même » ;
- la page relit le ticket à son ouverture (`check`) et à chaque événement `ticket-changed` de sa
  story ; l'annonce passe par une région `aria-live`.

La bannière existante de la page de questionnaire (« Le ticket a changé dans Jira depuis son
import ») est remplacée par ce bandeau.

## Confirmation de génération

Changement en attente : « Générer la spécification » / « Générer une nouvelle version » ouvrent une
boîte « Le ticket AGD-42 a changé dans Jira » : « Voir les changements » (défile vers le bandeau),
« Générer quand même », « Annuler ».

## Boîte de conflit

Titre « Le ticket a changé dans Jira » ; diff Jira (`sw-unified-diff`, « Changements dans Jira depuis
le dernier échange ») ; « Votre version » dans un `<details>` replié ; boutons « Annuler »,
« Je les intègre moi-même », « Reprendre la version Jira » (avec la mention « structurée par l'IA »),
« Écraser avec ma version ». « Fusionner avec l'IA » disparaît.

## Notifications

Réglages des notifications : case « Tickets modifiés dans Jira » (cochée par défaut). Notification
« AGD-42 a changé dans Jira », corps = titre de la story ; clic → page de la story.

## Accueil et liste des stories

Étape « Ticket modifié dans Jira », action « Voir les changements » (lien vers la story).
