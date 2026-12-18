# Contrat UI : statuts reliés à Jira

## Sélecteur `sw-implementation-status`

Nouvelles entrées : `tracker` (vue `tracker` de l'API, ou null) et `trackerLinked` (bool).

- **Story liée** : options Prête à implémenter, En cours, Implémentée (pas Brouillon). Sous le
  sélecteur : « Jira : <statut> » ; si `stale`, « Jira : <statut> — lu le <date>, Jira n'a pas pu
  être relu ». Le changement attend la réponse (sélecteur désactivé pendant l'appel, annonce
  `aria-live` « Mise à jour dans Jira… »). En cas d'erreur, la valeur revient et le bandeau de
  l'application dit la cause (comportement 032 inchangé).
- **Story non liée, projet relié à Jira** : options Brouillon, et « Prête à implémenter : créer le
  ticket Jira » qui émet `createTicket` au lieu d'appeler l'API ; la page ouvre la boîte de création
  existante sur la dernière version. Sans version : l'option est désactivée, avec l'explication
  « Rédigez d'abord une version, ou importez un ticket ».
- **Projet non relié** : inchangé (quatre statuts locaux).
- La confirmation pour quitter Implémentée reste celle de la 032.

## Pages

- Page d'une version (`specification.page`) et page d'une story sans version (`questionnaire.page`) :
  passent `tracker` et `trackerLinked` au sélecteur ; appellent `POST …/status/refresh` après le
  chargement, sans bloquer l'affichage, et mettent à jour la vue.
- Réglages du projet : rubrique « Statuts de la story dans Jira », à côté de « Suivi des tâches dans
  Jira » ; trois listes à choix multiples ordonnées (statuts connus, saisie libre), « Enregistrer »,
  « Revenir aux catégories Jira ». Texte d'aide : le premier statut de chaque liste est celui que
  vise spec-writer ; sans réglage, la catégorie Jira décide.

## Accessibilité

RGAA et axe sans violation : libellés des listes, état `stale` lisible en texte (pas seulement par
une couleur), option désactivée accompagnée de son explication (`aria-describedby`).
