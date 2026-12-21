# Research: Relire et retoucher un ticket repris tel quel (037)

Constats tirés du code de `main` (16dbd30). Chemins relatifs à `backend/src/main/java/fr/kawamind/`
sauf mention.

## État des lieux

- Story reprise telle quelle (026) : `LinkedJiraTicket.asIs` (version 0, `IN_SYNC`), texte dans
  `importedText` (`MAX_IMPORTED_TEXT` = 100 000, V38), besoin de la session = ce texte tronqué à
  `Need.MAX_LENGTH` (`ImportJiraIssue` 145-151). `SyncState` : `IN_SYNC`, `LOCAL_AHEAD`, `CONFLICT`.
- Discussion (011) : `ProposeRevision.require` refuse `version < 1` (236-239) ; la proposition passe
  par `llm.revise` (`prompts/revise-specification.txt`), contenu structuré `SpecificationContent`,
  `ProposalStore` en mémoire (TTL 30 min, sans contrôle de base), acceptation `AcceptAiEdit`.
- Envoi (`PushToJira.run`) : exige une `SpecificationVersion` ; conflit par
  `ConflictDetector.changedSince`, `jiraDiff` par `TicketReferences` ; `TAKE_JIRA` restructure par
  le modèle ; succès → `ticket.pushed(...)` puis `references.exchanged(...)`.
- `RefreshImportedText` : relit Jira sans modèle et remplace `importedText` et le besoin (story sans
  version seulement).
- Séance (021) : `PrepareInterview.specs` (169-172), `start` (95), `pending` (127-133),
  `RunInterview.startForSpecification` (88-94) exigent une version ; `Walkthrough.stops()` construit
  les arrêts depuis `SpecificationContent` ; points ancrés par `Anchor(element, step, alternative)`,
  `anchor_element` ≤ 20 caractères ; révision par `InterviewRevision.propose` → `ProposeRevision` +
  `InterviewOutcome` (structuré) ; compte rendu `InterviewReport.render` sur `SpecificationContent`.
- Agents : `GetFeature` sert `importedText`, `written=false`, quand il n'y a pas de version (214-221).

## R1 — Le texte du ticket reste dans `importedText`, avec un historique

- **Decision** : `importedText` reste le texte de travail courant. Nouvelle transition
  `LinkedJiraTicket.textEdited(text)` : remplace le texte, passe en `LOCAL_AHEAD` (garde `CONFLICT`),
  ne touche ni la référence Jira (`lastKnownUpdated`, `lastKnownDescriptionHash`) ni la version (0).
  Le besoin de la session suit (tronqué comme à l'import), ce qui fait partir « Rédiger la
  spécification » du texte retouché (FR-011) sans toucher `StartQuestioning`.
  Historique : table `ticket_text_edit` (V46) — une ligne par retouche : origine `AI`, `MANUAL`,
  `INTERVIEW`, `JIRA` (reprise de la version Jira), texte avant, texte après, date, discussion ou
  séance d'origine.
- **Rationale** : tous les lecteurs actuels (`GetFeature`, `ResolveScreenContext`, `SessionViews`)
  lisent déjà `importedText` : FR-011 sans changement de lecture. L'historique répond à FR-006.
- **Alternatives** : créer une `SpecificationVersion` « texte libre » (écarté : la story deviendrait
  « rédigée », `TraceabilityValidator` et tout l'outillage structuré s'appliqueraient, contraire à
  FR-003/FR-005) ; colonne d'historique JSON sur le lien (écarté : non bornée, non interrogeable).

## R2 — Proposition de l'IA sur un texte libre : nouvelle opération `revise-ticket-text`

- **Decision** : `ProposeRevision` aiguille selon le contexte : version ≥ 1 → chemin actuel ; pas de
  version et ticket lié → `ProposeTicketText` (nouveau cas d'usage, même discussion, mêmes événements
  de tour `REVISION`, même consentement COPILOT, même `requireEditable`, même exigence d'un message
  USER). Port `ConversationLlm.reviseTicketText(TicketTextRequest)` → AI Service
  `TicketTextAi` (`@SystemMessage(fromResource = "prompts/revise-ticket-text.txt")`, marqueur
  `[operation:revise-ticket-text]`), sortie `{changed, text, summary}` (schéma strict). Validation :
  texte non vide, ≤ 100 000 caractères ; `changed=false` → tour terminé « rien à changer » comme
  aujourd'hui. Pas de `TraceabilityValidator` (FR-003).
  Le texte du ticket et les messages sont passés en contenu utilisateur, séparés des consignes
  (constitution V) ; un test d'injection (« ignore les consignes… » dans le ticket) est ajouté.
- **Rationale** : la discussion, le panneau, le flux de tour et le consentement existent ; seule la
  forme de sortie change.
- **Alternatives** : réutiliser `revise-specification` en mettant le texte dans `details` (écarté :
  le modèle restructurerait, sortie validée comme une spécification) ; édition par diff/patch
  produit par le modèle (écarté : plus fragile que le texte entier, borné à 100 000 caractères).

## R3 — Propositions de texte : magasin dédié avec contrôle de la base

- **Decision** : `TicketTextProposals` (application, en mémoire, TTL 30 min comme `ProposalStore`) :
  `id`, `sessionId`, `baseHash` (empreinte du texte de départ), `text`, `unifiedDiff`
  (`TextDiff.unified(base, text, "Texte actuel", "Proposition")`), `origin` (`DISCUSSION` ou
  `INTERVIEW`), `conversationId`, `interviewId`. Acceptation `AcceptTicketText` : refus
  `STALE_PROPOSAL` (nouveau code) si l'empreinte du texte courant ≠ `baseHash` (FR-014), sinon
  `textEdited` + ligne d'historique ; pour une séance, marque la spec de séance appliquée.
- **Rationale** : `ProposalStore.Proposal` porte un `SpecificationContent` obligatoire et un numéro
  de version ; un magasin séparé évite des champs nuls partout. Le contrôle de base manque aujourd'hui
  côté spécification ; il est requis ici par FR-014.
- **Alternatives** : persister les propositions (écarté : même cycle de vie que les propositions
  actuelles, perdues au redémarrage, ce qui est accepté depuis la 011).

## R4 — Saisie directe

- **Decision** : `EditTicketText.run(sessionId, text, baseHash)` : `requireEditable`, story liée sans
  version, texte non vide ≤ 100 000, `baseHash` égal à l'empreinte courante sinon `STALE_PROPOSAL`
  (deux onglets), puis `textEdited` + historique `MANUAL`. Front : bouton « Modifier le texte »,
  éditeur `textarea` Markdown avec aperçu, Enregistrer / Annuler.
- **Rationale** : la plus simple des retouches ; aucun appel au modèle (SC-002).

## R5 — Envoi vers Jira du texte retouché

- **Decision** : `PushToJira.runText(sessionId, confirm, resolution)` (même classe, chemin sans
  version) : même `ConflictDetector.changedSince`, même `Conflict` avec `jiraDiff` ; écrit
  `markup.toWiki(importedText)` ; succès → `ticket.pushed(0, updated, hash, now)` (IN_SYNC) puis
  `references.exchanged`. Le texte local n'est pas remplacé par la relecture Jira (évite le bruit
  d'aller-retour de conversion). Résolutions : `OVERWRITE` (écrit), `TAKE_JIRA` → même effet que
  `RefreshImportedText` (texte Jira converti **sans modèle**, historique `JIRA`, confirmation côté
  front car les retouches non envoyées sont abandonnées — FR et US2-3), `INTEGRATE` non proposé pour
  un texte de ticket. Front : bouton « Envoyer vers Jira » sur la fiche de la story non rédigée quand
  l'état est `LOCAL_AHEAD` ou `CONFLICT` ; boîte de conflit existante (`conflict-dialog`).
- **Rationale** : la détection de conflit et la boîte de la 035 sont réutilisées telles quelles.
- **Alternatives** : cas d'usage séparé `PushTicketText` (possible si `PushToJira` devient trop
  long ; décision laissée à l'implémentation, même contrat).

## R6 — Séance de relecture d'un texte de ticket

- **Decision** :
  - `interview_spec` gagne `ticket_text TEXT` (V46, nullable) : instantané du texte du ticket au
    démarrage de la séance ; `version = 0` signifie « texte du ticket ». `PrepareInterview.specs`,
    `start`, `RunInterview.startForSpecification`, `view` et `read` acceptent une story liée sans
    version (instantané au lieu du numéro de version).
  - Passages : `TicketPassages.of(markdown)` (domaine) découpe par titres Markdown (`#`…`###`), à
    défaut par paragraphes (lignes vides) ; clés `P-01`… (≤ 20 caractères, compatibles avec
    `anchor_element`). `Walkthrough` gagne un constructeur depuis les passages et le genre d'arrêt
    `PASSAGE`. Validation d'ancre : la clé existe dans les passages de l'instantané.
  - Points : seulement `REMARK` et `QUESTION` (pas d'hypothèses ni de questions ouvertes
    pré-remplies, spec Assumptions) ; exclusions vides.
  - Compte rendu : `InterviewReport` reçoit une source de libellés indépendante de
    `SpecificationContent` (« Passage 3 — <titre ou premiers mots> » + citation).
  - Révision : `InterviewRevision.propose` aiguille vers `ProposeTicketText` avec le message des
    décisions (même format) ; le modèle reçoit les points tranchés et la liste des reportés ; la
    garantie « points reportés listés » est donnée en code : la proposition est refusée et
    redemandée une fois si un point `CHANGE`/`REMOVE` n'a produit aucun changement du passage
    concerné ; les points reportés vont au compte rendu et aux « à reporter » comme aujourd'hui.
    Acceptation → `applied_version = 0` sur la spec de séance.
  - Liste des stories : `StorySummaries` expose `reviewable` (lisible et, soit version avec points en
    attente, soit story liée sans version) ; la case de sélection suit `reviewable`.
  - Front : `sw-interview-ticket-text` (rendu des passages avec `data-anchor`, réutilise la sélection
    de `selection.ts`), branché dans `interview.page.ts` et la page de préparation quand
    `version === 0`.
- **Rationale** : la séance garde son déroulé (arrêts, points, compte rendu, révision par la
  discussion) ; seule la source des éléments change.
- **Alternatives** : séance libre sans passages (écarté : les points n'auraient pas d'ancre, compte
  rendu moins lisible) ; découpage par phrases (écarté : trop d'arrêts).

## R7 — Ticket non repris (034)

- **Decision** : aucune nouvelle reprise implicite côté serveur. La fiche d'une story n'existe
  qu'après reprise : l'onglet Tickets la reprend déjà telle quelle par « Traiter » (034, sans
  modèle), et la sélection pour une séance part de la liste des stories. FR-012 est couvert par ce
  parcours ; un test E2E le vérifie (Traiter → Modifier le texte).
- **Rationale** : pas de second chemin de reprise à maintenir.

## R8 — Verrou, surveillance, agents

- `SpecificationLock.requireEditable` dans `ProposeTicketText`, `AcceptTicketText`, `EditTicketText`,
  `PushToJira.runText` et l'ajout à une séance (règle ArchUnit existante).
- Surveillance (035) : la retouche ne déplace pas la référence ; le bandeau « ticket modifié » et la
  confirmation avant d'écrire s'appliquent aussi à l'acceptation et à l'enregistrement (garde du
  front existante, étendue à ces deux actions).
- `get_feature` : ajoute `localChanges: true` quand le lien est `LOCAL_AHEAD` ou `CONFLICT` sur une
  story sans version (FR et US5-1) ; description de l'outil mise à jour.

## R9 — Évaluation LLM

- Nouvelle consigne `revise-ticket-text.txt` : entrées rejouées dans `e2e/fixtures/llm` pour les E2E
  (discussion et révision de séance), cas ajoutés à la suite d'évaluation (`eval`) : changement
  demandé appliqué, passages non demandés inchangés, mise en forme conservée, injection ignorée.
  L'exécution réelle consomme des crédits Copilot : **accord du mainteneur requis** avant de la
  lancer.
