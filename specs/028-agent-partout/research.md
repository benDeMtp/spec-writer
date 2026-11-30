# Research: L'agent disponible sur tous les écrans (028)

## R1 — Le panneau dans la coquille de l'application

**Decision** : un composant `sw-agent-panel` placé dans `app.ts`, troisième colonne de la grille
de la coquille, à droite de `<router-outlet />`. Il est chargé par `@defer` à la première
ouverture, pas dans le bundle initial. Le bouton « Agent » (petit, toujours là) est dans
l'en-tête de la coquille. Largeur réglable par poignée (même logique que la discussion de la
spécification, clé `sw.agentPanelWidth`), état ouvert / fermé dans `localStorage`
(`sw.agentPanelOpen`).

Sous 1 100 px de large, le panneau passe par-dessus l'écran (position fixe, pleine largeur, fond
qui masque), avec focus piégé (CDK `cdkTrapFocus`, déjà dans le bundle par les dialogues).

Le panneau et le bouton sont masqués :
- en présentation de séance (`PresentationService.active()`, 021) ;
- sur l'assistant de premier lancement (`/premiers-pas/...`, route sans projet) ;
- sur la vue plein écran `/conversation` et `/conversations/:cid` (R9).

**Rationale** : le panneau doit survivre au changement de page (FR-003) : seule la coquille ne
change pas. Le bundle initial est à 499,75 ko pour un seuil d'alerte à 500 ko (027) : le fil de
conversation (≈ 1 200 lignes) et ses dépendances doivent rester dans un morceau chargé à la
demande.

**Alternatives** : `MatSidenav` (poids du module Material, comportement de glissement inutile) ;
route auxiliaire nommée (`outlet: 'agent'`) : l'URL change et l'historique du navigateur se
mélange avec la navigation principale.

## R2 — Contexte d'écran : déclaré par la page, résolu par le serveur

**Decision** : un service front `AgentContext` (racine) avec un signal `screen`. Chaque page qui
montre un objet le déclare à son affichage et l'efface à sa destruction :

| Écran | Contexte | Libellé affiché |
|---|---|---|
| `/sessions/:id` | `{ kind: 'STORY', sessionId }` | « Story AUR-7 · Conflits » ou « Story · Conflits » |
| `/sessions/:id/versions/:n` | `{ kind: 'VERSION', sessionId, version }` | « Conflits, v3 » |
| `/jira/:key` | `{ kind: 'JIRA_ISSUE', key }` | « Ticket AUR-9 · titre » |
| autres écrans du projet | aucun | « Projet Aurora » |

Le front n'envoie que la référence (`kind` et identifiants). Le serveur relit l'objet, calcule
le libellé et le contenu transmis à l'agent. Il ne fait jamais confiance à un texte venu du
navigateur.

**Rationale** : la page connaît déjà l'objet affiché. Le serveur doit relire l'objet de toute
façon pour le donner à l'agent, et vérifier qu'il appartient au projet courant et, pour un ticket,
au périmètre Jira (024).

**Alternatives** : déduire le contexte de l'URL dans la coquille (fragile, dupliquerait le
routage) ; envoyer le contenu depuis le navigateur (volume, confiance).

## R3 — Écrans de la connaissance

**Decision** : aucun écran ne montre aujourd'hui un seul ADR ou un seul document (les pages
`/projet/connaissance` et `/projet/connaissance/adr` sont des listes). Ils déclarent le projet
seul. La spec a été ajustée (FR-006, hypothèses).

## R4 — Transport et trace du contexte d'un message

**Decision** : `POST /api/conversations/{cid}/messages` reçoit un champ facultatif
`context: { kind, sessionId?, version?, key? }`. `Converse.send(conversationId, text, ScreenRef)`
résout le contexte par un nouveau cas d'usage `ResolveScreenContext` (application) qui rend un
`ScreenContext(kind, ref, label, sources)` ou une erreur.

La trace est gardée sur le message de l'utilisateur, migration **V39** :
`conversation_message.context_kind`, `context_ref`, `context_label` (NULL : aucun contexte).
`MessageView` gagne `context: { kind, ref, label } | null`, affiché au-dessus de la bulle de la
question (FR-010).

Le tour relit le contexte au moment où il tourne, à partir de `context_kind` et `context_ref`.
Une relance (`retry`) repart donc avec le même contexte.

**Rationale** : le contexte appartient au message (FR-010 : un message garde le contexte avec
lequel il est parti). Garder la référence suffit à le rejouer ; le contenu reste à sa source.

## R5 — Ce que l'agent reçoit pour chaque contexte

**Decision** : le contexte passe en tête des sources du tour, comme la spécification discutée
de la 011, dans la part `budget.discussedSpecification()` :
- **VERSION** : sections de **cette** version (pas la dernière), `spec:<session>@v<n>#<ancre>`,
  par la logique de `DiscussionSources` généralisée à une version donnée ;
- **STORY** : avec au moins une version, comme VERSION sur la dernière ; sans version, le texte
  du ticket importé (026, `imported_text`), sinon le besoin saisi. Une source `SPECIFICATION`
  de ref `spec:<session>`, coupée à la part ;
- **JIRA_ISSUE** : l'élément `TICKET` de l'index (`KnowledgeIndex.find`). Hors périmètre
  (`JiraScope`) : aucune source, et le libellé dit « hors périmètre » (cas limite de la spec) ;
  ticket absent de l'index : erreur `NOT_FOUND` lisible, rien n'est envoyé.

L'agent est prévenu par `AgentRequest.about`. Le `Discussed(name, version)` actuel devient
`About(label)`, une phrase courte : « L'utilisateur regarde : Conflits, v3 ». La consigne
`converse-agent` remplace sa phrase propre à la discussion par une phrase générale (« ce que
l'utilisateur regarde est en tête des sources ; "cette story", "ce ticket" le désignent »).

**Conséquence** : la consigne et `infrastructure/llm` changent : l'évaluation LLM doit être
relancée avec le vrai Copilot (`check-eval.sh`), avec l'accord du mainteneur, car elle consomme
des crédits. On ajoute un cas d'évaluation « question sur cette version sans la nommer » (SC-002).

**Alternatives** : injecter le contexte dans le texte de la question (pollue l'historique et la
mémoire résumée) ; un outil `read_screen` appelé par l'agent (un tour de plus, et l'agent peut
l'oublier).

## R6 — Une conversation par story (Q1-A)

**Decision** : la discussion 011 devient la conversation de la story. `specification_discussion`
(V22) rattache déjà une conversation à une `session` (la story), avec au plus une suivie par
story : aucun changement de schéma.

`DiscussSpecification` change sur trois points :
- `open(sessionId)` ne demande plus de version : une story pas encore rédigée ou en
  questionnaire a sa conversation ;
- le nom d'une nouvelle conversation de story est « Story : <nom> » (les anciennes gardent
  « Discussion : … ») ;
- `of(conversationId)` rend aussi une story sans version (contexte STORY de R5).

Une story **implémentée** accepte désormais des questions : `Converse.send` ne vérifie plus le
verrou. Seule la proposition de nouvelle version (`ProposeRevision`) le vérifie, comme avant.
C'est un changement par rapport à la 011, nécessaire pour poser une question sur une story
terminée depuis le panneau.

Le contexte d'écran prime sur le contexte de la story : dans la conversation d'une story, une
question posée depuis la v2 porte sur la v2. Sans contexte d'écran (contexte retiré, ou question
posée depuis un autre écran), le tour garde la story discutée, sur sa dernière version, comme
aujourd'hui.

## R7 — Quelle conversation le panneau affiche (FR-011)

**Decision** : un store front `AgentPanelStore` (racine) tient la conversation affichée et
applique les règles suivantes :
1. Écran d'une story ou d'une de ses versions : on lit la conversation de la story
   (`GET /api/sessions/{id}/discussion`). Si elle existe, on l'affiche. Sinon, on affiche une
   conversation vide « Story : <nom> », créée au premier envoi (`POST .../discussion` puis
   `POST .../messages`). Rien n'est créé à la simple ouverture.
2. Autre écran : on garde la conversation affichée. Si aucune n'est affichée (premier
   affichage, changement de projet), on prend la dernière conversation libre (liste du projet,
   `specification == null`, la plus récente), ou une conversation libre vide, créée au premier
   envoi.
3. « Nouvelle conversation » (FR-011b) : conversation libre vide, même sur une story ; elle reste
   affichée jusqu'au prochain écran de story.
4. Changement de projet : on oublie la conversation affichée et on revient à la règle 2 (FR-016).

Une réponse en cours continue quand l'utilisateur change de conversation : le flux est suivi
par conversation, comme sur la page Conversation aujourd'hui.

## R8 — La discussion de la spécification passe dans le panneau

**Decision** : la colonne de discussion de `specification.page.ts` (poignée, largeur,
`sw-discussion-panel`) est retirée. « Discuter avec l'IA » ouvre le panneau global, sur la
conversation de la story (R7, règle 1).

Le contenu propre à la discussion (« Proposer une nouvelle version », rédaction suivie, retour à
la discussion) devient une barre d'actions du panneau. Elle est affichée quand la conversation
est celle de la story de l'écran et que l'écran est une version. La proposition revient à la page
par `AgentPanelStore.proposal` (signal du type `Proposal` actuel) : la relecture par différences
reste à côté du document, sans changement (FR-013).

`?discussion=1` et `?edit=1` ouvrent le panneau. `DiscussionPanelComponent` est fondu dans le
panneau. Les tests de la 011 sont repris dans ceux du panneau et de la page.

**Risque** : c'est la partie la plus délicate, car la page de spécification fait 1 800 lignes et
la discussion y est branchée par des sorties de composant. Le store remplace ces sorties ; les E2E
de la 011 (us14) garantissent le parcours.

## R9 — La page Conversation devient la vue plein écran (Q2-A)

**Decision** : `/conversation` et `/conversations/:cid` restent (FR-018) : historique à gauche,
fil à droite, comme aujourd'hui. L'entrée « Conversation » quitte le menu (Accueil, Stories).

Le bouton « Agrandir » du panneau mène à `/conversations/<id affiché>` (ou `/conversation` sans
conversation). Le bouton « Réduire » de la vue plein écran revient à la page précédente
(`Location.back()`, sinon `/`) avec le panneau ouvert sur la même conversation.

L'historique du panneau (FR-012) réutilise `sw-conversation-list` dans un menu déroulant du
panneau. Il affiche le nom, la story concernée et la date ; renommer et supprimer y restent.

## R10 — Question depuis l'accueil

**Decision** : `HomePage.ask()` appelle `AgentPanelStore.ask(text)` : ouvre le panneau, conversation
libre vide, envoi immédiat, sans contexte (l'accueil n'a pas d'objet). Le mécanisme
`history.state.ask` de `/conversation` est gardé pour les liens existants (questionnaire
« Discuter avec l'IA » d'une story non rédigée, qui ouvre désormais le panneau sur la story).

## R11 — Visite guidée et accessibilité

**Decision** : l'arrêt « conversation » de la visite (018/027) devient l'arrêt « agent », qui vise
le bouton `data-tour="agent-toggle"` sur l'accueil. On garde 13 arrêts.

Le panneau est un `<aside aria-labelledby>` (pas un dialogue en mode large). Il prend le focus
sur son champ de saisie à l'ouverture, Échap le ferme et rend le focus au bouton. Le bouton a
`aria-expanded` et `aria-controls`. En mode étroit, le panneau est `role="dialog" aria-modal`.

## R12 — Tests

- **Domaine / application** (TDD) : `ResolveScreenContext` (chaque type, hors périmètre, absent,
  autre projet) ; `Converse` avec contexte (sources en tête, trace sur le message, relance) ;
  `DiscussSpecification.open` sans version ; envoi accepté sur story implémentée et proposition
  refusée.
- **IT** : `ConversationResourceIT` (champ `context`, `MessageView.context`) ; migration V39.
- **Front** (Vitest) : `AgentPanelStore` (règles R7), `AgentContext`, panneau (ouvrir, fermer,
  Échap, contexte affiché et retiré, agrandir), page de spécification sans colonne, accueil.
- **E2E** : `us28-agent-partout.spec.ts` (panneau persistant d'une page à l'autre ; question
  depuis une version avec contexte affiché et trace ; conversation retrouvée depuis la story ;
  proposition de version depuis le panneau ; accueil) avec rejeux `e2e/fixtures/llm/28-*.json`
  (marqueur `E2E-AGENT`). Adapter us13, us14, us15, us16, us18, us21, us27, qui passaient par la page
  Conversation, son entrée de menu ou la colonne de discussion.
- **Évaluation** : un cas « cette version » dans la suite d'évaluation, relancée (R5).
