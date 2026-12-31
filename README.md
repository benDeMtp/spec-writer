# spec-writer

spec-writer aide à passer d'un besoin écrit en quelques phrases à une spécification exploitable.
L'outil pose les questions qui manquent, une à une et avec leur justification, puis rédige les use
cases et leurs scénarios d'acceptation au format « En tant que / Étant donné / Quand / Alors ».
Chaque élément renvoie à ce qui l'a fait naître : un extrait du besoin, une réponse, ou une
hypothèse signalée comme telle.

L'outil tourne sur votre poste. Il s'ouvre dans votre navigateur, à l'adresse
`http://127.0.0.1:47615`, et ne répond qu'à cette machine, sur un accueil qui dit où en sont vos
stories et ce qu'il reste à faire (voir [Accueil et stories](#accueil-et-stories)), avec une
question à poser à un agent qui connaît le projet courant (voir
[Converser avec l'agent](#converser-avec-lagent)). Il sait aussi :

- reprendre une session interrompue, revenir sur une réponse, comparer les versions ;
- exporter une version en Markdown ;
- créer un ticket Jira à partir d'une spécification, ou faire évoluer avec l'IA un ticket existant,
  puis renvoyer la mise à jour en signalant tout conflit ;
- chercher à la fois dans vos spécifications et dans Jira, par pages de 25 ;
- ranger les spécifications par projet, chacun avec sa connaissance : tickets Jira, documentation
  Antora, documents Word, Excel, PDF et HTML d'un dossier SharePoint synchronisé, et modèle
  d'architecture Structurizr ;
- supprimer une version ou une spécification sans toucher à Jira ;
- suivre le statut d'implémentation, et donner aux agents de code (Claude Code, Copilot, Cursor)
  les features à implémenter.

## Prérequis

- **GitHub Copilot** : un abonnement Copilot actif. Si votre compte dépend d'une organisation,
  elle doit autoriser l'usage de Copilot hors de l'IDE (politique « Copilot CLI » dans les
  réglages Copilot de l'organisation). Sans cela, la connexion aboutit mais aucun modèle n'est
  proposé.
- **Copilot CLI de GitHub, version 1.0.105 ou plus récente**, installé sur le poste. spec-writer
  s'en sert pour dialoguer avec Copilot ; il ne l'embarque pas, car certains de ses composants ne
  peuvent pas être redistribués. Pour l'installer :
  - macOS ou Linux avec Homebrew : `brew install --cask copilot-cli` ;
  - avec Node.js, sur les trois OS : `npm install -g @github/copilot`.

  Pour vérifier la version : `copilot --version`. Pour la mettre à jour : `copilot update`, ou
  `brew upgrade --cask copilot-cli` si vous l'avez installé avec Homebrew.
- **Jira** (facultatif) : Jira Server ou Data Center 8.14 ou plus récent, un projet et un jeton
  d'accès personnel.

### Où spec-writer cherche le Copilot CLI

Dans l'ordre : la variable d'environnement `COPILOT_CLI_PATH` si elle est définie, puis le `PATH`,
puis les dossiers d'installation habituels (`~/.local/bin`, `~/.npm-global/bin`, `~/bin`,
`/opt/homebrew/bin`, `/usr/local/bin`, `/home/linuxbrew/.linuxbrew/bin` ; sous Windows,
`%LOCALAPPDATA%\Microsoft\WinGet\Links` et `%APPDATA%\npm`). Si le CLI est introuvable ou trop
ancien, la connexion à GitHub l'indique, avec la marche à suivre. Avec une installation par npm,
`node` doit se trouver dans le même dossier que `copilot`, ou dans le `PATH`.

## Installer depuis les sources

Tant qu'aucun installeur n'est publié, l'outil se construit et se lance depuis le dépôt. Comptez
une quinzaine de minutes la première fois, téléchargements compris. Les commandes ci-dessous
valent pour macOS et Linux.

### 1. Prérequis

| Outil | Version | Vérifier |
|---|---|---|
| JDK | 25 ou plus récent (Temurin, Mandrel ou autre) | `java -version` affiche `25` ou plus |
| Git | toute version récente | `git --version` |
| Copilot CLI de GitHub | 1.0.105 ou plus récent (voir [Prérequis](#prérequis)) | `copilot --version` |

Node.js n'est pas à installer : la construction télécharge la version dont le front a besoin. Le
wrapper `./mvnw` télécharge de même Maven.

Si plusieurs JDK sont installés, désignez le 25 avant de construire et de lancer, par exemple
`export JAVA_HOME=$(/usr/libexec/java_home -v 25)` sur macOS, ou le chemin du JDK sous Linux.

### 2. Construire

```bash
git clone https://github.com/benDeMtp/spec-writer.git
cd spec-writer
./mvnw -B package -DskipTests -DskipDependencyCheck
```

La construction produit le front puis le backend, dans `backend/target/quarkus-app/`. La première
fois, elle télécharge les dépendances Maven, Node.js et les paquets du front.

### 3. Lancer

```bash
dist/scripts/spec-writer.sh
```

L'outil ouvre votre navigateur sur `http://127.0.0.1:47615/`, avec un jeton de lancement à usage
unique dans l'adresse. Au tout premier lancement, l'**assistant de premier lancement** prend le
relais (voir [Premier lancement](#premier-lancement)). Laissez le terminal ouvert : fermer le
terminal arrête l'outil.

Pour arrêter l'outil, choisissez **Quitter spec-writer** dans le menu (bloc Application), ou faites
Ctrl+C dans le terminal. Si vous avez fermé l'onglet, relancez simplement le script : l'outil déjà
lancé ouvre un nouvel onglet et le second terminal rend la main aussitôt. Une seule instance tourne
à la fois sur un même dossier de données.

### 4. Mettre à jour

```bash
git pull
./mvnw -B package -DskipTests -DskipDependencyCheck
dist/scripts/spec-writer.sh
```

Arrêtez l'outil avant de reconstruire : la construction remplace le jar en cours d'utilisation.
Vos données, vos réglages et vos jetons ne sont pas dans le dépôt (voir [Vos données](#vos-données)) :
ils sont gardés, et la base est mise à jour au démarrage.

### En cas de difficulté

- **« Java 25 ou plus est requis (trouvé : 21 …) »** au lancement, ou **« release version 25 not
  supported »** à la construction : le JDK utilisé est trop ancien. Installez un JDK 25 et
  désignez-le par `JAVA_HOME` (étape 1).
- **La construction échoue en téléchargeant Maven, Node.js ou des paquets** (délai dépassé,
  certificat refusé) derrière un proxy d'entreprise : Maven lit le proxy dans
  `~/.m2/settings.xml`, npm dans `HTTPS_PROXY`. Si le proxy inspecte le HTTPS, son certificat
  d'autorité doit être connu du JDK et de Node (`NODE_EXTRA_CA_CERTS`). L'outil lancé, lui, suit
  les réglages décrits dans [Proxy d'entreprise](#proxy-dentreprise).
- **« Picked up JAVA_TOOL_OPTIONS: -Dhttps.proxyHost=… »** suivi d'erreurs de certificat : une
  variable d'environnement impose un proxy à toutes les JVM du poste. Si ce proxy n'est pas
  nécessaire pour construire, lancez la commande avec `env -u JAVA_TOOL_OPTIONS ./mvnw …`.
- **« Jar absent »** : la construction n'a pas abouti. Relancez-la et lisez la première erreur.
- **« spec-writer est déjà lancé mais ne répond pas »** : une instance tourne sur le même dossier
  de données mais ne répond plus. Arrêtez-la (Moniteur d'activité, Gestionnaire des tâches, ou
  `pkill -f spec-writer`), puis relancez.
- **Le navigateur ne s'ouvre pas** : relancez avec `dist/scripts/spec-writer.sh
  -Dspecwriter.print-launch-url=true` et ouvrez l'adresse affichée dans le terminal.
- **L'étape Copilot de l'assistant dit que le Copilot CLI est introuvable ou trop ancien** :
  installez-le ou mettez-le à jour (voir [Prérequis](#prérequis)), puis cliquez de nouveau sur
  **Se connecter à GitHub**. Les dossiers où l'outil le cherche sont listés dans
  [Où spec-writer cherche le Copilot CLI](#où-spec-writer-cherche-le-copilot-cli).
- **La connexion aboutit mais aucun modèle n'est proposé** : votre organisation GitHub n'autorise
  pas Copilot hors de l'IDE (voir [Prérequis](#prérequis)).

## Installation

Les installeurs seront publiés avec la première version : `.dmg` pour macOS (Apple Silicon et
Intel), `.msi` pour Windows, `.deb` et `.tar.gz` pour Linux. Ils embarquent leur propre runtime
Java : seul le Copilot CLI est à installer (voir les prérequis). D'ici là, voir
[Installer depuis les sources](#installer-depuis-les-sources).

Les installeurs ne sont pas encore signés. Le système vous avertira au premier lancement :

- **macOS (Gatekeeper)** : « spec-writer ne peut pas être ouvert car le développeur ne peut pas
  être vérifié ». Faites un clic droit sur l'application, choisissez **Ouvrir**, puis confirmez.
  Sur les versions récentes, passez par **Réglages Système › Confidentialité et sécurité ›
  Ouvrir quand même**.
- **Windows (SmartScreen)** : « Windows a protégé votre ordinateur ». Cliquez sur **Informations
  complémentaires**, puis **Exécuter quand même**.
- **Linux** : installez le paquet (`sudo apt install ./spec-writer_<version>_amd64.deb`), ou
  décompressez l'archive `.tar.gz` et lancez l'exécutable `spec-writer` qu'elle contient.

### Lancer, rouvrir, quitter

spec-writer n'a pas de fenêtre à lui : il s'ouvre dans votre navigateur et tourne en tâche de fond.
Fermer l'onglet ne l'arrête pas.

- **Rouvrir après avoir fermé l'onglet** : relancez spec-writer depuis son raccourci (Launchpad,
  menu Démarrer, menu des applications), ou cliquez sur son icône dans le Dock sous macOS. L'outil
  déjà lancé ouvre un nouvel onglet, sans démarrer de seconde instance.
- **Arrêter** : menu › **Quitter spec-writer**. Si une indexation, une génération ou une réponse
  de l'agent est en cours, l'outil la nomme et demande confirmation ; le texte déjà reçu d'une
  réponse est gardé, marqué incomplet. Sous macOS, **Quitter** dans le Dock et ⌘Q arrêtent aussi
  l'outil proprement. L'onglet affiche ensuite « spec-writer est arrêté ».

### Mise à jour

Arrêtez spec-writer (**Quitter spec-writer**) avant d'installer la nouvelle version.
Installez la nouvelle version par-dessus l'ancienne : vos données, vos réglages et le jeton Jira du
trousseau sont gardés.

**Version qui renomme le code en `fr.kawamind` (feature 014)** : la commande de la passerelle MCP
change quand un agent la lance par `java -cp <jar> dev.specwriter.mcp.McpBridge` (lancement depuis
les sources). Cette ancienne commande ne démarre plus. Recopiez la commande affichée dans
**Configuration › Accès des agents** (elle lance `fr.kawamind.mcp.McpBridge`) dans la configuration
MCP de chaque agent. Le lanceur `spec-writer-mcp` des installeurs, lui, ne change pas.

## Premier lancement

Sur une installation neuve, l'outil s'ouvre sur l'**assistant de premier lancement**, qui mène
de la connexion à Copilot jusqu'à un projet indexé, en six étapes :

1. **GitHub Copilot**, seule étape obligatoire : **Se connecter à GitHub** ouvre une page
   d'autorisation GitHub, l'outil détecte seul la fin de la connexion. Choisissez le modèle, puis
   donnez votre accord à l'envoi de vos besoins et réponses à Copilot.
2. **Jira** (facultatif) : adresse du serveur et jeton, puis **Tester la connexion**. Si le
   serveur utilise une autorité de certification interne, indiquez le chemin de son certificat
   (format PEM). L'outil demande votre accord avant le premier envoi de données à Jira.
3. **Confluence** (facultatif) : adresse du serveur et jeton, puis **Tester la connexion**.
4. **Votre projet** : son nom et, si Jira est connecté, sa clé Jira.
5. **Documentation et architecture** (facultatif) : sites Antora, dossier SharePoint, racine
   Confluence, et le fichier `workspace.dsl` du modèle d'architecture.
6. **Indexation** : l'outil lit les sources du projet ; vous pouvez ouvrir la conversation sans
   attendre la fin.

Chaque étape facultative se passe d'un clic (**Passer**) et se reprend plus tard depuis
**Configuration** ou les **Réglages du projet**. Si vous fermez l'onglet ou arrêtez l'outil en
cours de route, l'assistant reprend à la même étape. Il se relance depuis **Configuration ›
Relancer l'assistant de premier lancement**. Une installation déjà utilisée avant cette version
ne le voit pas s'ouvrir de lui-même.

À la fin, l'assistant propose la **visite guidée**, qui se lance aussi à tout moment depuis le
menu (**Visite guidée**, bloc Application). Elle parcourt les écrans dans l'ordre où vous vous en
servirez : conversation, spécification et discussion, tâches suivies par les agents, tickets
Jira, connaissance et réglages du projet, réglages avancés et passerelle MCP. À chaque arrêt, une
bulle désigne un élément de l'écran et explique son rôle. **Précédent**, **Suivant** et
**Quitter la visite** (ou Échap) se pilotent au clavier ; la visite ne modifie rien et ramène à
l'écran d'où vous l'avez lancée.

Si l'outil est déjà lancé, rouvrez-le depuis son raccourci (ou le Dock sous macOS) : il ouvre un
nouvel onglet, avec un jeton à usage unique qui ouvre votre session, sans démarrer de seconde
instance (voir [Lancer, rouvrir, quitter](#lancer-rouvrir-quitter)). Une fenêtre qui n'est plus reliée à l'outil (après un redémarrage,
par exemple) n'affiche plus que « Relancez spec-writer depuis son raccourci ».

### Le menu

Le menu a deux blocs :

- **Projet**, titré par le choix du projet courant : Accueil, Stories (avec l'onglet Tickets Jira),
  Connaissance du projet et Réglages du projet. Le bouton **Agent**, au-dessus du menu, ouvre
  l'agent sur chaque écran du projet (voir plus bas). Ces pages portent sur le projet
  courant et le nomment dans leur titre.
- **Application** : Projets, Configuration et Journal, qui valent pour tous les projets. Sous
  Configuration, l'état de Copilot et de Jira reste visible. **Visite guidée** relance la visite
  de l'outil, **Quitter spec-writer** l'arrête.

Ouvrir une spécification, un questionnaire ou une conversation d'un autre projet (par un lien, la
recherche ou l'historique) rend ce projet courant, et l'outil l'annonce. Une proposition en
attente ou des réglages non enregistrés demandent confirmation avant un changement de projet.
Sur petit écran, le menu se replie derrière le bouton **Menu**.

La **Configuration** présente d'abord les **Connexions** (GitHub Copilot, Jira), puis les réglages
**Avancés** (modèle de recherche, accès des agents), avec leur portée : ils valent pour tous les
projets, et changer de modèle de recherche demande de réindexer chaque projet.

### Proxy d'entreprise

L'outil utilise le proxy indiqué à Java (`-Dhttps.proxyHost=… -Dhttps.proxyPort=…`) ou, à défaut,
les variables `HTTPS_PROXY` et `HTTP_PROXY` (identifiants acceptés :
`http://utilisateur:motdepasse@proxy:3128`). Les exclusions se déclarent dans `NO_PROXY`
(`.intra.exemple.fr,jira.exemple.fr`) ou `-Dhttp.nonProxyHosts`. Le proxy retenu est écrit dans le
journal au démarrage. Si le proxy inspecte le trafic HTTPS, déclarez son certificat d'autorité
dans la configuration Jira.

## Accueil et stories

La **story** est l'objet de travail, qu'elle naisse dans spec-writer (**Nouvelle story**) ou dans
Jira (**Importer** un ticket) ; sa **spécification** est son contenu rédigé, ses versions.

L'outil s'ouvre sur l'**accueil** du projet courant :

- **Demander à l'agent…** : la question part aussitôt dans le panneau de l'agent, dans une
  nouvelle conversation, et l'accueil reste affiché ;
- **Stories en cours**, la dernière travaillée en tête (10 au plus, puis **Toutes les stories**) :
  chacune dit son étape (« Pas encore rédigée », « En questionnaire », « Modifications à envoyer »,
  « Prête à implémenter »…) et propose l'action qui la fait avancer (« Rédiger la spécification »,
  « Répondre aux questions », « Envoyer vers Jira », « Suivre les tâches »…), en un clic ;
- **Tickets arrivés** : les tickets du périmètre Jira du projet (label, non terminés) qu'aucune
  story ne reprend encore, les plus récemment mis à jour en tête, avec **Importer** (import tel
  quel, sans le modèle) et le nombre total à reprendre.

L'accueil ne fait appel ni au modèle ni à Jira : il lit la base locale et l'index Jira.

La page **Stories** a deux onglets. **Stories** liste toutes les stories du projet, chacune une
fois, avec la recherche, un filtre par étape (« En cours », « Pas encore rédigées »,
« Modifications à envoyer », « À implémenter », « Terminées ») et les séances préparées.
**Tickets Jira** est la vue des tickets du projet, repris ou non (voir plus bas). Les anciennes
adresses `/sessions` et `/jira` y mènent.

### Story fonctionnelle ou technique

Une story est **fonctionnelle** (par défaut) ou **technique** : migration, montée de version,
étude… La nature se choisit sur la page **Nouvelle story** et se change en un clic depuis la story
(menu **Nature : …**). Elle vaut pour les prochaines versions ; les versions existantes ne
changent pas.

- Une spécification **fonctionnelle** garde ses règles : au moins un use case, chacun rattaché à sa
  source, et des scénarios par use case. Une révision qui retirerait tous les use cases est
  refusée, avec **Passer en story technique** à côté de **Réessayer**.
- Une spécification **technique** décrit le travail (contexte, réalisé, reste à faire) dans son
  résumé, ses détails et ses exigences. Use cases, scénarios et énoncé « En tant que… » sont
  facultatifs ; des **cas d'acceptation** (`SC-00-01`…) peuvent être rattachés à la spécification
  elle-même. Les rubriques vides ne sont ni affichées ni exportées.
- Repasser une story sans use case en fonctionnelle demande confirmation : la prochaine version
  devra en contenir.
- À l'import d'un ticket Jira, la story est technique si le type du ticket est dans la liste
  **Stories techniques** des réglages du projet (vide par défaut).

La page **Stories** filtre par nature et marque les stories techniques d'un badge. Sur une story
technique sans use case ni module, les tâches sont découpées d'après les exigences et les détails.

### Sprint en cours

À chaque synchronisation Jira, automatique comme manuelle, l'outil lit les sprints actifs du projet
par l'API Agile de Jira Software. Il lit ses tableaux Scrum, puis leurs sprints actifs, puis les
tickets du projet dans chacun. Il n'a pas besoin de droits de plus que pour lire les tickets.

- L'accueil commence par la rubrique **Sprint en cours**. Elle donne le nom de chaque sprint actif
  et sa date de fin, puis ses tickets du premier niveau dans le périmètre du projet. L'ordre est le
  suivant :
  1. les tickets à importer, avec **Importer** ;
  2. les stories pas encore rédigées ;
  3. les stories qui attendent une action de votre part ;
  4. les autres stories ;
  5. les tickets terminés, en fin de liste.

  Chaque ticket a son étape et l'action qui le fait avancer. La rubrique dit quand aucun sprint
  n'est en cours, quand Jira ne gère pas les sprints (sans Jira Software) ou quand le projet n'a
  pas de tableau Scrum.
- Les deux onglets de la page **Stories** ont une case **Sprint en cours**, partagée entre eux et
  gardée le temps de la session du navigateur. Les stories et les tickets du sprint portent un
  badge au nom du sprint. Sans sprint actif, la case est désactivée et l'outil dit pourquoi.
- Si Jira ne répond pas pendant la lecture des sprints, la synchronisation continue. Le bilan
  signale « Les sprints du projet n'ont pas pu être lus ». L'accueil garde alors le dernier sprint
  lu, avec sa date de lecture.
- L'agent sait si la story que vous regardez est dans le sprint en cours. Demandez-lui par exemple
  « qu'est-ce qui reste à rédiger dans le sprint ? » : il lit le sprint (étape « Sprint en cours »)
  et cite chaque ticket concerné, avec son étape et l'action suivante. Il ne lit pas Jira pour cela,
  seulement la dernière synchronisation.
- Les agents de code savent aussi si une feature est dans le sprint en cours (`get_feature`, champ
  `sprint`).

## Converser avec l'agent

### L'agent sur chaque écran

Le bouton **Agent** ouvre un panneau à droite de l'écran, sur toutes les pages du projet (pas sur
l'assistant de premier lancement ni sur l'écran projeté d'une séance). L'écran reste visible et
utilisable ; le panneau reste ouvert d'une page à l'autre, et l'outil se souvient de son état et de
sa largeur (poignée, ou flèches au clavier). Sur une fenêtre étroite, il passe par-dessus l'écran ;
Échap le ferme.

L'agent **voit ce que vous regardez** : une story, la version de spécification affichée, un ticket
Jira. La ligne « L'agent voit : … », au-dessus de la saisie, dit ce qui partira avec la question ;
**Retirer** l'écarte pour une question qui n'a rien à voir. L'outil relit lui-même l'objet et le
place en tête des sources de l'agent : « cette version », « ce ticket » suffisent. Un ticket hors du
périmètre Jira du projet n'est pas transmis, et la ligne le dit. Chaque question garde dans le fil
le contexte avec lequel elle est partie. Ailleurs, l'agent ne voit que le projet.

**Une conversation par story** : sur une story ou l'une de ses versions, le panneau ouvre la
conversation de cette story (créée à la première question) ; ailleurs, il garde la conversation
affichée, sinon la dernière conversation libre. **Nouvelle conversation** en commence une libre,
**Historique** liste toutes les conversations du projet avec leur story, pour les rouvrir, les
renommer ou les supprimer. **Agrandir** ouvre la vue plein écran de la conversation (historique à
gauche) ; **Réduire** revient à l'écran précédent, panneau ouvert. Une story implémentée accepte
encore des questions.

### La feature de la story

Une story fait souvent partie d'une **feature métier** décrite dans Confluence. L'outil la retrouve
seul : le ticket Jira de la story est rattaché par son lien d'Epic (« Epic Link ») à un Epic, même
rangé dans un autre projet Jira, et cet Epic pointe vers la page Confluence de la feature (lien de
l'Epic, sinon adresse citée dans sa description). La page est lue même si elle n'est sous aucune
racine Confluence du projet ; l'Epic, lui, n'entre ni dans l'index ni dans la vue Jira du projet.

La ligne **Feature** sous le titre de la story dit quelle page est prise en compte, par quel Epic,
sa version et sa fiabilité, ou pourquoi aucune ne l'est (pas de ticket, pas d'Epic, Epic sans page…).
Quand l'Epic pointe vers **plusieurs pages**, aucune n'est retenue d'office : un clic choisit la
bonne. **Changer de page** accepte l'adresse d'une autre page, **Écarter** retire la feature, et
**Revenir à l'automatique** reprend celle de l'Epic ; ce choix est gardé avec la story.

La page de la feature est ensuite **donnée d'office** à l'IA, avant les autres documents : questions,
spécification, révision, et la conversation de la story dans le panneau de l'agent (la ligne « L'agent
voit » la nomme ; **Retirer** l'écarte avec l'écran). Sa version est vérifiée avant chaque usage :
une page modifiée part dans sa nouvelle version ; Confluence injoignable, la dernière version lue
sert, marquée « non vérifiée » ; une page supprimée ou protégée n'est plus transmise. Sa fiabilité
se règle dans les réglages du projet (ligne **Feature**, « Référence » par défaut).

### La conversation

La conversation porte sur le projet courant. Posez une question : l'agent fait jusqu'à 5
recherches dans la connaissance du projet (tickets, pages, ADR, documents, architecture) et dans la
dernière version de ses spécifications, chacune affichée comme une étape, puis rédige sa réponse au
fil de l'eau. Il cite ses sources par numéro, `[1]`, listées sous la réponse ; une spécification
citée s'ouvre sur sa version. Sans source, il dit qu'il ne sait pas. Les exemples de questions de
l'accueil sont tirés de la connaissance du projet (un ADR, un ticket ouvert, une page de
documentation) ; tant que rien n'est indexé, il n'y en a pas.

- **Recherche documentaire** : « Quels tickets parlent des avoirs ? ».
- **Incohérences** : « La documentation et les tickets sont-ils d'accord sur le délai de lettrage ? ».
  L'agent signale chaque écart avec les deux sources, et dit ce qu'il n'a pas pu comparer faute de
  place.
- **Documents** : mentionnez un document avec @, ou joignez-en un à la conversation ; ils passent en
  tête des sources.
- **Rédiger une spécification** : l'agent propose le besoin et les points que la discussion a
  établis. Corrigez-les ou retirez-en, puis démarrez : le questionnaire part de ces points comme de
  réponses déjà données, et ne les repose pas. Les documents joints suivent.

**Mémoire** : l'agent reçoit les échanges récents en entier, dans la place du modèle choisi. Quand
la conversation s'allonge, il résume les échanges les plus anciens (faits établis, décisions,
questions ouvertes) et garde ce résumé avec la conversation ; l'écran le montre pendant qu'il le
fait, puis un repère dans le fil indique les échanges transmis sous forme de résumé. Dans
l'historique, les appels `[n]` des réponses passées sont remplacés par le titre de leur source.

**Réflexion et durée** : pendant que l'agent travaille, un panneau replié dit ce qu'il fait (il
analyse la question, examine les résultats d'une recherche, résume les échanges anciens, rédige sa
réponse), avec un chronomètre. Déplié, il montre au fil de l'eau la réflexion que le modèle partage,
un résumé qu'il rédige lui-même, souvent en anglais ; elle reste avec la réponse (20 000 caractères
au plus), avec la durée du tour. Pour l'obtenir, l'outil demande au modèle une réflexion poussée
(`specwriter.copilot.reasoning-effort`, `high` par défaut ; Claude Sonnet 5.5 n'en partage aucune
en dessous) : une réponse prend quelques secondes de plus. Un modèle qui ne propose pas de réflexion
répond sans. Ailleurs (questionnaire, génération, proposition d'une version, Jira), un chronomètre
accompagne chaque attente de l'IA.

**Arrêter** (ou Échap) garde le texte déjà écrit, marqué incomplet ; **Réessayer** le relance. Les
conversations sont gardées par projet : la liste permet de les rouvrir, de les renommer et de les
supprimer (les spécifications qui en sont issues restent). La recherche et **Nouvelle
story** sont dans la page **Stories**.

Chaque message part vers GitHub Copilot, avec votre accord. Les messages restent dans la base de
l'outil et n'apparaissent jamais dans les journaux.

## Discuter d'une spécification

Sur une spécification, **Discuter avec l'IA** ouvre le panneau de l'agent sur la conversation de
la story, à côté du document. L'agent reçoit la version affichée entière, en tête de ses sources,
découpée par section : il la cite par section (`[n]` mène à la section du document affiché), la
compare au reste du projet et signale les incohérences, avec les mêmes recherches, mentions @,
documents joints, mémoire et réflexion que la conversation. Si vous affichez une version plus
ancienne, le panneau le dit : vos questions portent sur elle, mais une nouvelle version proposée
part de la dernière.

**Proposer une nouvelle version** ne demande rien : l'agent réécrit la spécification d'après ce
que la discussion a établi (ce que vous avez dit ou confirmé), garde le reste à l'identique, et
rattache chaque ajout au message qui l'établit, sinon il le marque comme hypothèse. Le chronomètre
et sa réflexion s'affichent pendant la rédaction. La proposition se relit à côté du document
(différences, **Appliquer**, **Abandonner**) ; appliquée, elle devient la version suivante,
« Issue de la discussion », avec un lien vers la conversation, et la discussion passe à cette
version (repère « Contexte : version N » dans le fil). Si la discussion n'a rien établi, l'agent le
dit au lieu de proposer.

La conversation de la story est reprise à chaque retour ; **Nouvelle conversation de la story**
repart de zéro, l'ancienne reste dans l'historique, avec la mention « Story : <nom> ». Sur une
story implémentée, on peut encore poser des questions, mais plus proposer de nouvelle version.

Depuis un ticket Jira, **Importer** (ou **Traiter** dans l'onglet **Tickets Jira**, qui ouvre
ensuite la story ; **Voir le ticket** reste à côté) reprend le ticket tel quel, en story liée : son texte entier,
son lien, son état, sans appel à GitHub Copilot ni consentement Copilot (seul le label de
reconnaissance est posé dans Jira). Un ticket déjà importé ouvre sa story. La story s'affiche
« Pas encore rédigée » dans les listes ; sur sa page, **Rédiger la spécification** lance le
questionnaire, avec des questions déduites du texte du ticket (**Terminer le questionnaire** passe
les questions restantes en hypothèses), et **Discuter avec l'IA** ouvre le panneau de l'agent sur la
conversation de la story, qui reçoit le texte du ticket.

### Retoucher le texte d'un ticket sans rédiger de spécification

Le texte d'une story pas encore rédigée se travaille tel quel, sans passer par le questionnaire :

- **Modifier le texte** ouvre un éditeur Markdown (titres, listes, gras, liens et tableaux sont
  repris dans Jira) ; **Enregistrer** garde la retouche ;
- dans la discussion (**Discuter avec l'IA**), **Proposer une retouche du texte** relève les
  changements avancés, puis **Rédiger la retouche** fait réécrire le texte par l'IA ; la
  proposition s'affiche par diff sous **Proposition de l'IA**, avec **Appliquer au texte du ticket**
  ou **Rejeter**. Rien n'est appliqué sans être relu ;
- en séance de relecture (voir plus bas), le texte est présenté passage par passage.

Chaque retouche entre dans l'**Historique des retouches** (date, origine, diff). Le texte retouché
porte la mention « Texte retouché, pas encore envoyé dans Jira » jusqu'à **Envoyer vers Jira**, qui
écrit la description du ticket. Si le ticket a changé dans Jira depuis le dernier échange, la boîte
de conflit montre le diff Jira : **Écraser avec ma version**, ou **Reprendre la version Jira**, qui
demande confirmation quand des retouches n'ont pas été envoyées. La story reste « Pas encore
rédigée » : **Rédiger la spécification** part plus tard du texte retouché. Une story implémentée ne
se retouche pas. Les agents de code lisent le texte retouché (`get_feature`, champ `localChanges`
tant qu'il n'est pas envoyé).

### Ticket modifié dans Jira pendant le travail

Un ticket lié sur lequel on travaille est relu toutes les 2 minutes, et à l'ouverture de la page de
sa story. Une story est « en travail » si elle n'est pas implémentée et qu'elle a été active dans
les dernières 24 heures, ou qu'elle est en cours, qu'une de ses tâches est tenue par un agent, ou
qu'un agent l'a lue dans l'heure. Si le titre ou la description du ticket changent dans Jira, un
changement de statut seul ne comptant pas :

- la page de la story montre un bandeau avec **ce qui a changé** : le diff depuis le dernier
  échange avec Jira (création, envoi, import, reprise) ;
- l'accueil montre l'étape « Ticket modifié dans Jira » ;
- une notification du navigateur prévient (réglage dans **Configuration › Notifications**, activé
  par défaut) ;
- rédiger (questions, génération, évolution) demande confirmation, avec **Voir les changements**.

Deux sorties : **Reprendre le texte Jira** (story pas encore rédigée) ou **Reprendre la version
Jira** (nouvelle version, par l'IA), et **Je les intègre moi-même**, qui note le changement comme vu
sans rien écrire dans Jira. Les agents de code sont prévenus aussi (voir
[Agents de code (MCP)](#agents-de-code-mcp)).

À l'envoi vers Jira, si le ticket a changé depuis le dernier échange, la boîte de conflit montre ce
diff. Votre version reste repliée. Trois choix : **Écraser avec ma version**, **Reprendre la
version Jira**, ou **Je les intègre moi-même** ; il n'y a plus de fusion par l'IA.

Supprimer une spécification qui a des discussions propose la case **Supprimer aussi ses
discussions**, cochée par défaut ; décochée, elles restent dans la liste, marquées « spécification
supprimée », et se poursuivent comme des conversations ordinaires.

## Relire une spécification, seul ou avec les sachants

Une spécification s'écrit souvent avec des hypothèses, des écarts entre sources et des points
ouverts. **Relire**, sur la page d'une spécification, les tranche et annote le texte : seul, ou en
séance avec les sachants sur écran partagé. Ouverte depuis la page **Stories**, une
spécification générée s'affiche sur sa dernière version. En tête de page, **Discuter avec l'IA** et
**Relire** ; tout le reste (export, Jira, déplacement, **Retour au questionnaire**, suppressions)
est dans **Autres actions**, et **Version n ▾** ouvre les versions précédentes. Le crayon à côté du
nom renomme la spécification.

**Préparer une séance.** La page **Stories** montre sous chacune ses points à traiter
(« 3 hypothèses · 2 points ouverts · 1 écart entre sources ») ; la case **Avec des points à traiter**
filtre la liste. Cochez une ou plusieurs spécifications, puis **Préparer une séance** : l'ordre de
passage, les participants (ceux de la dernière séance sont proposés) et les points à écarter se
règlent avant la séance, qui attend en tête de la page avec **Démarrer**, **Modifier** et
**Supprimer**.

**Le texte d'un ticket** (story liée pas encore rédigée) se relit aussi en séance : sa case apparaît
dans la page **Stories**. Le texte est présenté passage par passage, d'après ses titres (sinon ses
paragraphes), « Passage 2 — Règles » ; les remarques et questions se rattachent à un passage. Le
compte rendu cite les passages, et **Réviser le texte du ticket** fait proposer par l'IA le texte
retouché d'après les points tranchés, relu par diff sur la page de la story.

**La relecture** s'affiche en plein écran, sans menu ni notification, en grand pour les participants
qui lisent à distance : **A−** / **A+** règlent la taille du texte, pour cet écran seulement. La spécification s'y déroule
comme un document, de haut en bas ; chaque hypothèse, écart ou point ouvert est en carte sous
l'élément qu'il concerne (« UC-02, étape 4 »). Une hypothèse est sa propre réponse proposée :
**Confirmer** d'un clic, **Réécrire** à partir de son texte, **Retirer** ou **Reporter** (avec un
responsable et une échéance). Tout le texte s'annote : sélectionnez un passage, puis **Commenter**,
**Remplacer**, **Supprimer** ou **Question…** dans la colonne **Notes de séance**, à droite, qui
liste les notes dans l'ordre du document (**Aller au passage**, **Modifier**, **Supprimer**) ; le
passage cité reste surligné. ↑ ↓ passent d'une carte à l'autre, **Prochain point à traiter** mène
à la suivante. Tout est enregistré au fil de l'eau : une relecture interrompue reprend au dernier
point consulté. Rien n'est envoyé au modèle pendant la relecture.

**Prendre en compte les notes** termine la relecture, même avec des points encore ouverts, et lance
aussitôt la révision : la page de la spécification s'ouvre sur la nouvelle version proposée, à
relire par différences.

**Terminer** une relecture où rien n'a été noté ne la garde pas : retour direct à la spécification.
Sinon, **Terminer** mène au récapitulatif : le compte rendu (décisions, points à vérifier, sources à
mettre à jour) se copie d'un clic, mis en forme pour un mail ou Teams. Les séances passées et
leur compte rendu restent sur la page de la spécification.

**Réviser.** **Proposer la nouvelle version** fait entrer les décisions dans la discussion de la
spécification, en un seul message, puis l'agent rédige la version suivante, relue par différences
comme toute proposition. Les points tranchés en disparaissent, les points reportés y deviennent des
**Points ouverts**, et la séance est citée comme source (« Séance du 20/11/2026 (Julie M., Paul
D.) »). La révision exige l'accord pour GitHub Copilot ; elle se relance tant qu'elle n'est pas
appliquée.

**Sources de vérité.** Une décision qui touche une page Confluence, une page de documentation, un
ticket ou un élément d'architecture cité laisse, une fois la révision appliquée, une entrée dans
**Sources à mettre à jour** sur la page de la spécification ; en séance, **Source à mettre à
jour…** en désigne une à la main dans la connaissance du projet. L'outil n'écrit jamais dans ces
sources : il signale « Source modifiée, à vérifier » quand la source change après la décision, et
**Marquer comme reporté** clôt l'entrée une fois la mise à jour faite.

## Projets et connaissance du projet

Chaque spécification appartient à un projet ; le projet courant se choisit en tête du menu. La
page **Projets** crée, supprime et choisit les projets. **Réglages du projet** regroupe, pour le
projet courant, son nom, sa description et tout ce que l'outil doit connaître :

- **Jira** : la clé du projet, sinon la clé par défaut de la configuration. Sans l'une ni l'autre,
  le projet n'a pas de tickets Jira, et l'outil mène à ce réglage. Les tickets sont copiés dans un
  index local, puis tenus à jour en tâche de fond, sans dépasser 8 requêtes par seconde.
- **Documentation Antora** : l'adresse du site généré, ou un dossier local de pages HTML. Les ADR
  sont reconnus, avec leur statut : pages `adr-<n>`, titres « ADR-<n> », pages numérotées d'un
  dossier `adr/`, `adrs/` ou `decisions/` (convention adr-tools, `0002-titre.html`), ou pages
  construites comme un ADR où qu'elles soient rangées : une rubrique « Décision » et au moins deux
  parmi « Contexte », « Conséquences » et « Statut » (une seule sous un menu « Architecture decision
  record », « ADR » ou « Décisions »). Une page qui parle seulement de décision, un index, un
  sommaire ou un modèle d'ADR n'en sont pas.
- **Dossier de documents (SharePoint synchronisé)** : un dossier SharePoint synchronisé par
  OneDrive sur le poste (voir plus bas). Les fichiers Word (`.docx`), Excel (`.xlsx`), PDF et HTML
  sont indexés, sous-dossiers compris ; les anciens formats (`.doc`, `.xls`) et les autres sont
  ignorés et comptés. Des motifs d'exclusion, un par ligne et relatifs au dossier, écartent des
  fichiers : `*.xlsx`, `Archives/**`, `**/brouillon*`. « Aperçu du dossier » montre leur effet
  (documents retenus, exclus, ignorés) sans ouvrir aucun fichier.
- **Architecture** : le `workspace.dsl` Structurizr d'un dossier local (`workspace extends`,
  `!include`, `!element`, `!docs` et `!adrs` sont suivis ; un `!script` n'est jamais exécuté, il est
  ignoré avec un avertissement), et l'ownership, facultatif, qui distingue les modules propres au
  projet des modules communs. Sans ownership, ce qui vient du modèle étendu est commun.
- **Racines de sources** : les ADR versionnés avec le code (fichiers `.md`, `.markdown` et `.adoc`
  d'un dossier `adr/`, `adrs/` ou `decisions/`, conventions adr-tools, Log4brains et MADR) sont
  indexés sous « Sources du code (ADR) », avec leur statut ; rien d'autre de la racine n'est lu, et
  les fichiers sensibles, exclus ou ignorés par `.gitignore` ne le sont jamais. Un même ADR présent
  dans la documentation et dans les sources n'est compté et transmis qu'une fois.
- **Fiche générale** : un texte écrit à la main, qui l'emporte sur les sources.

**Connaissance du projet** montre ce que l'outil en a tiré : compteurs, indexation, réindexation
par source et recherche d'essai. Les anciennes adresses `/projets/<id>/contexte` mènent à cette page,
après avoir rendu le projet courant.

Quand des ADR ont été trouvés, leur nombre est un lien vers la page **ADR du projet** : un ADR par
ligne, trié par numéro, avec son statut et son successeur. Les ADR remplacés ou obsolètes, qui ne
sont pas transmis à l'IA, sont grisés ; les statuts non lus et les numéros en double sont signalés.
Un ADR des sources du code montre son emplacement (« Sources du code : racine/docs/adr/… ») ; un
ADR de la documentation qui a son jumeau dans les sources le dit (« Aussi dans les sources : … »).
Le titre ouvre la page de l'ADR dans un nouvel onglet ; pour une documentation en dossier local,
spec-writer sert lui-même la page, sans en exécuter les scripts et sans rien lire hors du dossier
déclaré. Un ADR retenu pour une génération est transmis en entier à l'IA (8 000 caractères au plus,
coupé à une section au-delà) ; un ADR cité par son numéro (« ADR 0017 », « l'ADR 17 ») dans le
besoin, une réponse ou l'instruction d'une modification est transmis d'office.

### Mentionner un document avec @

Dans le besoin, une réponse ou l'instruction d'une modification, `@` suivi de quelques lettres
propose les documents du projet : documents du dossier synchronisé, pages de la documentation,
ADR. Les flèches choisissent, Entrée insère, Échap ferme. Une mention écrite à la main suffit
aussi : `@Aurora_Matrice_Regles_Gestion_Activites_1`, le nom du fichier avec ou sans extension,
son chemin, le titre d'une page, « @ADR-12 ». Le document mentionné est transmis à l'IA d'office,
avant ceux que trouve la recherche, après la fiche générale (4 documents et 12 000 caractères au
plus, coupé à une section au-delà de 8 000, avec un modèle de capacité inconnue).

Sous le champ, chaque mention montre ce qu'elle deviendra : transmise, transmise en partie, non
transmise faute de place, ambiguë, introuvable, ADR remplacé ou obsolète. Quand deux documents
portent le même nom, « Utiliser <chemin> » réécrit la mention avec le chemin du bon document.
Quand un document est coupé et qu'un autre modèle autorisé le transmettrait en entier, la mention
le nomme, le moins coûteux d'abord (« transmis en entier avec Claude Sonnet 5.5 (×1) ») ; le
modèle se change dans la configuration.

### Joindre un document

Un document reçu par mail ou téléchargé, hors du dossier synchronisé, se joint à une spécification :
**Joindre un document** sous le besoin, dans le questionnaire ou sur la page de la spécification.
Word (`.docx`), Excel (`.xlsx`), PDF et HTML, avec les mêmes limites que le dossier synchronisé
(20 Mo par fichier, 200 000 caractères extraits) ; 5 documents au plus par spécification. Un
fichier protégé par un mot de passe, un PDF scanné sans texte ou un ancien format (`.doc`, `.xls`)
est refusé avec la raison.

Le document joint est transmis à l'IA comme un document mentionné avec @ : après les mentions du
besoin, avant celles des réponses, 4 documents au plus en tout, dans la place du modèle choisi. Son
état s'affiche comme celui d'une mention (transmis, en partie, plus de place). Il ne sert qu'à
cette spécification et n'entre pas dans l'index du projet.

spec-writer ne garde ni le fichier ni son chemin : seulement le texte extrait, avec la session,
supprimé avec elle. Une régénération reste donc possible si le fichier est déplacé ou supprimé. Ce
texte ne sort pas de l'outil : la spécification, l'export, Jira et les agents de code ne voient que
le nom du fichier, cité comme « Document joint <nom> », sans extrait. Une feature implémentée est
verrouillée : rien ne s'y joint ni ne s'en retire.

### Choisir le modèle selon la taille de la connaissance

**Configuration › GitHub Copilot › Modèle utilisé** montre, pour chaque modèle, sa limite
(« environ 128 000 tokens (≈ 384 000 caractères) ») et son coefficient de facturation (« ×1 »),
tels que Copilot les annonce, ou « capacité inconnue » / « coût inconnu ». Sous le choix, la ligne
« Connaissance transmise : jusqu'à N caractères » donne la place de la connaissance du projet
avec ce modèle : 35 000 caractères pour un modèle de capacité inconnue ou petite, comme avant,
jusqu'à 600 000 (environ 200 000 tokens) pour un grand modèle. Toutes les parts (ADR, documents
trouvés, documents mentionnés, tickets, architecture) grandissent dans la même proportion ; les nombres de
documents restent les mêmes. Avec un modèle de 128 000 tokens, un document mentionné de 30 000 caractères
est transmis en entier. Les capacités sont relues à chaque connexion à GitHub : reconnectez-vous
si un modèle vient d'apparaître.

**Documents lus par extraction ciblée** (025). Un document désigné, joint ou trouvé trop long pour
sa place n'est plus coupé : à la génération, à la modification et à la révision, un modèle
d'exploration le lit en entier pour le besoin et les réponses, puis rend les passages utiles. Seul du
texte recopié mot pour mot de la source est transmis, avec sa section ; un passage introuvable dans
le document est écarté. La page de la spécification les liste sous « Documents lus par extraction
ciblée » (modèle, nombre de passages, « réutilisée du … »). Une exploration réussie est gardée sur le
poste et réutilisée tant que le document, la demande, le modèle et la consigne ne changent pas : un
tour de discussion ne relance rien. Si l'exploration échoue, le document est coupé comme avant et le
motif est affiché. Dans la conversation, l'agent peut aussi explorer un long document avec l'outil
`explore_document`.

Dans **Configuration › Avancé › Exploration des documents**, choisissez un modèle d'exploration
moins coûteux parmi les modèles **qualifiés** de votre compte ; sans choix, le modèle de la
génération s'en charge. Un modèle non qualifié se qualifie sur le poste : l'outil annonce le nombre
de requêtes, attend votre confirmation, puis le mesure sur un petit corpus fabriqué (aucun document
de vos projets). Les qualifications livrées sont produites par le mainteneur avec
`ci/qualify-exploration.sh <modèle>` (vrai Copilot) et vérifiées par `ci/check-eval.sh`.

### Dossier SharePoint synchronisé

spec-writer ne se connecte pas à SharePoint : la lecture directe exigerait une application déclarée
par l'administrateur Microsoft 365. Il lit le dossier que OneDrive synchronise sur le poste :

1. Ouvrez le dossier partagé dans SharePoint, dans le navigateur.
2. Bibliothèque entière : bouton **Synchroniser**. Dossier partagé avec vous : **Ajouter un
   raccourci à Mes fichiers**, sur le dossier.
3. Le dossier apparaît dans le Finder, sous `~/Library/CloudStorage/OneDrive-<Organisation>/`
   (raccourci) ou `~/Library/CloudStorage/OneDrive-SharedLibraries-<Organisation>/` (bibliothèque).
   Déclarez ce chemin dans **Réglages du projet**, section Sources de documentation.
4. Facultatif : clic droit sur le dossier, **Toujours conserver sur cet appareil**, pour que les
   fichiers se lisent hors ligne.

Si le bouton Synchroniser n'apparaît pas, la synchronisation est désactivée par l'IT.

Les fichiers ne sont jamais copiés : l'index garde le texte découpé et ses vecteurs. Un fichier
inchangé (même taille, même date) n'est pas rouvert, ce qui évite à OneDrive de télécharger un
fichier « à la demande ». Un fichier protégé par mot de passe, un PDF scanné sans texte ou un
fichier non téléchargé hors ligne est signalé dans le bilan, sans arrêter les autres. Quand la
recherche retient un passage d'un document pour une génération, le document est relu entier dans
le dossier (2 documents, 8 000 caractères au plus, coupé à une section au-delà, après la fiche
générale et les ADR) ; s'il ne se lit plus, ses passages indexés sont transmis. Un ADR rangé dans
ce dossier (`adr-17.pdf`, `decisions/0017-titre.docx`, ou un titre « ADR-17 ») est reconnu comme
un ADR.

La recherche dans cet index se fait sur le poste, par mots et par sens. Le modèle de recherche
(multilingual-e5-small, environ 120 Mo) est téléchargé une seule fois, par le proxy d'entreprise,
à la première indexation. Il peut être remplacé par un autre modèle ONNX depuis
**Configuration › Modèle de recherche**.

Avant de poser ses questions, l'outil montre les tickets proches du besoin. Un ticket fermé peut
recevoir une nouvelle story liée (« relates to ») ; un ticket ouvert peut être comparé au besoin,
repris tel quel, ou laissé de côté. La spécification cite ensuite les ADR et leurs écarts, les
modules impactés, les flux manquants et les efforts de déploiement en production.

Les liens entre tickets sont lus avec eux : parent, sous-tâches et liens (« blocks »,
« relates to »…). Les sous-tâches de la story liée à une spécification ne sont jamais présentées
comme des travaux concurrents. La page d'une version les montre dans la rubrique « Sous-tâches de
<clé> » : chacune est rattachée au cas d'usage qu'elle semble implémenter (rattachement probable,
par le sens), et celles dont le cas d'usage a changé ou disparu sont signalées « à revoir », ou
« livrée, à reprendre » si elles sont fermées. Jira n'est jamais modifié. Après la mise à jour qui
apporte cette rubrique, la première synchronisation relit tous les tickets une fois, pour lire
leurs liens.

Un ticket fermé ne change plus : une fois indexé, il n'est plus relu dans Jira. « Tout réindexer »
ne relit que les tickets ouverts, ceux modifiés depuis la dernière synchronisation et ceux absents
de l'index ; un ticket rouvert est repris à la synchronisation suivante, et un ticket supprimé ou
déplacé est retiré. Les tickets proches et les sous-tâches fermés sont montrés avec leur statut
indexé, même quand Jira ne répond pas. La fin d'une indexation indique combien de tickets ont été
relus, gardés sans relecture et retirés.

« Réindexer des sources… » relit entièrement les seules sources cochées : Jira, une source de
documentation, le modèle d'architecture. La date « Synchronisée le » ne change pas, et une page
supprimée d'une source réindexée seule reste dans l'index jusqu'à la prochaine indexation de toutes
les sources ; pour un dossier de documents, les fichiers supprimés ou exclus sont retirés dès la
réindexation du dossier. Une erreur inattendue dans une source n'arrête que son étape : les autres sources sont
indexées, et l'indexation se termine « avec des erreurs ».

### Confluence

Une page Confluence Server ou Data Center (pas Confluence Cloud) et **toute sa descendance**, à
toute profondeur, peuvent servir de documentation à un projet. spec-writer lit Confluence et n'y
écrit jamais.

1. **Configuration › Confluence** : adresse du serveur (avec son chemin de contexte, par exemple
   `https://wiki.entreprise.fr/confluence`) et jeton d'accès personnel (Confluence : votre profil,
   Jetons d'accès personnels). Le jeton est gardé au trousseau, jamais renvoyé ni journalisé. Le
   proxy d'entreprise et le certificat de l'autorité interne s'appliquent comme pour Jira.
   **Tester la connexion** affiche votre compte.
2. **Réglages du projet › Sources de documentation**, type « Page Confluence et toute sa
   descendance » : collez l'adresse de la page depuis le navigateur (`…/pages/viewpage.action?
   pageId=…`, `…/spaces/CLE/pages/…` ou `…/display/CLE/Titre`). **Aperçu de la racine** donne son
   titre et son nombre de pages ; une racine de plus de 2 000 pages est refusée, choisissez une
   page plus basse.
3. L'indexation lit chaque page et la découpe en sections. **Resynchroniser** ne relit que les
   pages nouvelles ou modifiées (numéro de version) et retire celles sorties de l'arbre ; **Tout
   réindexer** relit tout. Une page restreinte pour votre jeton est comptée en erreur, sans bloquer
   le reste.

### Source, date et fiabilité des extraits

Chaque extrait transmis à l'IA porte sa source (Jira, Antora, SharePoint, Confluence, modèle
d'architecture, spécification, fiche générale, document joint), sa date de dernière mise à jour
(ou « date inconnue ») et le niveau de fiabilité de sa source. Les étapes de recherche de la
conversation et la recherche d'essai affichent la source et la date de chaque résultat.

Trois niveaux, réglés dans **Réglages du projet › Fiabilité des sources** :

- **Référence** : porte la demande d'origine, l'emporte en cas d'écart. Par défaut, les documents
  SharePoint (ils portent les demandes métier).
- **Interprétation** : compréhension de l'équipe ; suit la référence, l'écart est signalé. Par
  défaut, tout le reste, dont Confluence.
- **À confirmer** : pas encore validée ; l'IA dit quand elle s'y appuie.

Une racine Confluence peut avoir son propre niveau. Un changement vaut dès la recherche suivante,
sans réindexation. Quand un extrait de référence correspond à une recherche, deux places au plus
lui sont réservées dans les résultats, sans changer les scores.

En cas d'écart, la spécification suit la référence et le signale dans la rubrique **Écarts entre
sources**, avec les deux extraits, leur source et leur date ; la rubrique est reprise à l'export
et dans la description Jira. Dans la conversation, l'écart est présenté comme une incohérence.

### Synchronisation automatique et notifications

Chaque source d'un projet (une documentation, Jira, le modèle d'architecture) a son délai de
synchronisation automatique dans **Réglages du projet › Synchronisation des sources** : désactivée
(par défaut), 15 minutes, 30 minutes, 1 heure, 4 heures ou une fois par jour. Tant que spec-writer
tourne, une source dont le délai est écoulé est relue seule, de façon incrémentale, jamais en même
temps qu'une autre indexation du projet ; au démarrage, les échéances dépassées partent une à une.
Chaque source montre sa dernière synchronisation (nouveaux, modifiés, retirés, ou l'échec et la
dernière réussite) et la prochaine. Une synchronisation manuelle repart le délai.

Avec **Configuration › Notifications**, une notification du navigateur dit quelle source a été
mise à jour et combien d'éléments ont changé, jamais leur contenu. Une seconde case, activée par
défaut, prévient quand un ticket en travail est modifié dans Jira ; un clic ouvre la story. Le navigateur demande sa
permission à l'activation. Un seul onglet de spec-writer notifie ; rien si aucun onglet n'est
ouvert. Un clic mène à la connaissance du projet de la source.

La vue **Tickets Jira** (onglet de la page **Stories**) lit l'index local : elle se trie sur toute la liste par date de
modification, statut ou état de synchronisation avec la spécification liée, sans appeler Jira, et
dit de quand date la dernière synchronisation de Jira (« Resynchroniser Jira » la relance). Les
sous-tâches sont repliées sous leur ticket parent : le bouton à gauche de la clé indique leur
nombre et les déplie. Le tri, les pages et le total portent sur les tickets du premier niveau, si
bien qu'une story et ses sous-tâches sont toujours sur la même page. Une sous-tâche dont le parent
n'est pas indexé reste au premier niveau, avec la mention « Sous-tâche de » suivie de la clé de
son parent.

Deux filtres s'appliquent au premier niveau, et se lèvent d'un clic :

- **Avec le label …** : seulement les tickets qui portent le label de reconnaissance du projet. Il
  n'est proposé que si un label est réglé (voir « Label de reconnaissance »).
- **Afficher les tickets terminés** : sans lui, les tickets de premier niveau de la catégorie
  « terminé » (Fermée, Annulée…) sont cachés.

Les sous-tâches d'un ticket affiché sont toutes montrées. Le choix est gardé tant que l'onglet est
ouvert, et les filtres reviennent aux valeurs par défaut au lancement suivant.

Les sous-tâches sont gardées dans l'index comme référence : clé, titre, statut et parent. Elles
servent à la vue, aux statuts du réglage de suivi et au suivi des tâches, mais ne sont plus
cherchées : ni dans la connaissance du projet, ni parmi les tickets proches, ni dans les extraits
transmis au modèle.

Chaque synchronisation de Jira, automatique ou manuelle, retire les tickets supprimés dans Jira ou
déplacés hors du projet. Une tâche dont la sous-tâche a été supprimée sort du suivi, et une
spécification liée à une story supprimée perd son lien : sa page le dit, et elle peut être envoyée
de nouveau. Si Jira ne rend plus aucun ticket alors que l'index en contient, rien n'est retiré et
une erreur de synchronisation le signale : c'est souvent un jeton qui n'a plus accès au projet.

## Sources du code et analyse de périmètre

Pour une évolution technique, l'agent peut recenser tous les modules du code qu'elle touche, sans
en oublier. Il ne lit pas le code au hasard d'une recherche : spec-writer parcourt toutes les
sources et liste chaque module qui contient un des termes. L'agent propose seulement ces termes, puis
qualifie les modules trouvés, sans pouvoir en retirer un.

1. **Déclarer les racines.** Dans **Réglages du projet › Sources du code**, ajoutez le dossier
   d'un arbre de sources (jusqu'à 10 par projet : application, pipelines, charts Helm…). Deux
   racines ne peuvent pas se contenir. **Détecter les modules** montre ce que l'outil reconnaît :
   un module par `pom.xml`, `package.json` ou `Chart.yaml`.
2. **Exclure.** Des motifs d'exclusion (`legacy/**`, `**/*.generated.java`) retirent des dossiers
   ou des fichiers. Le `.gitignore` est respecté, ainsi que les dossiers générés (`target/`,
   `node_modules/`…) et les dossiers cachés.
3. **Demander.** Dans la conversation : « Quels modules touche l'ajout d'un statut SUSPENDU au
   contrat ? ». L'étape « Analyse du périmètre » montre les termes cherchés, puis tous les modules
   trouvés, groupés en impactés, à vérifier, non impactés et non qualifiés, avec leurs raisons et
   leurs occurrences (`fichier:ligne`). Pour relancer avec d'autres termes, répondez par exemple
   « cherche aussi contract_suspended » : les modules nouveaux sont marqués.
4. **Rédiger.** Une spécification rédigée depuis la discussion reprend la dernière analyse dans
   sa rubrique « Modules touchés ». Les modules à vérifier y deviennent des hypothèses à valider.

Au-delà des modules qui contiennent un terme, l'analyse ajoute « à vérifier » :
- les modules Maven qui en dépendent, directement ou non (dépendance, parent, import de BOM), avec
  la chaîne de dépendance, et le pom qui les agrège ;
- les modules reliés par le modèle d'architecture (une seule relation, dans les deux sens). Un
  conteneur Structurizr se rattache à son module par son nom, ou par la propriété
  `spec-writer.module`, qui vaut le nom ou le chemin du module :

  ```text
  facturation = container "Facturation API" {
      properties {
          "spec-writer.module" "modules/facturation"
      }
  }
  ```

**Ce qui est lu et envoyé.** Le code n'est ni copié ni indexé : il est relu à chaque analyse, en
lecture seule, et aucune commande n'est lancée. Les fichiers sensibles (`.env`, clés,
`settings.xml`, keystores) ne sont jamais lus, ni les liens symboliques, ni les fichiers binaires
ou de plus de 1 Mo. GitHub Copilot reçoit les noms des modules et au plus quelques courts extraits
des lignes trouvées (200 caractères chacun). Le journal ne garde que des compteurs. Une analyse
s'arrête à 50 000 fichiers ou 120 secondes, et le dit.

## Statut d'implémentation

Une spécification est « brouillon », « prête à implémenter », « en cours » ou « implémentée ».
Une spécification implémentée est verrouillée : ni nouvelle version, ni envoi vers Jira, ni
suppression de version. Pour la faire évoluer, rétablissez un statut antérieur après
confirmation, ou **Créez une évolution** : une nouvelle spécification qui part de sa dernière
version et cite son origine.

Le statut se change aussi sur une story pas encore rédigée, par exemple un ticket importé tel
quel et déjà réalisé : sa page porte le même sélecteur, avec les mêmes règles. Implémentée, elle
est dite « Terminée » sur l'accueil et la page Stories, et ne se rédige plus : ni rédaction, ni
réponse au questionnaire, ni reprise du texte du ticket, jusqu'au retour à un statut antérieur.

### Statut d'une story liée à Jira

Dans un projet relié à Jira, « brouillon » est le seul statut propre à spec-writer : c'est une
story qui n'a pas encore de ticket. Les trois autres sont ceux du ticket lié.

- Le statut d'une story liée est **relu dans Jira** à chaque synchronisation et à l'ouverture de sa
  page ; le statut Jira s'affiche sous le sélecteur (« Jira : En revue »). Si Jira ne répond pas, le
  dernier statut connu reste, avec la date de sa lecture.
- Le changer, depuis la page, par un agent de code ou par le suivi des tâches, **fait la transition
  du ticket dans Jira**. Jira refuse, n'offre aucune transition ou ne répond pas : rien ne change, et
  le message dit pourquoi. Une transition d'annulation n'est jamais choisie.
- Une story liée ne revient pas en brouillon. Une story pas encore liée reste en brouillon :
  **Prête à implémenter : créer le ticket Jira** ouvre la création du ticket. Une story dont le
  ticket est supprimé dans Jira redevient un brouillon.
- Les tâches font avancer le ticket de la story (en cours, puis terminé), jamais reculer.

Dans **Projet › Réglages › Statuts de la story dans Jira**, associez à « Prête à implémenter »,
« En cours » et « Implémentée » les statuts Jira de votre workflow. Le statut visé est celui où
spec-writer amène le ticket ; les autres valent le même statut. Sans réglage, la catégorie Jira
décide : à faire, en cours, terminé. Un projet sans Jira garde les quatre statuts locaux.

Une spécification générée s'ouvre sur son énoncé de story (« En tant que… je veux… afin de… ») ;
une partie supposée est marquée « (hypothèse) ». Une story trop large est signalée, avec une
proposition de découpage en stories, sans être découpée d'office.

## Tâches et avancement

Sur une spécification envoyée vers Jira, le panneau **Tâches** propose un découpage :
**Proposer des tâches** demande au modèle 3 à 8 tâches, chacune avec un résultat vérifiable,
fondées sur les modules touchés quand la spécification en reprend, sinon sur les cas d'usage.
Renommez, fusionnez, retirez, réordonnez ou ajoutez, puis **Valider** crée une sous-tâche Jira par
tâche, sous la story liée. Les sous-tâches déjà présentes sous la story sont reprises.

Le résultat attendu d'une tâche devient la description de sa sous-tâche. Une fois la sous-tâche
créée, Jira fait foi : à chaque relecture, le résultat attendu reprend la description de la
sous-tâche (ses 300 premiers caractères, « … » si elle est plus longue). Corrigez donc une tâche
créée dans Jira ; une description vidée laisse le dernier résultat attendu connu.

L'avancement (« 3 tâches sur 5 terminées ») est relu dans Jira à l'ouverture de la
spécification, et le statut suit les tâches : « en cours » dès qu'une tâche est commencée,
« implémentée » quand toutes sont terminées. Repasser la spécification à « brouillon » ou « prête »
**suspend le suivi** ; **Reprendre le suivi** le rétablit. Jira injoignable : la transition est
enregistrée « à synchroniser » et envoyée par **Synchroniser** ou à la relecture suivante. Une
tâche tenue par un agent peut être **libérée**.

### Label de reconnaissance

Dans **Projet › Réglages › Suivi des tâches dans Jira**, un label Jira, sans espace, marque les
tickets de spec-writer. Il n'a pas de valeur par défaut : sans label, rien n'est étiqueté ni
filtré.

- Les stories et sous-tâches créées par spec-writer le portent, en plus des labels saisis.
- Un ticket repris le reçoit à la reprise : une story importée ou liée à une spécification, ou une
  sous-tâche déjà présente sous la story et reprise à la validation des tâches. Ses autres labels
  sont gardés.
- Si Jira refuse le label, par exemple parce que le champ n'est pas sur l'écran de création, le
  ticket est créé quand même et un message le dit.
- Changer de label ne réétiquette rien : les tickets qui portent l'ancien ne sont plus reconnus.

### Statut Jira d'une tâche implémentée

Par défaut, une tâche terminée passe dans la catégorie « terminé » de Jira, c'est-à-dire souvent
« Fermée ». Si le workflow de l'équipe va plus loin, réglez-le dans **Projet › Réglages ›
Suivi des tâches dans Jira** :

- **Statut d'arrivée** : le statut d'une tâche implémentée par un agent, par exemple
  « Réalisée ». Les statuts proposés sont ceux des tickets de l'index du projet. Un statut « à
  faire » est refusé.
- **Statuts où une tâche est finie** : ceux qui suivent le statut d'arrivée, par exemple « En
  cours de test », « Testée », « A accepter », « A valider » et « Déployable ». Le statut
  d'arrivée et les statuts de la catégorie « terminé » comptent toujours comme finis.

Pour le workflow d'AURORA (Créée, Prête, En Cours, Réalisée, En cours de test, Testée, A accepter,
A valider, Déployable, Fermée / Annulée), choisissez « Réalisée », puis cochez les statuts qui la
suivent jusqu'à « Déployable ».

La fin d'une tâche passe la sous-tâche au statut d'arrivée par une transition directe de Jira.
Ce n'est jamais une annulation ni une suite de transitions. Sans transition directe, rien ne
change et l'agent est prévenu. Une transition « à synchroniser » vise le statut d'arrivée au
moment où elle est rejouée. Une tâche dans un statut fini reste terminée : la relecture ne la
remet pas en cours, et l'avancement la compte.

La story de la feature suit ses tâches :

- à la prise de la première tâche, une story « à faire » passe en cours ;
- à la fin de la dernière, elle passe au statut d'arrivée ;
- une feature sans tâches déclarée implémentée fait passer sa story au statut d'arrivée.

Un échec ne bloque pas la tâche. Il est dit à l'agent et écrit au journal. Sans réglage, la story
n'est jamais déplacée à la fin.

Avant chaque changement de statut, le ticket est affecté au propriétaire du jeton Jira configuré :
c'est lui qui apparaît sur la sous-tâche ou la story qui avance, avec ou sans réglage. Un ticket
qui lui est déjà affecté n'est pas touché. Une affectation refusée, par exemple faute du droit
d'affecter les tickets, ne bloque pas le changement de statut. Elle est dite à l'agent et écrite
au journal. La remise « à faire » d'une tâche libérée n'affecte personne.

## Agents de code (MCP)

Les agents de code lisent les features « prêtes » ou « en cours », leur contenu, leurs tâches et
la connaissance du projet. Une feature est une story de spec-writer, ou un ticket Jira du périmètre
du projet que personne n'a encore repris (`source: TICKET`) : premier niveau, label du projet, non
terminé, et dont le statut Jira vaut « prête » ou « en cours ». Inutile de l'importer avant : l'agent
le lit tel quel, texte relu dans Jira, et sa première écriture (`set_feature_status`, `next_task`,
`start_task`, `complete_task`) l'importe tel quel, sans le modèle, en le notant au journal avec le
nom de l'agent. Toute feature se désigne par son identifiant ou par la clé de son ticket
(`AGD-42`). Chaque feature dit le sprint actif qui la contient (`sprint`) ; celles du sprint en
cours viennent en tête, et `list_features` avec `sprint: true` ne rend qu'elles. Une story pas encore rédigée y figure aussi, sous son nom
(`written: false`, `latestVersion: 0`) : `get_feature` donne alors le texte de son ticket. Sur une feature découpée, ils suivent les tâches : `next_task` donne
la tâche à faire (choisie par spec-writer, jamais déduite de la branche), `start_task` la prend
pour la conversation en cours, `complete_task` la termine avec un compte rendu facultatif, ajouté
en commentaire de la sous-tâche. Chaque tâche porte sa description Jira, son type et son ticket
parent (`parentKey`, la story de la feature) ; `get_feature` donne aussi le type et le parent du
ticket de la feature (`jiraTicket`). Pour une sous-tâche, spec-writer rappelle à l'agent de
travailler sur la branche du ticket parent, jamais sur une branche par sous-tâche (`branch`, dans
`next_task` et `start_task`, et dans les instructions du serveur) ; le nom de la branche reste
libre. Sur un projet qui a un label de reconnaissance, les agents ne voient que les features dont
la story porte le label ; une sous-tâche sans le label (`inScope` faux) n'est jamais proposée ni
prise (`NOT_IN_JIRA_SCOPE`). `complete_task` passe la sous-tâche au statut d'arrivée réglé dans le projet
(`jiraStatus` donne le vrai statut Jira), et le champ `story` dit à l'agent ce qui est arrivé à
la story (voir « Statut Jira d'une tâche implémentée »). Sans tâches, ils passent la feature à « en cours » puis à « implémentée » ; pour une feature liée, c'est une transition du ticket dans Jira, et un refus de Jira est rendu à l'agent sans rien changer. `get_feature` relit le statut dans Jira et donne le statut du ticket (`trackerStatus`). Si le ticket change dans Jira pendant le travail, `get_feature` et `next_task` le disent (`ticketChanged`, `jiraDiff` depuis la lecture de la connexion), et `start_task` ou `complete_task` sont refusés (`TICKET_CHANGED`, avec le diff) tant que l'agent n'a pas relu la feature. Ils n'ont accès ni aux jetons ni à la configuration : c'est spec-writer qui
appelle Jira, avec votre compte, jamais la passerelle.

1. Dans **Configuration › Accès des agents**, cliquez **Activer l'accès des agents**.
2. Copiez l'extrait affiché et ajoutez-le à la configuration MCP de l'agent. Il désigne le
   lanceur `spec-writer-mcp` installé avec l'application et ne contient aucun secret.

| Agent | Où déclarer le serveur |
|---|---|
| Claude Code | `.mcp.json` du dépôt, ou `claude mcp add spec-writer -- <commande>` |
| GitHub Copilot (VS Code) | `.vscode/mcp.json` : l'extrait sous la clé `servers` au lieu de `mcpServers` |
| Cursor | `~/.cursor/mcp.json` ou `.cursor/mcp.json` du dépôt |

```json
{ "mcpServers": { "spec-writer": { "command": "/Applications/spec-writer.app/Contents/MacOS/spec-writer-mcp" } } }
```

L'outil doit être ouvert pendant que l'agent travaille. La passerelle lit le secret dans le
fichier `agent-endpoint.json` du dossier de données, réservé à votre compte. **Régénérer le
secret** coupe les accès en cours, et désactiver l'accès supprime ce fichier. Chaque accès est
consigné, sans contenu, dans le journal de la carte.

## Vos données

| OS | Dossier de données |
|---|---|
| macOS | `~/Library/Application Support/spec-writer/` |
| Windows | `%LOCALAPPDATA%\spec-writer\` |
| Linux | `~/.local/share/spec-writer/` et `~/.config/spec-writer/` |

Le dossier contient la base des sessions, des conversations, des spécifications et de l'index de connaissance
(`spec-writer.db`), le modèle de recherche, la configuration du client Copilot et, si l'accès des
agents est activé, `agent-endpoint.json`. Il est réservé à votre compte utilisateur.

Les jetons ne sont jamais écrits dans ce dossier ni dans les journaux : le jeton Jira est rangé
dans le trousseau du système (service `spec-writer`), le jeton GitHub dans l'entrée gérée par le
client Copilot. Vos spécifications, elles, sont en clair dans la base. **Activez le chiffrement
du disque** : FileVault sur macOS, BitLocker sur Windows, LUKS sur Linux.

## Désinstallation

1. Quittez l'outil.
2. Supprimez l'application : glissez-la dans la Corbeille sur macOS, passez par **Paramètres ›
   Applications** sur Windows, `sudo apt remove spec-writer` sur Linux.
3. Pour effacer aussi vos données, supprimez le dossier de données ci-dessus. Le Copilot CLI,
   installé à part, se désinstalle avec l'outil qui l'a installé (Homebrew ou npm).
4. Pour effacer les jetons, retirez depuis la page **Configuration**, avant la désinstallation,
   la connexion GitHub et la configuration Jira. Sinon, supprimez dans le trousseau l'entrée
   `spec-writer` et celle du client Copilot (Trousseaux d'accès sur macOS, Gestionnaire
   d'identification sur Windows, Secret Service sur Linux).

## Développer

Voir [CONTRIBUTING.md](CONTRIBUTING.md).

## Licence

spec-writer est distribué sous la [licence Apache 2.0](LICENSE). Les installeurs embarquent des
composants tiers soumis à leurs propres conditions : voir [NOTICE](NOTICE).
