# Research: Statuts reliés à Jira

## R1. Où vit le statut d'une story liée

- **Decision** : `session.implementation_status` reste la valeur lue partout (accueil, page Stories,
  `StoryProgress`, verrou, agents). Pour une story liée, elle devient le **reflet** du statut du
  ticket : chaque lecture du ticket la réconcilie (acteur `TRACKER`). Le statut Jira lu (nom,
  catégorie, date de lecture) est gardé dans une table à part, `story_tracker_status`.
- **Rationale** : une vingtaine de classes et dix fichiers du front lisent ce statut. Le garder comme
  valeur réconciliée évite de les toucher tous et garde les vues rapides, sans appel à Jira pour
  afficher une liste. Une table à part n'élargit pas `LinkedJiraTicket`, dont les nombreuses copies
  (`with…`) ne doivent pas porter un état qui change à chaque lecture.
- **Alternatives** : calculer le statut à la volée depuis l'index (toutes les lectures deviennent
  dépendantes de Jira, et une story sans ligne d'index n'aurait plus de statut) ; colonnes sur
  `linked_jira_ticket` (rejeté pour la raison ci-dessus).

## R2. Traduction statut Jira → statut spec-writer

- **Decision** : objet de domaine `StatusMapping` (listes ordonnées pour READY, IN_PROGRESS,
  IMPLEMENTED ; noms comparés par `StatusName.same`). `statusOf(name, category)` : d'abord la liste
  qui contient le nom, sinon la catégorie (`new` → READY, `indeterminate` → IN_PROGRESS, `done` →
  IMPLEMENTED). Jamais DRAFT. Un nom présent deux fois est refusé à l'enregistrement
  (`VALIDATION_FAILED`, statut nommé). Table `project_status_mapping` (V43), un JSON par liste, comme
  `project_task_workflow` (023).
- **Rationale** : même forme et même rubrique que le réglage 023, que l'utilisateur connaît déjà ;
  domaine pur, testable sans Jira.
- **Alternatives** : une ligne par statut Jira (plus de SQL pour rien) ; réutiliser
  `project_task_workflow` (mélange tâche et story, rejeté par la spec).

## R3. Faire la transition

- **Decision** : port neutre `StoryTracker` (`domain/port`) : `read(projectId, key)` →
  `TrackerStatus(name, category, readAt)` et `move(projectId, key, ImplementationStatus target,
  StatusMapping mapping)` → `TrackerStatus` relu après la transition. Implémentation Jira
  `JiraStoryTracker` dans `application/jira`, sur `IssueTracker` et `JiraAccess` (le point d'accès
  est résolu par projet, comme `TaskDesk.endpoint`).
  - Cible : le premier statut de la liste du statut visé ; sans liste, pour IMPLEMENTED le statut
    d'arrivée de la 023 s'il est réglé, sinon la catégorie (`TaskJira.choose`, transition de
    « completion » d'abord).
  - Déjà dans un statut qui se traduit par la cible : rien n'est envoyé.
  - Transition directe vers la cible, jamais une annulation ; à défaut, un seul détour par une
    transition vers la catégorie « en cours » (comme `StoryFollow.arrive`) quand le ticket est « à
    faire » et la cible plus loin ; sinon `NO_TRANSITION` avec le statut de départ et la cible.
  - Jira injoignable → `JIRA_UNREACHABLE` ; refus → `JIRA_REFUSED`. Rien n'est écrit localement.
  - Affectation au propriétaire du jeton avant de passer « en cours » ou « implémentée », comme
    `TaskJira.assign` (023), sans bloquer.
- **Rationale** : la logique de choix existe et est testée dans `TaskJira` ; on la réutilise
  (méthodes extraites ou appelées) plutôt que de la dupliquer. `Target.Status` de la 023 ne convient
  pas tel quel : son test « déjà fini » renverrait ALREADY pour un retour en arrière.
- **Alternatives** : mettre le port dans `infrastructure` (dépendrait de `JiraAccess`, couche
  application : refusé par ArchUnit) ; enchaîner plusieurs transitions (refusé par 015/023).

## R4. Qui fait bouger le ticket

- **Utilisateur** (`ChangeStatus`) : story liée → `StoryStatuses.change(USER)` : règles actuelles
  (`Implementation.change`, confirmation pour quitter IMPLEMENTED, `STATUS_FOLLOWS_TASKS`), puis
  transition, puis enregistrement du statut relu. Brouillon refusé (`TRANSITION_NOT_ALLOWED`, message
  « une story liée à un ticket ne revient pas en brouillon »).
- **Agent** (`AgentChangeStatus`) : même chemin avec l'acteur AGENT ; `StoryFollow` n'est plus appelé
  pour une feature sans tâches (la transition est le changement lui-même). Le refus de Jira devient
  une erreur rendue à l'agent (aujourd'hui, un échec de `StoryFollow` était seulement signalé).
- **Tâches** (`TaskSync.applyStatus`, `AgentTasks`) : `StoryFollow` garde son rôle **vers l'avant
  seulement** (démarrage, arrivée 023), car une tâche rouverte ne doit pas faire reculer la story
  dans Jira. Après chaque mouvement de tâches, le statut local est **relu et réconcilié** depuis Jira
  au lieu d'être calculé depuis les tâches.
- **Rationale** : Jira est la référence (FR-001) ; les tâches proposent, Jira décide.

## R5. Quand relire le statut du ticket

- **Synchronisation Jira** (`SynchronizeKnowledge.jira`) : après la mise à jour de l'index, crochet
  `statuses.accept(projectId)` → `ReconcileStoryStatuses.run(projectId)` : pour chaque story liée du
  projet, statut lu dans l'index (`status`, `status_category` de l'item TICKET), traduit, réconcilié.
  Aucun appel à Jira de plus.
- **Ouverture de la story** : le front appelle `POST /api/sessions/{id}/status/refresh` après le
  chargement ; relecture directe (`StoryTracker.read`), réconciliation, réponse avec le statut et le
  statut Jira. Échec : 200 avec `stale: true` et le dernier statut connu (FR-003). La page n'attend
  pas cet appel pour s'afficher.
- **Agents** : `get_feature` relit en direct (comme il relit déjà les tâches) ; `list_features` lit
  la valeur réconciliée.
- **Création et import** : `CreateJiraTicket` et `ImportJiraIssue` réconcilient à partir du ticket
  lu (FR-012).
- **Lien perdu** : `ForgetDeletedTickets` remet la story en DRAFT et efface son statut Jira (FR-013).

## R6. Projet relié à Jira et stories non liées

- **Decision** : « relié à Jira » = `JiraAccess.configured()` et une clé Jira effective pour le
  projet. Story non liée d'un projet relié : seul DRAFT est accepté par `ChangeStatus`
  (`TICKET_REQUIRED`, 409, « Créez d'abord le ticket Jira de cette story. ») ; une story non liée
  déjà à un autre statut le garde mais ne peut que revenir en DRAFT. Projet non relié : rien ne
  change.
- **Front** : le sélecteur reçoit `linked` et `trackerLinked` (projet relié) ; story non liée d'un
  projet relié : options Brouillon et « Prête à implémenter : créer le ticket Jira » (ouvre la boîte
  de création existante sur la dernière version, désactivée sans version avec l'explication).

## R7. Réconciliation et verrou

- **Decision** : acteur `TRACKER` dans `ImplementationStatus.Actor` : toutes les transitions sauf
  vers DRAFT, sans confirmation (comme TASKS) ; `implementedAt` posé ou effacé comme aujourd'hui. Le
  verrou suit donc Jira (ticket réouvert → déverrouillé).
- **Journal** : les changements faits par spec-writer dans Jira sont écrits dans
  `agent_access_log` pour les agents (inchangé) et au journal applicatif pour l'utilisateur et les
  tâches (FR-017 : qui, statut Jira de départ et d'arrivée) ; pas de nouvelle table de journal.

## R8. Évaluation LLM

Aucune consigne ni code de `infrastructure/llm` ne change : pas d'évaluation à relancer. La
description de `set_feature_status` dans `mcp/Tools.java` change (refus de Jira possible) ; ce n'est
pas une consigne du modèle de spec-writer.
