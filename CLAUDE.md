# spec-writer

Outil local de rédaction de spécifications : front Angular 22, backend Quarkus 4 (Java 25), SQLite.
La feature en cours est `specs/038-resultat-attendu-suit-jira/` (résultat attendu d'une tâche créée
repris de la description de sa sous-tâche à chaque relecture, `SpecTask.followingJira` appliqué par
`TaskSync.reread`, coupé à 300 caractères avec « … », description vide sans effet), après
`specs/037-retouche-ticket/` (texte d'une story liée sans version retouché sans rédiger :
`TicketTextEditing` (historique V46 `ticket_text_edit`, lien `LOCAL_AHEAD`), routes
`/api/sessions/{id}/ticket-text` (GET, PUT, `push` par `PushTicketText`, `proposals/{pid}`) ; propositions
de l'IA par l'opération `revise-ticket-text` (`ProposeTicketText`, port `TicketTextLlm`, magasin
`TicketTextProposals`, `AcceptTicketText`), routées par `ProposeRevision` quand la version est 0, `done`
porte `proposalKind` ; séance de relecture par passages (`TicketPassages`, arrêts `PASSAGE`, instantané
`interview_spec.ticket_text`, `reviewable` des stories) ; `get_feature` rend `localChanges` ; composant
`sw-ticket-text`), après `specs/036-detection-adr/` (issue #46 : ADR reconnu à sa forme par
`AdrParser.Page` (rubrique Décision et deux marqueurs parmi Contexte, Conséquences, Statut ; un seul
sous un menu d'ADR lu par `AntoraReader.menus`) ; index, readme, sommaire, modèle et `0000` jamais
ADR ; ADR des racines de sources lus par le port `SourceAdrReader` (`LocalSourceAdrs`, parcours de
`LocalSourceTree.Walk`), refs `src:<rootId>/<chemin>`, étape `Step.SOURCES` et choix `SOURCES` de
la réindexation, sorte `ARCHITECTURE` ; jumeaux documentation / sources réunis par `AdrTwins` dans
`ListAdrs` (`origin`, `location`, `alsoIn`), le compteur et `SelectKnowledge`), après
`specs/035-surveillance-tickets/` (tickets liés en travail relus toutes les 2 min par `TicketWatchJob` → `WatchTickets` (lots `issuesByKeys`, lecture complète si la date change), texte comparé `TicketText` (titre + description Markdown) à la référence posée à chaque échange par `TicketReferences` (V45 `ticket_watch`) ; événement SSE `ticket-changed`, réglage `ticketChanges` ; routes `/api/sessions/{id}/ticket-change` (GET, `check`, `integrate`, `take`) ; bandeau `sw-ticket-change-banner` et confirmation avant de rédiger ; lectures des agents par connexion `AgentTicketReads` (V45 `agent_feature_read`), `ticketChanged`/`jiraDiff`, refus `TICKET_CHANGED` de `start_task`/`complete_task` ; conflit à l'envoi avec `jiraDiff`, `ConflictResolution.INTEGRATE`, fusion par l'IA retirée), après `specs/034-tickets-sans-import/` (tickets Jira servis aux agents sans import : `AgentFeatures` résout un UUID ou une clé Jira (story liée, sinon ticket servi de la vue Jira de l'index : premier niveau, label, non repris, statut traduit Prête ou En cours) ; `list_features` rend stories et tickets (`source`, `key`, `sprint`, `trackerStatus`), le sprint en cours d'abord, `sprint=true` ; `get_feature` d'un ticket relu dans Jira, rien de créé ; première écriture d'un agent = `ImportJiraIssue.asIs(key, projectId)` sous verrou par clé, journal `IMPORT_TICKET` (V44) ; « Traiter » dans l'onglet Tickets), après `specs/033-statuts-jira/` (statut d'une story liée = reflet du statut de
son ticket Jira : `ReconcileStoryStatuses` (après chaque synchronisation Jira, à l'ouverture de la
page par `POST /api/sessions/{id}/status/refresh`, dans `get_feature`, à la création et à l'import),
acteur `TRACKER`, statut Jira gardé dans `story_tracker_status` (V43) ; changement par transition
Jira via `StoryStatuses` et le port `StoryTracker` (`JiraStoryTracker`), refus `NO_TRANSITION`,
`JIRA_REFUSED`, rien ne change ; correspondance par projet `project_status_mapping`
(`StatusMapping`, rubrique « Statuts de la story dans Jira »), repli sur les catégories ; story liée
jamais en brouillon, story non liée d'un projet relié (`JiraAccess.linked`) en brouillon seul
(`TICKET_REQUIRED`) ; les tâches font avancer le ticket, jamais reculer ; lien perdu → brouillon),
après `specs/031-sprint-en-cours/` (sprints actifs lus par l'API Agile de Jira à
chaque synchronisation Jira, port `SprintReader` sur `JiraRestClient`, état remplacé dans les tables
V42 `project_sprint`, `ticket_sprint` et `project_sprint_read` (`ProjectSprints`), 404 → `NO_AGILE`,
403 ou aucun tableau → `NO_BOARD`, autre erreur → `SPRINTS_UNREADABLE` non bloquante, état gardé ;
rubrique « Sprint en cours » de l'accueil par `CurrentSprint` et `GET /api/projects/{id}/sprint`,
rangs `SprintRank` ; champ `sprint` de `GET /api/sessions` et de la vue Jira, filtre `sprint=true`,
case partagée par les deux onglets dans `sessionStorage` ; sprint donné à `get_feature` et au
contexte d'écran ; outil `current_sprint` de l'agent conversationnel, `TurnTools.sprint()`, textes
de `SprintDigest`, une lecture par réponse), après `specs/032-statut-story-non-redigee/` (statut
d'implémentation changé depuis la page d'une story sans version par le composant partagé
`sw-implementation-status` ; `StartQuestioning` et `RefreshImportedText` gardés par
`SpecificationLock` ; stories prêtes non rédigées listées aux agents), après
`specs/030-story-technique/` (nature d'une story, `StoryNature` sur `Session`,
V41 : une story technique accepte zéro use case et des cas d'acceptation `SC-00-nn` sans use case,
validateurs paramétrés par la nature ; bloc `<nature-story>` et compétence `nature-story` des cinq
rédactions ; `USE_CASE_REQUIRED` pour une story fonctionnelle sans use case ; types Jira techniques
par projet, `project_technical_issue_type` ; tâches de base `NONE` en mode `REQUIREMENTS`),
après `specs/029-feature-contexte/` (chantier 4 de la refonte UX : feature
d'une story retrouvée par le lien d'Epic du ticket lié (« Epic Link », Epic lu seul même dans un
autre projet Jira, `EpicLookup`) puis par les liens de l'Epic vers Confluence ; page lue hors index
et gardée par version (`feature_page`, V40), choix ou écart dans `story_feature` ; transmise d'office
par `StoryFeatures` à la rédaction et à la conversation, sorte de source `FEATURE`, « Référence » par
défaut ; plusieurs pages : aucune retenue d'office), après `specs/028-agent-partout/` (chantier 3 de la refonte UX : panneau de l'agent
dans la coquille sur tous les écrans du projet ; contexte d'écran déclaré par les pages
(`AgentContext`), résolu par `ResolveScreenContext`, gardé sur le message (V39) ; une conversation
par story, la discussion 011 en devient une ; `/conversation` vue plein écran hors du menu),
après `specs/027-accueil-stories/` (chantier 2 de la refonte UX : accueil « où
j'en suis » sur `/`, conversation sur `/conversation` ; étape et action suivante d'une story par
`StoryProgress` (domaine), servies par `GET /api/sessions` avec `lastActivityAt` ; tickets arrivés
par le filtre `unlinked` de la vue Jira ; page Stories à deux onglets `/stories` et
`/stories/tickets`, redirections de `/sessions` et `/jira` ; vocabulaire story / spécification),
après `specs/026-import-tel-quel/` (premier chantier de la refonte UX : un
ticket Jira importé tel quel en story liée sans version, `ImportJiraIssue.asIs`, texte complet dans
`linked_jira_ticket.imported_text` V38 ; story « pas encore rédigée » (`written` des vues) ;
rédaction par `StartQuestioning`, ticket modifié et `RefreshImportedText` ; la v1 passe le lien en
`LOCAL_AHEAD`), après `specs/025-exploration-documents/` (document coupé ou sans place lu par
un modèle d'exploration : `SelectKnowledge.toExplore`, `ExploreKnowledge` derrière le décorateur
`@Drafting` des quatre opérations qui rédigent, passages vérifiés mot pour mot par `PassageCheck`,
cache `document_exploration` V37 ; outil `explore_document` de l'agent ; modèle d'exploration
qualifié, `ExplorationFingerprint`, `ci/qualify-exploration.sh`, corpus de
`ci/gen-exploration-corpus.py`), après `specs/024-perimetre-jira/` (label de reconnaissance par projet, table V36
`project_jira_label`, labels des tickets dans `ticket_label`, posés à la création et à la reprise
par `JiraLabelling` ; vue Jira filtrée sur le label et sans les terminés, choix en
`sessionStorage` ; périmètre des agents par `JiraScope`, erreur `NOT_IN_JIRA_SCOPE`, `inScope` ;
sous-tâches hors de `SqliteKnowledgeIndex.search` ; tickets supprimés retirés à chaque
synchronisation avec garde-fou `EMPTY_KEYS`, suites par `ForgetDeletedTickets`, `lost_jira_link`),
après `specs/023-statut-fin-tache/` (statut Jira d'arrivée d'une tâche
implémentée réglé par projet, table V35 `project_task_workflow`, rubrique « Suivi des tâches dans
Jira » ; statuts finis comptés terminés à la relecture ; transition directe vers un statut nommé,
jamais une annulation ; la story suit ses tâches par `StoryFollow`, champ `story` des réponses
MCP), après `specs/022-hierarchie-sous-taches/` (vue Jira par tickets du premier
niveau, sous-tâches repliées sous leur parent d'après le lien `PARENT` de `ticket_link` ; type et
ticket parent de chaque tâche dans le MCP, type relu en V34, consigne `branch` de travailler sur la
branche du parent), après `specs/021-interview-specification/` (séance de relecture d'une ou
plusieurs spécifications avec les sachants, sur écran partagé : préparation depuis la page
Spécifications, parcours élément par élément, points rattachés, compte rendu à copier, révision
en une fois par la discussion de la 011, « à reporter » vers les sources de vérité ; tables V30),
après `specs/019-cycle-de-vie-outil/` (Quitter depuis le menu, arrêt propre
commun à Quitter, ⌘Q, Ctrl+C et SIGTERM ; une instance par dossier de données, verrou
`instance.lock` et canal `instance.sock` ; un second lancement ou le Dock de macOS rouvre un onglet),
après `specs/018-premier-lancement-visite/` (assistant de premier lancement
`/premiers-pas/:etape` jusqu'à l'indexation du projet, progression en base V29, installation déjà
utilisée réputée configurée ; visite guidée de 12 arrêts sur le CDK, cibles `data-tour` ; guide
« Installer depuis les sources » du README), après `specs/017-synchro-auto-sources/` (vue Jira lue dans l'index et triée par
date, statut ou état de synchro ; délai de synchronisation automatique par source, réveil par
quarkus-scheduler, bilan de chaque source par différence d'empreintes ; notification du navigateur
des sources mises à jour, flux SSE `/api/events`, un seul onglet), après
`specs/016-confluence-fiabilite-sources/` (Confluence Server / Data
Center comme source de documentation : racines et toute leur descendance, réindexation par numéro
de version ; source, date et fiabilité de chaque extrait transmis au modèle ; niveaux référence,
interprétation, à confirmer ; places réservées aux références ; rubrique « Écarts entre
sources »), après `specs/015-taches-avancement/` (tâches d'une spécification proposées par
le modèle, créées en sous-tâches Jira, suivies par les agents par `next_task`, `start_task`,
`complete_task` ; statut qui suit les tâches ; énoncé de story en tête de la spécification), après
`specs/014-couche-llm-quarkus/` (couche LLM sur les AI Services de
quarkus-langchain4j : agent à outils `@Tool`, adaptateur `ChatModel` à outils terminaux sur le SDK
Copilot, rejeu étendu aux appels d'outils ; renommage du package `dev.specwriter` en `fr.kawamind`),
après `specs/013-perimetre-modules/` (racines de sources du projet, analyse
de périmètre déterministe dans la conversation, propagation Maven et C4, rubrique « Modules
touchés »), après `specs/012-navigation-projet/` (menu en deux blocs « Projet » et
« Application », réglages et connaissance du projet courant, bascule du projet courant, clé Jira par
défaut facultative, écran de session perdue), après `specs/011-discussion-specification/` (« Discuter avec l'IA » sur une
spécification : conversation rattachée, affichée à côté du document, qui propose une nouvelle
version relue par diff), après `specs/010-agent-conversationnel/` (l'outil s'ouvre sur une conversation avec
un agent qui connaît le projet : recherches visibles, réponse en flux citée, incohérences,
rédaction d'une spécification depuis la discussion ; menu Conversation et Spécifications), après
`specs/006-documents-sharepoint/` (dossier SharePoint synchronisé par
OneDrive : Word, Excel, PDF, HTML, motifs d'exclusion, documents relus à la volée), après
`specs/005-reindexation-par-source/` (étapes de l'indexation
indépendantes, réindexation des seules sources choisies), `specs/004-adr-du-projet/`
(compteurs, page des ADR du projet, ADR entier transmis à la génération) et `specs/003-tickets-fermes-cache/` (tickets Jira fermés gardés dans
l'index sans relecture). Elles prolongent `specs/002-projets-contexte-mcp/` (projets, connaissance du projet par
index local de Jira, Antora et Structurizr, suppression locale, Jira paginé, passerelle MCP pour
les agents de code). La conception de la connaissance du projet est dans
`docs/superpowers/specs/2026-11-04-connaissance-du-projet-design.md`. La 002 prolonge `specs/001-local-spec-assistant/`, dont les décisions restent valables.
La constitution est dans `.specify/memory/constitution.md`.

## Boucle de développement (research.md R17)

Pendant le développement, travailler en **dev mode Quarkus piloté par le serveur MCP Quarkus**
(`quarkus-agent`), pas par des cycles `package` puis redémarrage :

1. `quarkus_start` sur le projet, puis `quarkus_status`. Le backend écoute sur
   `http://127.0.0.1:47625`, avec ses données dans `.dev-data/`. LLM rejoué depuis
   `e2e/fixtures/llm`, GitHub et trousseau simulés : aucun compte, aucun AI Credit.
2. TDD : écrire le test, puis le code. Le rechargement à chaud se fait au premier accès HTTP.
3. Tests ciblés par Dev MCP : `quarkus_searchTools`, puis `quarkus_callTool` sur
   `devui-testing_runTest` (`className`, `methodName`). Lire les listes `passing` et `failing` de
   la réponse : les compteurs cumulent tous les lancements depuis le démarrage.
   Exception : les IT qui appellent WireMock (`Jira*IT`, `JiraLinkResourceIT`…) échouent en dev
   mode (« Internal Privoxy Error ») car la JVM de dev reçoit le proxy Maven de `settings.xml`.
   Les lancer sous Maven : `./mvnw -B test -DskipDependencyCheck -Dtest=… -Dsurefire.failIfNoSpecifiedTests=false`.
   Pour joindre un Jira simulé sur la boucle locale depuis le dev mode, le démarrer avec
   `"-Djvm.args=-Dhttp.nonProxyHosts=127.0.0.1|localhost"` ; le jeton Jira (trousseau simulé) est
   perdu à chaque redémarrage du dev mode.
   Même chose pour les règles ArchUnit (`HexagonalArchitectureTest`) : le runner du dev mode ne les
   voit pas (0 test lancé). Préférer `devui-testing_runTest` à `runTests` : la suite complète dépasse
   le délai d'un appel MCP. Les tags `spike` et `eval` sont exclus en dev mode
   (`quarkus.test.exclude-tags`) : l'évaluation appelle le vrai Copilot.
4. Erreurs : `quarkus_logs` et `devui-exceptions_getLastException`. Base : `quarkus-agroal_executeSQL`.
5. Appels d'API : cookie obtenu en échangeant le jeton de l'URL de lancement du journal
   (`POST /api/session-auth`, en-tête `Origin: http://127.0.0.1:47625`). Le cookie survit aux
   rechargements.
6. Front : `npm --prefix frontend start` (`http://localhost:4200`, proxy `/api` vers 47625).

Un redémarrage (`quarkus_restart`) reste nécessaire après une modification du pom ou l'ajout d'une
extension. Ne jamais modifier une migration Flyway déjà appliquée : en ajouter une, ou vider
`.dev-data/`.

**Avant chaque commit** : arrêter le dev mode (`quarkus_stop`), puis lancer `./mvnw -B verify
-DskipDependencyCheck` (JaCoCo, ArchUnit, SpotBugs, PMD, front) et les E2E sur le jar que
`verify` vient de construire (`npm --prefix e2e test`, sans `package` de plus, comme la CI). Le
dev mode ne remplace aucune gate. Le jar de `backend/target/quarkus-app` est reconstruit à chaque
`verify` : ne pas lancer l'outil installé depuis ce dossier pendant un build.

## Pièges de l'environnement

- JDK : `export JAVA_HOME=~/.sdkman/candidates/java/25.0.2.r25-mandrel`. Le JDK par défaut est le
  21, avec lequel le jar ne démarre pas.
- `JAVA_TOOL_OPTIONS` impose un proxy (`127.0.0.1:8118`) dont Java refuse le certificat : lancer
  le dev mode et jbang avec `env -u JAVA_TOOL_OPTIONS`. Le serveur MCP est enregistré ainsi.
- Proxy (T139) : `ProxySettings` applique `https.proxyHost` (donc celui de `JAVA_TOOL_OPTIONS`),
  sinon `HTTPS_PROXY`, au client Jira et au Copilot CLI, sauf boucle locale et exclusions
  `NO_PROXY` / `http.nonProxyHosts`. Le proxy retenu est écrit au démarrage (`Proxy d'entreprise : …`).
- Ports : 47615 pour l'outil installé, 47625 pour le dev mode, 47699 et 47698 pour les E2E (jar
  et WireMock).
- L'IDE compile aussi dans `backend/target/` (ecj) : un test qui échoue sous Maven avec
  « Unresolved compilation problems » tourne sur une classe de l'IDE. Supprimer la classe de
  `target/test-classes` (ou toucher le fichier source) et relancer.
- JaCoCo : `backend/target/jacoco.exec` cumule les lancements successifs, et les `@QuarkusTest`
  n'apportent aucune couverture aux classes de l'application. Un `verify` local peut donc passer
  sur des données anciennes alors que la CI échoue : supprimer `jacoco.exec` avant le `verify`
  qui précède un commit, et couvrir `domain` et `application` par des tests unitaires.
- E2E : `JAVA_HOME` 25 doit aussi être en tête du `PATH` (`export PATH=$JAVA_HOME/bin:$PATH`),
  sinon le jar s'arrête au démarrage.
- Synchronisation automatique (017) : coupée en `%test` (`quarkus.scheduler.enabled=false`) ; en
  `%e2e`, une minute de délai vaut une seconde et le réveil passe toutes les 2 s.
- Assistant de premier lancement (018) : ouvert de lui-même sur une installation vierge, sauf en
  `%e2e` (`specwriter.onboarding.auto-open=false`) ; `us18-premiers-pas` démarre une seconde
  instance sur une base neuve, port 47697. Une installation compte toujours au moins un projet
  (« Projet par défaut ») : l'assistant le renomme au lieu d'en créer un.
- Séances (021) : les ancres du modèle sont des chaînes courtes par position (`USE_CASE:1:4`),
  traduites en codes par `IdentifierAssigner` (schéma strict de Copilot, grammaire déjà à sa
  limite) ; la révision de séance garantit les points tranchés retirés et les reportés ajoutés par
  `InterviewOutcome` (`fromCode`), jamais par le modèle ; le message de séance passe par la
  discussion de la 011 (`conversation_message.interview_id`) ; la route `data.presentation`
  masque le menu et les notifications. Une page Confluence n'est indexée que par sections
  (`ref#…`) : l'empreinte d'une source les agrège.
- Cycle de vie (019) : `SpecWriterMain` (`@QuarkusMain`) est aussi appelé par le dev mode, à chaque
  rechargement à chaud ; le verrou `instance.lock` et le canal `instance.sock` (dossier de données)
  ne sont pris qu'en `LaunchMode.NORMAL` (jar, installeurs, E2E). Une seconde instance E2E a donc
  besoin de son propre dossier de données. Le Dock de macOS n'est relié que si l'outil ouvre le
  navigateur (pas en E2E). Un `@QuarkusTest` qui appelle `POST /api/application/quit` remplace
  `GracefulStop` par `QuarkusMock`, sinon il arrête la JVM des tests.
- Installeurs (`./mvnw -Pdist package`) : le lanceur jpackage passe par le classpath, pas par
  `-jar`. Les `Add-Opens` du manifeste sont donc repris dans `jreleaser.yml`, et la classe
  principale doit y suivre le `Main-Class` du jar. Le runtime jlink n'a que les modules listés :
  relancer `jdeps` (commande dans `jreleaser.yml`) après l'ajout d'une dépendance. La version vient
  du pom sans `-SNAPSHOT` ; sous macOS, jpackage refuse 0.x et reçoit 1.0.0, la version réelle
  étant dans `dist/macos/Info.plist`. Ne pas lancer JReleaser directement sur `jreleaser.yml` : le
  profil `dist` en écrit la version dans `backend/target/`. Tester le `.dmg` sur un dossier de
  données temporaire (`-Dspecwriter.data-dir`), pas sur celui de l'utilisateur.
- Profil `live` (`-Dquarkus.profile=dev,live`) : vrai Copilot et vrai trousseau. Il est réservé
  aux essais manuels du mainteneur.

## Conventions

- Architecture hexagonale (`domain`, `application`, `infrastructure`) sous `fr.kawamind`
  (`backend/src/main/java/fr/kawamind/`), vérifiée par ArchUnit. Les cas d'usage sont câblés dans
  `infrastructure/config/UseCaseProducer`.
- Couche LLM (014) : AI Services de quarkus-langchain4j dans `infrastructure/llm/ai`, consignes
  dans `backend/src/main/resources/prompts/`. L'agent (`AgentAi`, opération `converse-agent`) a quatre
  outils, `search_knowledge`, `explore_document`, `analyze_perimeter` et `current_sprint` (`AgentTools`,
  plafond `SearchCap`) ; la boucle
  appartient au framework, le tour (sources numérotées, étapes, arrêt) à `Converse` par
  `TurnTools`. Un tour se rejoue en plusieurs entrées (`afterTools`, `toolCalls` puis `text`,
  `e2e/fixtures/llm/README.md`). Ajouter une capacité : `CONTRIBUTING.md`.
- Cocher chaque tâche `[X]` dans `tasks.md`, puis commiter par groupe logique. Commits en
  Conventional Commits, en français, fichiers stagés explicitement, sans ligne `Co-Authored-By`.
