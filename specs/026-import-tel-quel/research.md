# Recherche : import d'un ticket Jira tel quel (026)

Relevé du code existant fait avant le plan : `ImportJiraIssue`, `Session`, `StartSession`,
`ConcludeQuestionnaire`, `DeleteVersion`, `PushToJira`, `DiscussSpecification`, `GetFeature`,
`ListFeatures`, pages `item-detail`, `questionnaire`, `sessions`, `jira-issues`.

## R1. Une story sans version : la convention de `DeleteVersion`

- **Décision** : une story reprise telle quelle est une session d'origine `JIRA_IMPORT`, à l'état
  `READY_TO_GENERATE`, au questionnaire vide, sans version, liée au ticket avec
  `linked_version_number = 0` (nouvelle fabrique `Session.importedAsIs`).
- **Pourquoi** : c'est déjà l'état d'une session dont on a supprimé la dernière version
  (`DeleteVersion`) ; la génération (`GenerateSpecification`) ne vérifie pas l'état et accepte un
  questionnaire vide ; la page `/sessions/:id` affiche déjà une session sans lot en cours.
- **Écarté** : un nouvel état `NOT_STARTED`. La colonne `session.state` a une contrainte `CHECK`
  (V3) : en SQLite, la changer impose de recréer la table et ses déclencheurs, pour un état que
  l'on déduit sans ambiguïté (aucune version, aucune question, origine `JIRA_IMPORT`).

## R2. « Pas encore rédigée » : un état déduit, exposé une fois

- **Décision** : la vue de session (`SessionDetail`, liste des spécifications) gagne un champ
  `written` (booléen), faux quand la session n'a aucune version. Le front s'en sert pour le
  libellé « Pas encore rédigée » et pour la page de la story ; il ne recalcule rien.
- **Pourquoi** : un seul endroit dit si la story est rédigée ; `latestVersion = null` le dit déjà
  mais aussi après suppression de toutes les versions, cas qui doit lui aussi s'afficher « pas
  encore rédigée » (même situation pour l'utilisateur).

## R3. Le texte complet du ticket

- **Décision** : migration V38, colonne `linked_jira_ticket.imported_text` (texte, au plus 100 000
  caractères, nul pour les liens antérieurs). Elle garde la description convertie en Markdown à
  l'import et à chaque reprise du texte. Le besoin (`session.need`, au plus 10 000 caractères)
  en reçoit le début, la troncature étant annoncée à la rédaction (TRUNCATED) comme aujourd'hui.
- **Pourquoi** : FR-004 (sans perte de texte) ; le texte n'est gardé nulle part ailleurs en
  entier (index : 8 000 caractères au plus).
- **Écarté** : agrandir `session.need` (contrainte `CHECK` en V3, même coût qu'en R1, et le besoin
  borné protège le questionnaire et la génération).

## R4. L'import ne génère plus

- **Décision** : `POST /api/jira/issues/{key}/import` devient l'import tel quel :
  `ImportJiraIssue.asIs(key)`, sans consentement Copilot ni appel au modèle. Le chemin avec
  structuration (`ImportJiraIssue.run`) reste pour la décision « même sujet » des tickets proches
  (`ResolveRelatedIssue`), qui enchaîne sur une modification par l'IA.
- **Correctifs liés** : `existing()` rend la session liée même sans version (sinon un second
  import violerait l'unicité de `linked_jira_ticket.issue_key`) ; la réponse REST n'exige plus de
  version (`latestVersion` nul).
- **Description trop courte** : on garde la règle actuelle (titre puis description ; au-dessous du
  minimum d'un besoin, refus `IMPORT_UNSTRUCTURABLE`, message « La description du ticket est trop
  courte »). Écart avec le cas limite de la spec (« créée avec le seul titre ») : seulement si le
  titre seul suffit à faire un besoin.

## R5. Lancer la rédaction : `StartQuestioning`

- **Décision** : nouveau cas d'usage `StartQuestioning(sessionId)` dans `application.session`
  (accès à `NextBatch`, package-privé) : consentement Copilot, puis premier lot de questions
  déduit du besoin et de la connaissance ; s'il n'y a rien à demander, la session reste prête à
  générer. Route `POST /api/sessions/{id}/questioning`. Refus si la session a déjà des questions
  ou une version (`VALIDATION_FAILED`).
- **Tickets proches** : pas d'étape « tickets proches » pour une story reprise (elle est déjà le
  ticket) ; `FindRelatedIssues` n'est pas appelé.
- **Passer les questions (FR-009a)** : existe déjà, « Terminer le questionnaire »
  (`ConcludeQuestionnaire`, `POST /api/sessions/{id}/conclude`). Rien à construire côté serveur ;
  le bouton reste visible tant qu'un lot est en cours, ce qui couvre le parcours.

## R6. Discuter avec l'IA sur une story sans version

- **Décision** : la discussion 011 exige une version (`DiscussSpecification.requireVersion`). Pour
  une story non rédigée, « Discuter avec l'IA » ouvre une nouvelle conversation de l'agent (010),
  préremplie de « À propos de la story KEY : titre » ; l'agent trouve le ticket par
  `search_knowledge` (index Jira).
- **Pourquoi** : sans nouveau mécanisme ; le chantier 3 (agent disponible partout) reprendra ce
  rattachement.
- **Écarté** : ouvrir la discussion 011 sans version (elle compare et révise une version).

## R7. Ticket modifié depuis l'import

- **Constat** : aujourd'hui un changement du ticket n'est détecté qu'à la poussée vers Jira
  (`PushToJira`), qui exige une version.
- **Décision** : pour une story sans version, la vue compare la date de mise à jour du ticket dans
  l'index Jira (synchronisé automatiquement, 017) à `last_known_updated` du lien : champ
  `ticketChanged` de la vue. L'action « Reprendre le texte du ticket »
  (`POST /api/sessions/{id}/ticket-text`, cas d'usage `RefreshImportedText`) relit le ticket dans
  Jira et met à jour besoin, texte complet, empreinte et date ; refusée dès qu'une version existe
  (la résolution de conflit à la poussée s'applique alors).
- **Écart avec SC-004** : « comme pour une story déjà rédigée » est inexact, une story rédigée ne
  détecte le changement qu'à la poussée ; la story non rédigée le signale dès la synchronisation.

## R8. Première version d'une story liée

- **Décision** : `GenerateSpecification` met le lien Jira à jour quand il crée une version d'une
  session liée (état `LOCAL_AHEAD` ; `linked_version_number` reste 0, aucune version n'étant celle de Jira) : la spécification rédigée est en
  avance sur le ticket, comme après une modification acceptée (`AcceptAiEdit`).
- **Page de spécification** : « Retour au questionnaire » est montré pour une session
  `JIRA_IMPORT` qui a des questions (masqué aujourd'hui pour toute session importée).

## R9. Agents de code (MCP)

- **Décision** : `GetFeature` sur une story sans version rend le titre, la clé Jira, le texte du
  ticket en `markdown`, `version: null` et `written: false`, au lieu de `NOT_FOUND`.
  `ListFeatures` est inchangé : une story n'est exposée qu'une fois prête à implémenter, statut
  qu'une story non rédigée n'a pas.

## R10. Listes

- Liste des spécifications : libellé « Pas encore rédigée » quand `written` est faux ; le lien mène
  à la story (`/sessions/:id`).
- Vue Tickets Jira : la projection `ListedIssue` gagne `written` ; un ticket lié à une story non
  rédigée affiche « Pas encore rédigée » au lieu de l'état de synchronisation (« À jour » ou
  « Spécification plus récente » n'ont pas de sens sans spécification), et « Ouvrir la story ».
