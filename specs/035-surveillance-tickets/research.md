# Research: Surveillance des tickets en travail et conflit par le diff Jira

## R1. Texte comparé, et pas l'empreinte du lien

- **Decision** : la surveillance compare des **textes** : `# <titre>\n\n<description convertie en
  Markdown>` (`WikiMarkup.toMarkdown`), appelé « texte du ticket ». L'empreinte
  `lastKnownDescriptionHash` du lien (wiki brut de `getIssue`) reste le détecteur de conflit de
  `PushToJira`, inchangé.
- **Rationale** : la lecture groupée (`IssueTracker.issuesByKeys`) et l'index rendent la description
  déjà convertie ; le titre fait partie du changement (clarification) ; le diff montré à l'utilisateur
  et aux agents doit être lisible.
- **Alternatives** : comparer l'empreinte du wiki (exige une lecture complète par ticket et par cycle ;
  ignore le titre).

## R2. Où garder la référence

- **Decision** : nouvelle table `ticket_watch` (V45), une ligne par story liée :
  `session_id` (PK, FK `session` en cascade), `issue_key`, `reference_text` (nul : inconnue),
  `reference_updated`, `jira_text`, `jira_updated`, `changed_at` (nul : pas de changement en
  attente), `checked_at`. Port `TicketWatchRepository`.
- **Rationale** : `LinkedJiraTicket` est construit à une dizaine d'endroits ; changer son CHECK
  `sync_state` impose de reconstruire la table. L'état « modifié dans Jira » est porté par
  `changed_at` ; combiné avec `LOCAL_AHEAD` il vaut « en conflit » dans les vues (`StoryProgress`).
- **Alternatives** : colonnes sur `linked_jira_ticket` et nouvel état `JIRA_CHANGED` (reconstruction de
  table, tous les constructeurs touchés).

## R3. Poser la référence à chaque échange

- **Decision** : service `TicketReferences` (application/jira) : `exchanged(sessionId, JiraIssue,
  issueUrl)` écrit `reference_text` = `jira_text` = texte du ticket, `reference_updated` =
  `jira_updated` = date Jira, et efface `changed_at`. Appelé par : `CreateJiraTicket` (après
  création, relecture), `PushToJira` (après écriture, relecture déjà faite ; `takeJira`),
  `ImportJiraIssue.asIs` et `run`, `RefreshImportedText`, et le choix « Je les intègre moi-même ».
- **Rationale** : un seul point d'écriture, appelé là où le lien est déjà mis à jour.

## R4. Tickets en travail et cycle de surveillance

- **Decision** : cas d'usage `WatchTickets` :
  - `worked(now)` : liens dont la story n'est pas IMPLEMENTED et (dernière activité ≤ 24 h, ou
    IN_PROGRESS, ou une tâche tenue (`SpecTask.holder` non nul), ou lue par un agent ≤ 1 h
    (`agent_feature_read.read_at`)) ; triés par activité décroissante, 200 au plus.
  - `tick()` : regroupe les clés par projet Jira (préfixe de la clé), lit par lots de 50
    (`issuesByKeys`) ; pour chaque ticket dont la date diffère de `jira_updated` (ou sans ligne),
    `check` ; Jira injoignable : le lot est sauté.
  - `check(sessionId)` : relit le ticket (`getIssue`), calcule le texte ; sans ligne : référence
    initialisée sans alerte si la date Jira ≤ `lastKnownUpdated` du lien, sinon changement avec
    référence inconnue ; texte = référence → `changed_at` effacé ; texte ≠ référence → `jira_text`,
    `changed_at` (posé s'il était nul) ; un événement est publié quand `jira_text` change.
  - Job `TicketWatchJob` (infrastructure/scheduling, modèle `SourceSyncJob`) :
    `specwriter.jira.watch.every` = `2m` (`%e2e` : `2s`), `delayed` = `30s` (`%e2e` : `1s`).
  - `POST /api/sessions/{id}/ticket-change/check` appelle `check` à l'ouverture d'une page (FR-003).
- **Rationale** : la date de modification évite une lecture complète par ticket et par cycle (SC-004).
- **Alternatives** : relire tout l'index (lent) ; webhooks Jira (exigent une adresse publique).

## R5. Événement et notification

- **Decision** : `AppEvents` gagne `publish(TicketChanged)` (record domaine : id, projectId,
  sessionId, issueKey, title, at) ; `SourceUpdates` devient le flux de tous les événements, nommés
  (`source-updated`, `ticket-changed`) ; même rattrapage par `Last-Event-ID`. Front :
  `AppEventsService` écoute `ticket-changed`, expose un signal du dernier changement (les pages de
  story s'y abonnent), et montre une notification (onglet meneur, permission, réglage
  `ticketChanges`) dont le clic ouvre la story. Réglage : colonne `app_settings.notify_ticket_changes`
  (V45, défaut 1), champ `ticketChanges` de `/api/settings/notifications`.

## R6. Lectures par connexion d'agent

- **Decision** : table `agent_feature_read` (V45) : `connection`, `issue_key` (PK commune),
  `ticket_text`, `read_at`. `GetFeature` l'écrit pour une feature liée ou un ticket (texte du ticket
  lu : `jira_text` connu, ou relu pour un ticket non importé). `AgentTasks.next/start/complete`
  appellent d'abord `WatchTickets.check` (Jira injoignable : ignoré), puis comparent le texte Jira
  connu au texte lu par la connexion : différent → `ticketChanged` vrai, `jiraDiff` ; pour `start` et
  `complete`, refus `TICKET_CHANGED` (409). Sans lecture de la connexion : pas de refus, `ticketChanged`
  = changement en attente côté utilisateur, diff depuis la référence. `get_feature` porte les mêmes
  champs (diff depuis sa lecture précédente) puis enregistre la nouvelle lecture. Purge : lectures de
  plus de 7 jours supprimées au cycle.
- **Rationale** : chaque connexion relit pour elle-même (US3, scénario 4) ; l'import implicite de la
  034 pose la référence au texte du moment, donc un ticket changé entre lecture et écriture est vu
  (US3, scénario 5).

## R7. Conflit à l'envoi, fusion retirée

- **Decision** :
  - `ConflictResolution` : `OVERWRITE`, `TAKE_JIRA`, `INTEGRATE` ; `AI_MERGE` retiré ; une valeur
    inconnue → 400 qui liste les trois.
  - `PushToJira.Conflict` porte `jiraDiff` (référence → texte Jira actuel) et `referenceKnown`.
  - `INTEGRATE` : `ticket.merged(updated, hash)` (LOCAL_AHEAD avec la nouvelle référence Jira) et
    `TicketReferences.exchanged`, rien n'est écrit dans Jira ni dans la story.
  - Supprimés : `MergeRequest`, `LlmClient.mergeConflict`, `SpecificationAi.merge`,
    `UserMessages.merge`, `prompts/merge-conflict.txt`, fixtures `08-jira-merge.json` et
    `llm-replay/10-merge.json`, branche `CONFLICT_MERGE` de `AcceptAiEdit` et paramètres Jira de
    `ProposalStore`. `VersionOrigin.CONFLICT_MERGE` reste (versions déjà enregistrées).
  - Boîte de conflit : diff (`sw-unified-diff`), version locale repliée, trois choix.
  - Bandeau d'une story rédigée : « Reprendre la version Jira » appelle
    `POST /api/sessions/{id}/ticket-change/take` (`PushToJira.takeJira` sans tentative d'envoi).
- **Rationale** : retour utilisateur ; supprimer une consigne n'en modifie aucune autre : pas
  d'évaluation (constitution IV).

## R8. Étape « Ticket modifié dans Jira »

- **Decision** : `StoryProgress.of` reçoit `ticketChanged` vrai aussi pour une story rédigée quand un
  changement est en attente ; avec `LOCAL_AHEAD` → `JIRA_CONFLICT`. `NextAction.REFRESH_TICKET` est
  libellée « Voir les changements » quand la story est rédigée. `StorySummaries` et
  `SessionResource.get` lisent `TicketWatchRepository`.
- **Confirmation de génération** : côté interface seulement (FR-011), sur le bouton de génération de
  la page de questionnaire et la proposition de nouvelle version.
