# Contrat UI : Story fonctionnelle ou technique

## Badge de nature

- Accueil (ligne d'une story), liste des stories (ligne `.meta`), en-tête de la page
  Spécification et de la page Questionnaire : badge « Technique » pour une story technique ;
  rien pour une story fonctionnelle (le cas courant ne charge pas l'écran).
- Liste des stories : filtre « Nature » (Toutes, Fonctionnelles, Techniques), sur le modèle des
  filtres existants.

## Choisir la nature à la création

Page Besoin : groupe de boutons radio « Nature de la story », « Fonctionnelle » (coché par défaut)
et « Technique », avec une phrase d'aide : « Technique : migration, montée de version, étude… La
spécification décrit le travail sans use case obligatoire. »

## Changer la nature

En-tête de la story (Spécification, Questionnaire) : bouton de menu « Nature : Fonctionnelle ▾ »
→ « Fonctionnelle » / « Technique ». Effet immédiat, annoncé par une région `status` : « La story
est maintenant technique. Les prochaines versions suivront cette nature. »

Passage en fonctionnelle d'une story dont la dernière version n'a pas de use case : boîte de
confirmation « La prochaine version devra contenir des use cases et des scénarios. Demandez-les
dans la discussion avant de proposer une nouvelle version. » (Confirmer / Annuler).

## Spécification sans use case

- Rubriques « Use cases » et « Scénarios d'acceptation » absentes quand elles sont vides.
- Rubrique « Cas d'acceptation » pour les scénarios sans use case (`SC-00-nn`), même composant de
  scénario que les autres.
- Pas d'énoncé de story affiché quand il est absent.

## Erreur USE_CASE_REQUIRED

Panneau de discussion : message de l'erreur, avec un bouton « Passer en story technique » à côté
de « Réessayer ».

## Réglages du projet

Rubrique « Stories techniques » : « Types de ticket Jira importés comme stories techniques »,
liste à cocher des types de l'instance Jira (ou saisie libre si Jira est injoignable),
Enregistrer. Clavier et lecteur d'écran : mêmes motifs que la rubrique « Suivi des tâches dans
Jira ».
