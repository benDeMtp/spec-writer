# Research: La feature comme contexte

Décisions de conception de la 029. Les chemins sont relatifs à `backend/src/main/java/fr/kawamind/`
sauf mention contraire.

## R1. Retrouver l'Epic : lien d'Epic d'abord, parent ensuite

**Décision** : l'Epic d'un ticket se lit par une requête Jira dédiée sur le ticket lié de la story
(`GET /rest/api/2/issue/{key}?fields=<epicLink>,parent,issuetype`), jamais par l'index :

1. le champ lien d'Epic (« Epic Link ») quand l'instance en a un ;
2. sinon le `parent` du ticket s'il est de type Epic (Jira récent, où l'Epic est le parent) ;
3. si le ticket est une sous-tâche, on refait 1 et 2 sur son parent (au plus deux niveaux, FR-002).

L'Epic est ensuite lu seul (`fields=summary,issuetype,description`) pour son titre, son type et sa
description.

**Identifiant du champ « Epic Link »** : propre à chaque instance (`customfield_10xxx`). Il est
retrouvé une fois par point d'accès Jira par `GET /rest/api/2/field`. On retient le champ dont
`schema.custom` vaut `com.pyxis.greenhopper.jira:gh-epic-link`, ou à défaut celui nommé
« Epic Link ». Le résultat est gardé en mémoire pour la durée de vie de l'outil, y compris
« aucun ». L'identifiant n'est pas stocké : une réinstallation de Jira peut le changer.

**Rationale** : la 022 ne lit que `parent`. Sur Jira Server / Data Center, le cas de
l'utilisateur, le rattachement à l'Epic passe par le champ « Epic Link » (clarification Q1). La
requête dédiée évite d'élargir `TRACKED_FIELDS`, donc de toucher à l'indexation, et ne fait pas
entrer l'Epic dans `ticket_link` (FR-022).

**Alternatives écartées** :
- Ajouter le champ à `TRACKED_FIELDS` et le ranger dans `ticket_link` : la 022 en tirerait une
  famille fausse (`StoryFamily`), et la vue Jira montrerait l'Epic.
- Une JQL `issue in linkedIssues` : elle ne couvre pas le lien d'Epic.

## R2. Retrouver la page : liens distants puis description

**Décision** :

1. **Liens distants de l'Epic** (`GET /rest/api/2/issue/{epic}/remotelink`). On retient ceux dont
   `object.url` est une page du serveur Confluence configuré, reconnue par
   `ConfluencePageAddress` (formes `viewpage.action?pageId=`, `/spaces/…/pages/<id>/…` et
   `/display/…`). Un lien `/display/ESPACE/Titre` se résout par `ConfluenceClient.resolve`.
2. **À défaut, adresses citées par la description de l'Epic** : URL du même hôte que Confluence,
   extraites du texte (syntaxe wiki `[titre|url]` et URL nues), ramenées aux mêmes formes.

Les candidates sont dédoublonnées par identifiant de page, dans l'ordre des liens puis du texte.

- **Une seule** : c'est la feature.
- **Plusieurs** : aucune n'est retenue (Q2 → C). La story est dans l'état `AMBIGUOUS` avec la liste
  des candidates, et rien n'est transmis tant que l'utilisateur n'a pas choisi.
- **Aucune** : état `NONE`, avec la raison de FR-006.

Une adresse d'un autre hôte est comptée à part, pour la raison « page sur un autre serveur ».

**Rationale** : les liens distants sont la forme normale du lien Jira ↔ Confluence (« Mentionné
dans », « Lien vers une page »). La description couvre les Epics où la page est seulement collée
en texte.

## R3. Lire une page hors des racines indexées

**Décision** : un nouveau cas d'usage `ReadFeaturePage` lit la page par le port existant
`ConfluenceClient` :

- `page(endpoint, id)` donne le titre, la version et la date ;
- `content(endpoint, id, ref)` donne le découpage en sections (h2) déjà utilisé par l'indexation.

Le texte est gardé dans une table de cache `feature_page`, par projet et par page. Il est partagé
par les stories d'un même Epic et relu seulement quand la version change (R8). La page n'entre pas
dans l'index de connaissance : elle n'est pas trouvée par la recherche si elle n'est sous aucune
racine.

Une page protégée (403) ou supprimée (404) met la feature dans l'état `UNREADABLE` (FR-021).

**Rationale** : FR-005 veut la page même hors des racines. L'ajouter à l'index ferait d'une racine
implicite un effet de bord.

## R4. Ce qui est gardé : la feature de la story

**Décision** : une table `story_feature` (V40), une ligne par story :

- le mode `AUTO`, `CHOSEN` ou `EXCLUDED` ;
- l'Epic (clé, titre) ;
- la page retenue (id, titre, adresse) ;
- les candidates (JSON borné à 20) ;
- l'état et la raison ;
- la date de la dernière vérification.

En mode `AUTO`, tout est recalculé à chaque résolution (R7). En mode `CHOSEN` ou `EXCLUDED`, le
choix de l'utilisateur est gardé et seules la page et sa version sont vérifiées (FR-010).

La ligne est supprimée avec la story (`ON DELETE CASCADE`).

**Rationale** : sans ligne, le mode est `AUTO`. La ligne garde le dernier résultat pour un
affichage immédiat et le fonctionnement hors ligne (FR-020).

## R5. Fiabilité : une sorte de source « Feature »

**Décision** : `SourceOrigin.FEATURE("feature", "Feature")`, réglable, avec le défaut
`REFERENCE` dans `ReliabilitySettings.defaultLevel` (Q3 → C).

- La rubrique de fiabilité des réglages du projet (016) liste les sortes réglables : la ligne
  « Feature » y apparaît sans écran nouveau.
- La contrainte `CHECK` de `project_source_reliability.origin` (V27) n'accepte pas `FEATURE` :
  V40 reconstruit la table (SQLite ne modifie pas une contrainte) en recopiant les lignes.
- La feature est transmise avec `source="feature"` et ce niveau, quelle que soit la racine
  Confluence qui contient éventuellement la page.

**Rationale** : la feature a son propre rôle, distinct d'une page Confluence quelconque. Un réglage
par projet suit le mécanisme existant.

## R6. Transmission à la rédaction : place réservée avant les documents désignés

**Décision** : un port applicatif `StoryFeatures` (`application/feature`) avec
`Optional<FeatureText> forStory(Session session, int room)`. Il rend :

- les sections de la page dans leur ordre, jusqu'à `room` ;
- un indicateur « coupée » ;
- la provenance (titre, adresse, version, date, niveau R5).

Dans `SelectKnowledge.select`, la feature est ajoutée juste après la fiche générale et les rôles,
avant les documents @-mentionnés :

- **Place** : `KnowledgeBudget.feature()`, égal à `mentionedPart`, soit 8 000 caractères en budget
  standard, proportionnés au modèle (008).
- **Décompte** : elle compte dans `left(...)` comme les autres parts, donc ne peut pas être
  évincée par la recherche (FR-013).
- **Doublons** : sa référence (`pageRef` sans ancre) entre dans `designated`, ce qui empêche
  `documents()` de redonner une section de la même page (FR-016).
- **Page coupée** : elle devient une demande d'exploration `FOUND` (025) sur le texte complet.
  `ExploringKnowledge` la traite déjà pour les quatre opérations `@Drafting` (FR-015).

Les opérations sans `@Drafting` (questions par `StartQuestioning`, `AnswerQuestion`, `NextBatch`)
reçoivent aussi la feature, car elle est dans `select`, mais sans exploration du reste, comme
aujourd'hui pour les documents.

**Sections les plus utiles** : l'ordre de la page est gardé. L'introduction et les premières
sections définissent la feature, et l'exploration ciblée sert à aller chercher le reste. Un
classement par similarité demanderait d'indexer la page (écarté en R3).

## R7. Quand résoudre : à l'ouverture de la story, en arrière-plan

**Décision** :

- `GET /api/sessions/{id}/feature` rend tout de suite la dernière résolution gardée. Si elle a
  plus de 5 minutes, ou s'il n'y en a pas, il lance une résolution en arrière-plan (fil virtuel)
  et rend `refreshing: true`. Le front relit une fois la résolution finie, sans bloquer la page
  (SC-007).
- Une story sans ligne a sa première résolution faite à cette ouverture.
- Les opérations qui rédigent et la conversation lisent la feature gardée. Elles revérifient
  seulement la version de la page (R8), pas l'Epic : le changement d'Epic est suivi à
  l'ouverture (FR-019).
- `PUT /api/sessions/{id}/feature` change le mode et résout aussitôt.
- La resynchronisation d'un ticket lié (017, `RefreshImportedText`) ne déclenche rien : la
  réouverture de la story suffit, et cela évite une requête Jira par ticket à chaque passage.

## R8. Fraîcheur de la page et hors ligne

**Décision** :

- **Avant chaque usage** (rédaction ou tour de conversation) : `ConfluenceClient.page(id)`, soit
  une requête légère, pour comparer la version au cache.
- **Version changée** : le contenu est relu.
- **Erreur réseau** : le cache est utilisé, marqué non vérifié. La provenance porte
  « non vérifiée » et la story l'affiche (FR-020).
- **404 ou 403** : la feature passe `UNREADABLE` et rien n'est transmis (FR-021).
- **Débit** : la vérification est faite au plus une fois par minute et par page, pour ne pas
  appeler Confluence à chaque tour d'une conversation rapide.

## R9. Conversation : la feature de la story de la question

**Décision** : dans `Converse`, les sources du tour sont, dans l'ordre :

1. l'écran (028) ;
2. **la feature** ;
3. la spécification discutée ;
4. les documents désignés.

La feature est celle de la story désignée :

- par l'écran de la question (STORY ou VERSION) ;
- sinon, pour une conversation de story, par cette story, sauf si la question est partie « sans
  contexte ».

Pour distinguer « sans contexte » (Retirer) de « pas d'écran » :

- `MessageInput` reçoit `withoutContext: boolean`, vrai quand l'utilisateur a retiré le contexte
  dans le panneau ;
- le message le garde dans une nouvelle colonne `conversation_message.context_withdrawn`
  (V40, `INTEGER NOT NULL DEFAULT 0`). On n'élargit pas le `CHECK` de `context_kind` (V39), ce qui
  forcerait à reconstruire la table des messages et ses clés étrangères.

La feature prend sa place sur le budget des sources de conversation, avec la même part que pour
la rédaction (`feature()`). Une page coupée est signalée à l'agent, qui peut l'explorer par son
outil d'exploration (025), dont la cible accepte la référence de la page.

**Libellé « L'agent voit »** : `ResolveScreenContext.label` ajoute « · feature : <titre> » quand
la story a une feature transmissible (FR-011). La trace de la question le garde.

**Consigne de l'agent** : une phrase dans `converse-agent.txt` explique que la source
`source="feature"` est la description métier de la feature dont la story fait partie et sert de
référence pour cette story. La consigne change, donc l'évaluation doit être relancée, avec un cas
« réponse seulement dans la feature » (SC-002).

## R10. Choisir une page

**Décision** : le choix accepte une adresse Confluence (même résolution que l'ajout de racine,
`ConfluenceClient.resolve`, refus `OTHER_HOST` et `NOT_A_PAGE`) ou un identifiant de page. Le
front propose aussi :

- les candidates de l'état `AMBIGUOUS` ;
- la recherche existante des documents à @-mentionner (`GET /api/projects/{id}/mentions`),
  filtrée sur Confluence. La page est retenue par sa référence, ramenée à l'identifiant.

Le choix est refusé si Confluence n'est pas configuré (`CONFLUENCE_NOT_CONFIGURED`, existant).

## R11. Périmètre Jira et passerelle MCP

**Décision** :

- `JiraScope`, `ticket_link`, l'index et la vue Jira ne sont pas touchés. L'Epic et le ticket
  intermédiaire sont lus par requête directe et ne sont gardés que dans `story_feature` (clé et
  titre de l'Epic) (FR-022).
- `GetFeature` et les outils MCP ne changent pas (Q4 → A, FR-023).
- Un test d'architecture vérifie que `application/feature` ne dépend pas de `application/agent`
  ni de `mcp`.

## R12. Front : la feature sur la story

**Décision** : un composant `sw-story-feature` (`features/story-feature/`), chargé avec les pages
de la story (questionnaire, story non rédigée de la 026, page de spécification) :

- une ligne « Feature : <titre> » avec un lien vers la page, l'Epic (clé, titre, lien) ou
  « choisie », et la date de version ;
- dans les autres états, une phrase et une action « Choisir une page » ;
- un menu « Changer de page », « Écarter », « Revenir à l'automatique ».

Le choix se fait dans une boîte de dialogue (CDK) : champ d'adresse, candidates, recherche.
Aucune importation n'est ajoutée à la coquille : le bundle initial n'est pas touché, la page de la
story étant chargée à la demande.
