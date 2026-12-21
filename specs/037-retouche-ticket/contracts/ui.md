# Contrat d'interface (037)

## Fiche d'une story pas encore rédigée liée à un ticket (`/stories/:id`)

- Actions : « Modifier le texte », « Discuter avec l'IA », « Envoyer vers Jira » (visible quand le
  texte est en avance ou en conflit), « Rédiger la spécification » (inchangée).
- Mention d'état sous le titre : « Texte retouché, pas encore envoyé dans Jira » quand en avance.
- « Modifier le texte » : éditeur Markdown (zone de texte libellée « Texte du ticket ») avec aperçu,
  boutons « Enregistrer » et « Annuler » ; message d'erreur métier si vide ou si le texte a changé
  entre-temps (« Le texte du ticket a changé depuis l'ouverture de l'éditeur : rechargez-le. »).
- Proposition de l'IA : panneau « Proposition de l'IA » avec le diff (`sw-unified-diff`), le résumé
  et les boutons « Appliquer au texte du ticket » et « Rejeter ».
- « Historique des retouches » (repli fermé par défaut) : date, origine (IA, saisie, séance, Jira),
  diff.
- Envoi : boîte de conflit existante (035) ; « Reprendre la version Jira » demande une confirmation
  quand des retouches n'ont pas été envoyées.
- Story Implémentée : boutons de retouche désactivés avec la raison (verrou existant).
- Ticket modifié dans Jira (035) : « Enregistrer » et « Appliquer » demandent la même confirmation
  qu'avant une rédaction.

## Liste des stories

- La case de sélection pour une séance apparaît aussi sur une story pas encore rédigée liée à un
  ticket.

## Séance de relecture

- Préparation : un ticket apparaît comme « Texte du ticket AURORA-287 » ; pas de liste de points à
  exclure.
- Déroulé : le texte est présenté passage par passage (titre du passage, texte) ; sélectionner un
  passage du texte pour y rattacher une remarque ou une question, comme sur une spécification.
- Fin : « Réviser le texte du ticket » ouvre la proposition par diff ; le compte rendu cite
  « Passage n — titre » et le passage cité.

Accessibilité : WCAG 2.1 AA (libellés, ordre de tabulation, annonces `aria-live` pour la proposition
et l'enregistrement), vérifiée par axe dans l'E2E.
