# Research: Tickets Jira servis aux agents sans import

## R1. Quels tickets sont servis

- **Decision** : la vue Jira de l'index (`ListedIssues.page`) avec
  `IssueFilters(label du projet, done=false, unlinked=true, sprint=<demande>)` donne déjà les tickets
  du premier niveau, non repris, du label, non terminés, avec leur statut, leur catégorie, leur date
  et leur sprint (`SprintRef`). Le statut est traduit par la correspondance effective du projet
  (`ReconcileStoryStatuses.mapping(projectId).statusOf(name, category)`, 033) ; seuls READY et
  IN_PROGRESS sont gardés. Projet sans Jira ou sans clé effective : aucun ticket.
- **Rationale** : même périmètre que l'onglet Tickets et la rubrique « Sprint en cours » ; aucune
  requête nouvelle ; pas d'appel à Jira pour lister.
- **Alternatives** : requête dédiée sur `knowledge_item` (doublon de la logique de la vue, des labels
  et des sous-tâches) ; lecture de Jira à chaque liste (lent, hors ligne impossible).

## R2. Ordre et sprint

- **Decision** : chaque feature (story liée ou ticket) porte le nom du sprint actif qui contient son
  ticket (`ProjectSprints.current(projectId)`, `SprintSnapshot.sprintOf(key)`, comme `get_feature`
  en 031). Ordre : features du sprint d'abord, par rang `SprintRank` puis clé (`CurrentSprint.ORDER`
  : un ticket non repris est `TO_IMPORT`, une story selon `StoryProgress`), puis les autres par
  `updatedAt` décroissant. `sprint=true` ne garde que celles du sprint. La réponse de
  `list_features` reste une liste (compatibilité des passerelles installées) ; quand elle est vide
  avec `sprint=true`, l'outil MCP ajoute la raison (sprints non lus, pas de tableau Agile…), lue par
  `GET /api/projects/{id}/sprint` (031).
- **Rationale** : même ordre que l'accueil (FR-004 de la spec) ; la forme de la réponse ne change pas
  pour les agents existants.
- **Alternatives** : objet `{features, sprintOutcome}` (casse les passerelles déjà installées, qui
  attendent une liste).

## R3. Désigner une feature par une clé Jira

- **Decision** : nouveau cas d'usage `application/agent/AgentFeatures` :
  `Ref resolve(String featureId)` → `Story(UUID)` ou `Ticket(UUID projectId, ListedIssue issue)`.
  - UUID : la story, comme aujourd'hui.
  - Clé `[A-Z][A-Z0-9_]+-\d+` : story liée (`LinkedTicketRepository.findByIssueKey`) si elle existe ;
    sinon le ticket de l'index du projet dont la clé Jira effective est le préfixe de la clé
    (`JiraAccess.effectiveProject`), s'il est servi (R1). Sinon `NOT_FOUND`. Un ticket hors du label
    est `NOT_IN_JIRA_SCOPE` (024).
  - `Tools.id()` accepte les deux formes ; `AgentResource` passe la chaîne au cas d'usage.
- **Rationale** : une seule résolution pour toutes les opérations ; les UUID restent valables.
- **Alternatives** : identifiants de ticket synthétiques (UUID dérivé de la clé) : illisibles pour
  l'agent et pour l'utilisateur.

## R4. Lecture d'un ticket non importé

- **Decision** : `GetFeature` sur un `Ticket` : relit le ticket dans Jira (`GetJiraIssue.read`), le
  convertit comme l'import tel quel (`WikiMarkup.toMarkdown`, titre en tête) et rend une
  `FeatureContent` avec `id` = la clé, `source` = `TICKET`, `version` 0, `written` faux, `status`
  traduit, `trackerStatus`, `sprint`, `jiraTicket` (clé, type, parent), connaissance du projet
  (fiche générale, comme une story sans version), aucune tâche. Jira injoignable : texte de l'index
  (`KnowledgeItem.body`), `readProblem` = `JIRA_UNREACHABLE`. Journalisé `GET_FEATURE` avec la clé.
  Rien n'est écrit.
- **Rationale** : texte complet (l'index coupe à 8000 caractères), même conversion que l'import.

## R5. Écriture : import implicite

- **Decision** : `AgentFeatures.story(agentName, featureId)` rend l'UUID d'une story ; pour un ticket,
  importe tel quel par `ImportJiraIssue.asIs(issueKey, projectId)` (nouvelle surcharge : le projet du
  ticket, pas le projet courant de l'interface), inscrit `IMPORT_TICKET` au journal (agent, projet,
  session, clé dans `task_key`), puis l'opération continue. Appelé par `set_feature_status`,
  `next_task`, `start_task`, `complete_task`. Sérialisé par clé (verrou par clé dans
  `AgentFeatures`) ; `asIs` rend la story existante si le ticket est déjà lié : jamais deux stories.
  Échec de lecture Jira : l'erreur de `asIs` (`JIRA_UNREACHABLE`…) est rendue, rien n'est créé.
- **Rationale** : la story est nécessaire pour le statut (033), les tâches (`spec_task.session_id`)
  et le journal ; l'import tel quel ne coûte rien et ne passe pas par l'IA.
- **Migration** : V44 reconstruit `agent_access_log` pour ajouter `IMPORT_TICKET` à la contrainte
  (SQLite ne modifie pas un CHECK), comme V26.

## R6. Interface

- **Decision** : onglet Tickets (`jira-issues.page.ts`) : ticket non repris → bouton « Traiter »
  (`POST /api/jira/issues/{key}/import`, déjà l'import tel quel de la 026) puis navigation vers
  `/sessions/{id}` ; lien secondaire « Voir le ticket » (`/jira/{key}`). Ticket repris : « Ouvrir la
  story ». Message d'erreur dans la ligne si l'import échoue.
- **Rationale** : la page de la story porte déjà « Rédiger la spécification » et le sélecteur de
  statut (032, 033) ; aucune action en double.

## R7. Descriptions des outils et évaluation

- **Decision** : `list_features` (source, key, sprint, ordre, `sprint=true`), `get_feature` (clé Jira
  acceptée, source TICKET), et les outils d'écriture (« un ticket est importé tel quel à la première
  écriture »). Aucune consigne LLM de spec-writer ne change : pas d'évaluation.
