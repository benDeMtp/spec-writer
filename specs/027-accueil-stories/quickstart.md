# Quickstart : valider la 027

Prérequis : jar construit par `verify`, Jira simulé (WireMock E2E) ou dev mode (`quarkus_start`).

## P1. Accueil, stories en cours

1. Créer trois stories : une importée telle quelle (non rédigée), une en questionnaire, une rédigée
   et liée avec une modification acceptée (lien `LOCAL_AHEAD`).
2. Ouvrir `/`. Attendu : les trois, la dernière travaillée en tête, avec « Pas encore rédigée /
   Rédiger la spécification », « En questionnaire / Répondre aux questions », « Modifications à
   envoyer / Envoyer vers Jira ». Chaque action mène au bon écran.

## P2. Accueil, tickets arrivés

1. Jira avec deux tickets du périmètre non repris.
2. Ouvrir `/`. Attendu : section « Tickets arrivés » avec les deux et le total ; « Importer » sur
   l'un en fait une story (aucun appel au modèle) qui passe dans les stories en cours.
3. Jira non configuré : invitation à configurer Jira à la place.

## P3. Demander à l'agent

Taper une question dans « Demander à l'agent… » et l'envoyer. Attendu : `/conversations/:cid`, la
question envoyée, la réponse de l'agent en flux (rejeu).

## P4. Page Stories

`/stories` : chaque story une fois, filtre par étape, recherche ; onglet « Tickets Jira »
(`/stories/tickets`) avec les filtres et le tri de la 024 ; `/sessions` et `/jira` redirigent.

## Gates

`./mvnw -B verify -DskipDependencyCheck`, puis `npm --prefix e2e test` ; `ci/check-eval.sh`.
