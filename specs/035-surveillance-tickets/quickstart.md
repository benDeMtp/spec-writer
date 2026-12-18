# Quickstart : valider la 035

Prérequis : jar construit par `./mvnw -B verify -DskipDependencyCheck` ; E2E par
`npm --prefix e2e test -- us35` (Jira simulé par WireMock, scénarios d'état pour faire changer un
ticket ; cycle de surveillance de 2 s en `%e2e`).

1. **Alerte** : story importée de `WAT-1`, rédaction commencée ; le texte de `WAT-1` change dans le
   simulateur → en moins de 10 s (e2e), la page de la story montre le bandeau, le diff contient la
   ligne ajoutée ; l'accueil montre « Ticket modifié dans Jira ».
2. **Pas d'alerte** : seul le statut de `WAT-1` change → pas de bandeau.
3. **Intégrer** : « Je les intègre moi-même » → bandeau retiré ; un second changement le fait revenir
   avec le diff depuis le second point de départ.
4. **Confirmation** : changement en attente, « Générer la spécification » → boîte de confirmation.
5. **Agent** : connexion A lit `WAT-2` (`get_feature`), le ticket change ; `start_task` de A → 409
   `TICKET_CHANGED` avec le diff ; `get_feature` puis `start_task` → 200.
6. **Conflit** : version locale à envoyer, ticket changé ; « Envoyer vers Jira » → boîte avec le diff
   Jira et trois choix, sans « Fusionner avec l'IA » ; « Je les intègre moi-même » ; nouvel envoi
   sans conflit. `PUT …/jira` avec `AI_MERGE` → 422.
7. axe sans violation sur la page avec bandeau et sur la boîte de conflit.
