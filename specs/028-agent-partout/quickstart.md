# Quickstart: L'agent disponible sur tous les écrans (028)

Prérequis : dev mode (`quarkus_start`, LLM rejoué) et `npm --prefix frontend start`, ou les E2E.

1. **Panneau persistant (US1)** : ouvrir une story, cliquer « Agent », poser une question ; aller
   sur Stories : le panneau et la réponse restent. Fermer, recharger la page, rouvrir : même état.
   Échap ferme le panneau et rend le focus au bouton.
2. **Contexte (US2)** : sur `/sessions/<id>/versions/2`, le panneau affiche « L'agent voit : <nom>,
   v2 ». Envoyer « résume cette spécification » : la question porte le contexte dans le fil ; la
   réponse cite `spec:<id>@v2#…`. « Retirer », envoyer : la question part sans contexte.
3. **Ticket hors périmètre** : sur un ticket sans le label du projet, le contexte dit « hors
   périmètre » ; l'agent ne reçoit pas le ticket.
4. **Conversation de story (US3)** : sur une story non rédigée, ouvrir le panneau : conversation
   vide « Story : <nom> » ; envoyer : elle est créée. Aller sur l'accueil puis revenir sur la
   story : même conversation. Historique : elle y figure avec sa story.
5. **Discussion de spécification (US4)** : sur une version, « Discuter avec l'IA » ouvre le
   panneau ; « Proposer une nouvelle version » : la relecture par différences s'affiche à côté du
   document ; accepter crée la version suivante.
6. **Story implémentée** : une question passe ; « Proposer une nouvelle version » est refusé.
7. **Accueil (US5)** : « Demander à l'agent… » ouvre le panneau, la question part, l'accueil reste.
8. **Agrandir / Réduire** : « Agrandir » mène à `/conversations/<id>` sans panneau ; « Réduire »
   revient à la page précédente, panneau ouvert.
9. **Écran étroit** : fenêtre < 1 100 px : le panneau couvre l'écran, focus piégé, Échap ferme.

Gates : `./mvnw -B verify -DskipDependencyCheck`, E2E sur le jar, `ci/check-eval.sh` (évaluation
relancée, R5).
