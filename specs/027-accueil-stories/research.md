# Recherche : accueil « où j'en suis » et une seule liste des stories (027)

Relevé du code fait avant le plan : `SessionResource.list`, `SessionViews.SessionSummary`,
`ManageSessions.list`, `ImplementationStatus`, `LinkedJiraTicket.SyncState`, `ListedIssues`,
`SqliteListedIssues`, `IssueFilters`, `ProjectIssuesResource`, pages `sessions`, `jira-issues`,
`conversation`, menu (`main-nav`, `nav.ts`), `project-switcher`, visite guidée (`tour-stops`).

## R1. L'état d'une story : une règle du domaine, exposée dans la liste

- **Décision** : `StoryProgress.of(state, latestVersion, syncState, ticketChanged, lostJiraKey,
  implementationStatus, readable)` dans `domain/session`, rend `StoryStage` et `NextAction`
  (tableau dans data-model.md). `SessionSummary` gagne `stage`, `nextAction` et `lastActivityAt`.
- **Pourquoi** : la page Spécifications calcule déjà un libellé côté front (`sessions.page.ts`,
  `STATES`, cas « Pas encore rédigée ») ; l'accueil et la page Stories en ont besoin à l'identique
  et l'action suivante est une règle métier (testable par table, couverte par JaCoCo).
- **Écarté** : calcul dans le front (règle dupliquée entre deux pages, non couverte par JaCoCo).

## R2. Données nécessaires à la liste

- `GET /api/sessions` lit déjà tous les liens (`tickets.all()`) : l'état de synchro y est.
- **Ticket modifié** : même règle que la 026 (`RefreshImportedText.changed`) pour une story sans
  version ; pour une story rédigée, `CONFLICT` du lien suffit (la détection reste à la poussée).
  Le calcul lit l'index Jira ticket par ticket : on le fait pour les seules stories liées sans
  version (peu nombreuses), via une lecture groupée des dates de l'index
  (`KnowledgeIndex` : dates de mise à jour des tickets d'une liste de clés).
- **Lien perdu** (024) : le dépôt `lost_jira_link` est lu en une fois pour le projet.
- **Dernière activité** : `max(session.updated_at, date de la dernière version)`. La session n'est
  pas resauvée à la création d'une version (`GenerateSpecification`), d'où la seconde date :
  `SpecificationVersionRepository` gagne une lecture groupée « dernière version par session »
  (numéro et date) qui remplace l'appel `lastNumber` par session de `ManageSessions.list`.
- Tri par dernière activité décroissante, fait côté serveur.

## R3. Tickets arrivés : la vue Jira filtrée sur les tickets non liés

- **Décision** : `IssueFilters` gagne `unlinked` ; `SqliteListedIssues.filtered` ajoute
  `and x.session_id is null`. `GET /api/projects/{id}/jira-issues?unlinked=true&size=10` (tri par défaut,
  date de mise à jour décroissante ; filtres label et terminés de la 024 inchangés). Le total
  (`total` de la page) donne le « N tickets à reprendre ».
- **Écart avec FR-006** (« les plus récemment créés ») : l'index Jira ne garde pas la date de
  création, seulement `source_updated_at`. Trier par mise à jour évite une migration et une
  réindexation ; pour un ticket non repris, une mise à jour récente est aussi un signal d'arrivée.
  La spec est corrigée en ce sens.

## R4. Accueil et conversation

- **Décision** : l'accueil prend la route `''` ; la conversation passe à `/conversation`
  (`/conversations/:cid` inchangé). « Demander à l'agent… » navigue vers `/conversation` avec
  `history.state.ask` : la page de conversation crée la conversation et envoie la question
  (extension du `prefill` de la 026, qui préremplit sans envoyer).
- **Pourquoi** : aucune nouvelle API ; la conversation reste celle de la 010 (consentement Copilot
  demandé comme aujourd'hui au premier envoi).

## R5. Page Stories à onglets

- **Décision** : `sessions.page.ts` devient `features/stories/stories.page.ts` (`/stories`), avec
  un `mat-tab-nav-bar` (« Stories », « Tickets Jira ») et un `router-outlet` enfant ; l'onglet
  Tickets Jira (`/stories/tickets`) charge `JiraIssuesPage` sans changement de comportement (titre
  interne retiré). Filtre par étape (`stage`) ajouté à la recherche par titre ou clé existante.
- **Redirections** : `/sessions` → `/stories`, `/jira` → `/stories/tickets` ; `/sessions/:id…` et
  `/jira/:key` inchangés (adresses de travail, liens externes et MCP).
- **Autres références** : `nav.ts` (entrée active du menu), `project-switcher` (retour à la liste au
  changement de projet), `tour-stops` et `tour.service` (arrêts de la visite).

## R6. Vocabulaire

- Menu : « Accueil », « Stories », « Conversation » ; plus d'entrée « Spécifications » ni
  « Tickets Jira ».
- « Nouvelle spécification » → « Nouvelle story » (route `/nouveau`, titre et bouton) ;
  « Supprimer la spécification » → « Supprimer la story » ; titres de pages et annonces.
- Les pages d'une spécification (versions) gardent « spécification » : c'est le contenu.

## R7. E2E existants

Les E2E qui ouvrent `/` pour la conversation passent à `/conversation` ; ceux qui ouvrent
`/sessions` ou `/jira` suivent la redirection ou visent les nouvelles adresses ; libellés du menu
et de la page de liste adaptés.

## R8. Écarts relevés à l'implémentation

- **Visite guidée** : un arrêt « Où vous en êtes » s'ajoute en tête (13 arrêts au lieu de 12) ; les
  arrêts de la conversation passent à `/conversation`, ceux de la liste et de la vue Jira à
  `/stories` et `/stories/tickets`.
- **Clé Jira dans le menu** : l'entrée « Tickets Jira » portait la clé du projet ; l'onglet ne la
  porte plus, la vue la dit dans son texte d'introduction.
- **Date de dernière activité** : une version créée compte comme activité de la story ; le tri
  de `ManageSessions.list` en tient compte (avant : date de modification de la session seule).
- **Liens perdus** : lus en une fois (`LostJiraLinks.sessions()`), comme la dernière version de
  chaque session (`SpecificationRepository.latest`), pour garder la liste en une poignée de requêtes.
