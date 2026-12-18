# Quickstart : valider la 034

Prérequis : jar construit par `./mvnw -B verify -DskipDependencyCheck`, E2E par
`npm --prefix e2e test -- us34` (Jira simulé par WireMock, agent par l'API sans `Origin`).

1. **Ticket servi sans import** : ticket `AGD-34` du label, « À faire », jamais importé ;
   `GET /api/agent/projects/{id}/features` → l'élément `{"id": "AGD-34", "source": "TICKET",
   "status": "READY"}` ; aucune story créée.
2. **Lecture par clé** : `GET /api/agent/features/AGD-34` → texte complet du ticket, `written`
   faux, `source` TICKET ; toujours aucune story.
3. **Sprint d'abord** : `AGD-35` dans le sprint actif, `AGD-34` hors sprint et plus récent → `AGD-35`
   en tête avec `sprint` ; `?sprint=true` ne rend que `AGD-35`.
4. **Écriture** : `PUT /api/agent/features/AGD-34/status {"status": "IN_PROGRESS"}` → transition
   dans Jira, story liée créée ; journal : `IMPORT_TICKET` par l'agent ; un second appel ne crée
   pas d'autre story.
5. **Story liée par sa clé** : `GET /api/agent/features/AGD-34` rend maintenant la story
   (`source` STORY), identique à la lecture par son UUID.
6. **Exclus** : sous-tâche, ticket hors label, ticket terminé → absents de la liste ; lecture d'un
   ticket hors label → `NOT_IN_JIRA_SCOPE`.
7. **Interface** : onglet Tickets, « Traiter » sur un ticket non repris → page de la story « pas
   encore rédigée » ; axe sans violation.
