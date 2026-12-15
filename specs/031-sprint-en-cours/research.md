# Research: Stories du sprint en cours

## R1. Source de l'information de sprint : API Agile de Jira Software

**Decision** : lire les sprints par l'API Agile de Jira Server / Data Center (`/rest/agile/1.0`),
en trois appels paginés :
1. `GET /board?projectKeyOrId={clé}&type=scrum` : tableaux Scrum du projet ;
2. `GET /board/{boardId}/sprint?state=active` : sprints actifs de chaque tableau (`id`, `name`,
   `state`, `startDate`, `endDate`) ;
3. `GET /board/{boardId}/sprint/{sprintId}/issue?jql=project={clé}&fields=key` : clés des tickets du
   sprint qui appartiennent au projet.

**Rationale** :
- Le nom, l'état et les dates du sprint arrivent en objets structurés.
- Le champ « Sprint » de l'API v2 est un champ personnalisé dont l'identifiant varie d'une instance
  à l'autre. Sur Server, sa valeur est une chaîne `…Sprint@…[id=…,state=ACTIVE,name=…]` à analyser.
  L'API Agile évite cette découverte et cette analyse.
- Un tableau peut couvrir plusieurs projets : le filtre `jql=project={clé}` ne garde que les tickets
  du projet.
- Mêmes jeton et droits que la lecture des tickets : aucun accès nouveau (principe V).

**Alternatives considered** :
- JQL `project = X AND sprint in openSprints()` sur `/rest/api/2/search`, champ Sprint découvert
  par `/rest/api/2/field` (schéma `com.pyxis.greenhopper.jira:gh-sprint`). Rejeté : le format du
  champ dépend de la version de Jira (chaîne sur Server, objet sur les versions récentes). Les dates
  ne sont pas fiables à extraire.
- Lire le champ Sprint avec chaque ticket pendant la synchronisation incrémentale. Rejeté : le
  démarrage ou la clôture d'un sprint ne modifie pas la date `updated` des tickets. La lecture
  incrémentale ne verrait donc pas un sprint qui commence.

## R2. Moment de la lecture : à chaque synchronisation Jira du projet

**Decision** : une étape « sprints » s'ajoute à l'étape Jira de `SynchronizeKnowledge`, après la
liste des clés (024). Elle s'exécute en mode complet comme en mode incrémental, et pour la
synchronisation automatique (017). L'étape remplace en entier l'état des sprints du projet :
sprints actifs et appartenances.

**Rationale** :
- Le coût est faible : quelques tableaux, un ou deux sprints actifs, des clés seules.
- La synchronisation automatique garde l'information fraîche.
- L'accueil ne lit jamais Jira (SC-004).

**Alternatives considered** : une lecture en direct à l'ouverture de l'accueil. Rejeté : elle est
lente, elle échoue hors ligne et contredit SC-004.

## R3. Échecs et absence de sprints

**Decision** : la lecture des sprints aboutit à un **résultat** parmi les suivants.

| Résultat | Cas |
|---|---|
| `AVAILABLE` | Au moins un tableau Scrum. Les sprints actifs peuvent être 0, 1 ou plusieurs. |
| `NO_AGILE` | L'API Agile répond 404 : Jira sans Jira Software. |
| `NO_BOARD` | Aucun tableau Scrum pour le projet, ou 403 sur les tableaux (jeton sans accès). |

- Une erreur réseau ou une erreur 5xx **ne remplace pas** l'état connu. Elle produit un
  avertissement au journal et une `IndexationError` non bloquante de sorte `JIRA` et de code
  `SPRINTS_UNREADABLE`.
- Le reste de la synchronisation continue.
- La date de dernière lecture réussie est gardée et affichée.

**Rationale** : FR-007 et les cas limites de la spec. L'absence de sprints n'est pas une erreur, et
Jira injoignable garde la dernière information connue.

## R4. Stockage : migration V42

**Decision** :
- `project_sprint` : `project_id`, `sprint_id`, `board_id`, `name`, `start_at`, `end_at`.
  - Seuls les sprints actifs sont stockés.
  - Clé primaire : (`project_id`, `sprint_id`).
- `ticket_sprint` : `project_id`, `ticket_key`, `sprint_id`.
  - Clé primaire : (`project_id`, `ticket_key`, `sprint_id`).
- `project_sprint_read` : `project_id` en clé primaire, `outcome`, `read_at`.

Chaque lecture réussie remplace les lignes du projet dans une transaction.

**Rationale** :
- Seul le sprint actif intéresse la feature : les sprints terminés ou futurs ne sont pas gardés
  (spec, Assumptions).
- La suppression d'un ticket de l'index (024) n'a pas à purger `ticket_sprint`. La lecture suivante
  le fait, et les requêtes joignent l'index.

## R5. Périmètre affiché

**Decision** : un ticket est « du sprint en cours » s'il remplit les trois conditions suivantes :
- il a une ligne dans `ticket_sprint` pour un sprint actif du projet ;
- il est de premier niveau, c'est-à-dire sans lien `PARENT` dans `ticket_link` (022) ;
- il est indexé et dans le périmètre du label de reconnaissance (024), s'il est réglé.

Ce sont les règles de la vue Jira (`SqliteListedIssues`), qui gagne un filtre `sprint`.

## R6. Accueil : vue `CurrentSprint`

**Decision** : le cas d'usage `application/sprint/CurrentSprint` assemble la rubrique de l'accueil.
- Il lit l'état des sprints du projet courant.
- Pour chaque sprint, il prend les tickets du premier niveau dans le périmètre, avec la story liée
  (`ListedIssue.sessionId`, `written`).
- Il calcule l'étape et l'action suivante par `StoryProgress` (027) pour les tickets liés, et
  l'action « Importer » pour les autres.
- Ordre de la liste (FR-004) :
  1. tickets à importer ;
  2. stories pas encore rédigées ;
  3. stories dont l'action suivante attend l'utilisateur ;
  4. le reste ;
  5. les tickets terminés (`statusCategory = done`), en fin de liste.

  À l'intérieur d'un rang, les tickets sont classés par clé, dans l'ordre numérique.

## R7. Page Stories : filtre et marque

**Decision** :
- **Onglet des stories** :
  - `GET /api/sessions` renvoie, pour chaque story liée à un ticket d'un sprint actif, le champ
    `sprint` (`{ id, name }`), sinon `null` ;
  - le filtre « Sprint en cours » est appliqué côté front, comme le filtre de nature (030).
- **Onglet des tickets** :
  - la vue Jira est paginée côté serveur, d'où le nouveau paramètre `sprint=true` de la
    requête, porté par `IssueFilters.sprint` ;
  - chaque ligne porte `sprint` (`{ id, name }` ou `null`).
- Le choix est gardé dans `sessionStorage`, comme les filtres de label et de terminés (024).
- Sans sprint actif (`outcome` différent de `AVAILABLE`, ou aucun sprint), la case est désactivée,
  avec une explication liée par `aria-describedby`.

## R8. Agent et MCP (FR-008)

**Decision** :
- `GetFeature.FeatureContent` gagne `sprint` (nom du sprint actif ou `null`).
- `ResolveScreenContext` ajoute « dans le sprint en cours (nom) » au libellé de la story.
- Les consignes LLM ne changent pas, et l'évaluation n'a pas à être relancée : le contexte d'écran
  est du texte de données, et le jeu d'évaluation n'en dépend pas.

## R10. L'agent conversationnel lit le sprint en cours (US3, FR-010)

**Decision** : un quatrième outil de l'agent, `current_sprint`, sans paramètre.
- **Côté application** : `TurnTools.sprint()` rend un `SprintRead`, soit les tickets devenus sources
  numérotées du tour, soit le motif de l'indisponibilité. `Converse` l'implémente à partir de
  `CurrentSprint` (R6), reçu par `withSprint(...)` sur le modèle de `withFeatures` (029). L'avancement
  des stories vient de `StorySummaries`, comme pour l'accueil.
- **Sources** : chaque ticket du sprint devient une source `TICKET` de référence `KEY`, de titre
  « Sprint 48 · KEY · titre ». Son texte, rédigé par `SprintDigest` (application), donne le sprint
  et sa fin, le statut Jira, l'étape de la story et l'action suivante, avec les mêmes mots que
  l'écran (`story-progress.ts`), ou « à importer » pour un ticket sans story. Les tickets sont
  rendus dans l'ordre des rangs (R6).
- **Étape** : la lecture compte comme une étape de recherche, montrée « Sprint en cours », et se
  fait au plus une fois par réponse. Elle ne lit jamais Jira : seulement l'état local.
- **Indisponibilité** : `<sprint-indisponible>` donne le motif en clair : aucun sprint en cours,
  Jira sans sprints, aucun tableau Scrum, sprints pas encore lus, ou Jira non configuré.
- **Consigne** (`converse-agent.txt`) : l'outil est ajouté à la liste des outils, à la règle de
  sécurité (`<sprint-indisponible>`) et à « Chercher avant de répondre » : l'appeler quand la
  question porte sur le sprint, l'itération ou ce qui reste à faire dans le sprint, et ne pas
  chercher ces tickets par `search_knowledge`.
- **Évaluation** : `eval/conversation/cases.json` gagne un état de sprint fictif (Aurora, sprint
  « Sprint 12 ») et deux cas `CITATION` sur le sprint. `ConversationRuns` donne cet état à
  `Converse`. L'empreinte change (consigne et `infrastructure/llm`) : l'évaluation réelle est relancée.

**Rationale** : un outil ne coûte rien aux questions sans rapport avec le sprint (spec US3,
scénario 3). Rendre les tickets comme des sources les rend citables et cliquables, sans nouveau
format de réponse.

**Alternatives considered** : un résumé du sprint ajouté d'office à chaque tour. Rejeté : il
alourdit chaque requête et l'agent le citerait hors de propos.

## R9. Tests

**Decision** :
- **Unitaires** :
  - `CurrentSprint` : ordre, terminés, absence de sprint, résultats ;
  - l'étape « sprints » de la synchronisation : remplacement, erreur non bloquante, état gardé ;
  - `JiraRestClient` : analyse des réponses Agile.
- **IT avec WireMock** :
  - les trois appels Agile, avec le 404 → `NO_AGILE` ;
  - `GET /api/projects/{id}/sprint` ;
  - le filtre `sprint=true` de la vue Jira.
- **Front (Vitest)** : rubrique de l'accueil, filtre et marque de la page Stories.
- **E2E `us31-sprint-en-cours`** : WireMock rend un tableau, un sprint actif et trois tickets, puis
  le test vérifie l'accueil, le filtre et axe.
