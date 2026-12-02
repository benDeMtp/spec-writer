# Feature Specification: L'agent disponible sur tous les écrans

**Feature Branch**: `feature/031-agent-partout`

**Created**: 2026-11-30

**Status**: Draft

**Input**: User description: "Agent disponible partout (chantier 3 de la refonte UX) : l'agent accessible depuis n'importe quel écran, sans quitter ce qu'on regarde ; un panneau latéral persistant, qu'on ouvre et ferme, qui reste ouvert d'une page à l'autre ; contextuel : il sait ce que l'utilisateur regarde et le prend en compte sans qu'on ait à le lui redire ; les conversations restent lisibles et retrouvables."

## Contexte

Depuis la 027, l'outil s'ouvre sur l'accueil « où j'en suis ». Pour parler à l'agent, il faut
aller sur la page Conversation (liste des conversations à gauche, fil à droite) et lui redire de
quoi on parle : la story, sa version, le ticket. Sur une spécification, « Discuter avec l'IA »
(011) ouvre une discussion rattachée à la story, à côté du document, qui peut proposer une nouvelle
version relue par différences. Deux endroits, deux manières de parler au même agent, et toujours un
changement d'écran.

L'utilisateur trouve qu'il y a trop de clics et veut être aidé par des questions là où il travaille.
Ce chantier rend l'agent présent partout : un panneau qu'on ouvre depuis n'importe quel écran du
projet, qui sait ce qu'on regarde.

Hors périmètre : la feature Confluence donnée d'office à l'agent (chantier 4) ; la correction de
Confluence depuis les écarts (chantier 5) ; la création d'une feature depuis les documents
(chantier 6). Les capacités de l'agent (recherche, analyse de périmètre, exploration de documents,
rédaction du besoin, proposition de version) ne changent pas : seul l'endroit où on lui parle et ce
qu'il sait de l'écran changent.

## Clarifications

### Session 2026-11-30

- Q: Organisation des conversations ? → A: une conversation par story (qui reprend la discussion 011 de sa spécification) plus des conversations libres ; sur une story le panneau ouvre sa conversation, ailleurs la dernière conversation libre ; l'historique liste tout (A).
- Q: Place de la page Conversation ? → A: elle devient la vue plein écran du panneau (« Agrandir », historique à gauche) et quitte le menu (A).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Ouvrir l'agent sans quitter l'écran (Priority: P1)

Depuis n'importe quel écran du projet (accueil, stories, une story, une version, un ticket Jira, la
connaissance du projet, les réglages du projet), l'utilisateur ouvre l'agent par un bouton toujours
au même endroit. Un panneau latéral s'ouvre à côté de l'écran, qui reste visible et utilisable. Il
pose sa question, suit la réponse (recherches, sources citées) comme sur la page Conversation. Il
change de page : le panneau reste ouvert, la conversation aussi. Il le ferme quand il veut ; il le
retrouve dans le même état en le rouvrant.

**Why this priority**: c'est le cœur de la demande : moins de clics, l'agent là où on travaille.
Sans cela, rien d'autre de ce chantier n'a de sens.

**Independent Test**: ouvrir une story, ouvrir le panneau, poser une question, naviguer vers la
liste des stories : le panneau et la réponse sont toujours là ; le fermer, le rouvrir : même état.

**Acceptance Scenarios**:

1. **Given** l'utilisateur sur la page d'une story, **When** il ouvre le panneau de l'agent, **Then** le panneau s'ouvre à côté de la story, qui reste lisible et cliquable.
2. **Given** le panneau ouvert avec une réponse en cours, **When** l'utilisateur change de page, **Then** le panneau reste ouvert et la réponse continue de s'afficher.
3. **Given** le panneau fermé puis rouvert, **When** il s'affiche, **Then** il montre la même conversation au même endroit.
4. **Given** l'assistant de premier lancement ou l'écran de présentation d'une séance, **When** l'utilisateur y est, **Then** ni le bouton ni le panneau ne s'affichent.
5. **Given** le panneau ouvert, **When** l'utilisateur relance l'outil, **Then** le panneau est dans l'état où il l'a laissé (ouvert ou fermé).

---

### User Story 2 - L'agent sait ce que je regarde (Priority: P1)

Quand l'utilisateur pose une question depuis une story, une version ou un ticket Jira, l'agent reçoit ce que l'écran montre (le nom, l'étape et le texte de la story, la
version affichée, le texte du ticket…) et en tient compte sans qu'on le lui redise. Le panneau
affiche en clair ce que l'agent « voit » (par exemple « Story AUR-7 · Conflits, v3 »). L'utilisateur
peut retirer ce contexte pour une question qui n'a rien à voir.

**Why this priority**: sans contexte, le panneau n'est qu'un raccourci vers la page Conversation ;
c'est le contexte qui évite de tout répéter.

**Independent Test**: sur la version 3 d'une story, demander « résume cette spécification » :
la réponse porte sur la v3 de cette story, sans qu'on l'ait nommée ; le panneau affiche ce contexte.

**Acceptance Scenarios**:

1. **Given** la page de la version 3 d'une story, **When** l'utilisateur ouvre le panneau, **Then** il voit le contexte « story, nom, v3 » au-dessus de la zone de saisie.
2. **Given** ce contexte affiché, **When** l'utilisateur demande « quelles règles manquent ? », **Then** l'agent répond sur cette version, et la réponse cite la spécification comme source.
3. **Given** l'utilisateur change de page, **When** le panneau reste ouvert, **Then** le contexte affiché suit le nouvel écran pour la question suivante ; les messages déjà envoyés gardent le contexte avec lequel ils sont partis.
4. **Given** un contexte affiché, **When** l'utilisateur le retire, **Then** la question suivante part sans contexte ; il reste retiré tant que l'utilisateur reste sur le même écran (FR-008).
5. **Given** un écran sans objet particulier (accueil, liste des stories), **When** le panneau est ouvert, **Then** aucun contexte n'est affiché, sinon le projet courant.

---

### User Story 3 - Retrouver ses conversations (Priority: P2)

L'utilisateur retrouve une conversation passée : celle qu'il a eue sur une story, depuis cette
story ; les autres depuis l'historique du panneau. Il voit de quoi parle chaque conversation (nom,
story concernée, date), la rouvre, la continue.

**Why this priority**: les conversations doivent rester lisibles et retrouvables ; mais le
panneau sert d'abord au fil en cours.

**Independent Test**: avoir deux conversations, dont une sur une story ; ouvrir la story : sa
conversation s'y retrouve ; ouvrir l'historique du panneau : les deux y figurent avec leur story.

**Acceptance Scenarios**:

1. **Given** une story déjà discutée, **When** l'utilisateur ouvre le panneau sur cette story (ou une de ses versions), **Then** il retrouve la conversation de cette story.
4. **Given** un écran qui ne montre pas de story, **When** l'utilisateur ouvre le panneau, **Then** il retrouve sa dernière conversation libre, ou en commence une.
5. **Given** la conversation d'une story ouverte dans le panneau, **When** l'utilisateur va sur un écran qui ne montre pas de story, **Then** le panneau garde la conversation affichée ; il ne bascule que sur une autre story.
2. **Given** l'historique du panneau (ou la vue plein écran), **When** l'utilisateur choisit une conversation, **Then** elle s'ouvre dans le panneau, avec ses messages, sources et étapes.
3. **Given** une conversation, **When** l'utilisateur la renomme ou la supprime depuis l'historique, **Then** le changement est fait comme sur la page Conversation aujourd'hui.

---

### User Story 4 - Discuter une spécification depuis le panneau (Priority: P2)

Sur une version de spécification, la discussion (011) se fait dans le panneau : l'utilisateur pose
ses questions, l'agent peut proposer une nouvelle version, que l'utilisateur relit par différences
et accepte ou refuse, comme aujourd'hui. Le document reste à côté.

**Why this priority**: deux manières de parler au même agent sur la même story sont précisément
ce qui embrouille l'utilisateur ; mais la discussion 011 fonctionne déjà, ce n'est pas un manque.

**Independent Test**: sur une v2, ouvrir le panneau, demander une modification, obtenir la
proposition, la relire et l'accepter : la v3 est créée.

**Acceptance Scenarios**:

1. **Given** une version de spécification affichée, **When** l'utilisateur ouvre le panneau, **Then** la discussion de cette story s'y trouve, et « Discuter avec l'IA » ouvre ce même panneau.
2. **Given** l'agent propose une nouvelle version, **When** la proposition arrive, **Then** l'utilisateur peut la relire par différences et l'accepter ou la refuser, sans quitter la page.
3. **Given** une discussion en cours sur une story, **When** l'utilisateur va sur une autre story, **Then** le panneau propose la discussion de cette autre story ; la première reste retrouvable.

---

### User Story 5 - Une question depuis l'accueil (Priority: P3)

La zone « Demander à l'agent… » de l'accueil (027) envoie la question dans le panneau, ouvert sur
place, au lieu d'emmener l'utilisateur sur la page Conversation.

**Why this priority**: petit ajustement de la 027, cohérent avec le panneau.

**Independent Test**: sur l'accueil, taper une question et l'envoyer : le panneau s'ouvre avec la
question partie ; l'accueil reste affiché.

**Acceptance Scenarios**:

1. **Given** l'accueil, **When** l'utilisateur envoie une question, **Then** le panneau s'ouvre dans une nouvelle conversation, la question part, et l'accueil reste affiché.

---

### Edge Cases

- **Écran étroit** : quand la fenêtre est trop étroite pour l'écran et le panneau côte à côte, le panneau passe par-dessus l'écran, plein largeur, avec un bouton pour le fermer.
- **Changement de projet** : le panneau ne montre jamais une conversation d'un autre projet ; au changement de projet, il passe sur une conversation du nouveau projet (ou une nouvelle), et le contexte est réinitialisé.
- **Objet supprimé** : la story ou la version du contexte est supprimée pendant que le panneau l'affiche : le contexte disparaît avec un message, la conversation reste.
- **Réponse en cours et changement de conversation** : comme aujourd'hui, une réponse en cours continue ; le panneau ne permet pas d'envoyer une seconde question dans la même conversation avant la fin.
- **Copilot non configuré ou refusé** : le panneau s'ouvre et dit comment configurer Copilot ou donner son accord, comme la page Conversation aujourd'hui.
- **Contexte trop volumineux** : une spécification ou un ticket très long est transmis dans la limite déjà appliquée aux sources de l'agent ; le panneau ne le cache pas à l'utilisateur.
- **Ticket Jira hors périmètre** (024) : le contexte d'un ticket hors périmètre n'est pas donné à l'agent ; le panneau le dit.
- **Accessibilité** : le panneau s'ouvre et se ferme au clavier, reçoit le focus à l'ouverture, le rend au bouton à la fermeture ; Échap le ferme.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Un bouton « Agent » MUST être présent au même endroit sur tous les écrans du projet, sauf l'assistant de premier lancement et la présentation des séances (route de présentation 021).
- **FR-002**: Le bouton MUST ouvrir et fermer un panneau latéral à côté de l'écran ; l'écran reste visible et utilisable tant que la largeur le permet.
- **FR-003**: Le panneau MUST rester ouvert, avec sa conversation et une éventuelle réponse en cours, quand l'utilisateur change de page.
- **FR-004**: L'état ouvert ou fermé du panneau MUST être retrouvé à la relance de l'outil.
- **FR-005**: Le panneau MUST offrir tout ce que le fil de conversation offre aujourd'hui : envoi, réponse en flux, étapes de recherche, sources citées, incohérences, arrêt, rédaction du besoin, analyse de périmètre.
- **FR-006**: Chaque écran qui montre un objet MUST déclarer son contexte : story (nom, étape, clé Jira, texte du ticket si pas encore rédigée), version de spécification (story, numéro, contenu), ticket Jira (clé, titre, texte) ; les autres écrans, dont les pages de la connaissance du projet qui listent plusieurs objets, déclarent le projet seul.
- **FR-007**: Le panneau MUST afficher en clair le contexte qui partira avec la prochaine question.
- **FR-008**: L'utilisateur MUST pouvoir retirer le contexte avant d'envoyer ; retiré, il reste retiré tant que l'utilisateur reste sur le même écran.
- **FR-009**: L'agent MUST recevoir le contexte avec la question et en tenir compte ; le contenu transmis compte comme une source citable.
- **FR-010**: Chaque message de l'utilisateur MUST garder la trace du contexte avec lequel il est parti, visible dans le fil.
- **FR-011**: Une story MUST avoir au plus une conversation, créée à la première question posée depuis cette story ; la discussion 011 d'une spécification devient la conversation de sa story. Les autres conversations sont libres. Sur l'écran d'une story ou d'une de ses versions, le panneau ouvre la conversation de la story (ou une conversation vide qui lui sera rattachée) ; sur un autre écran, il garde la conversation affichée, sinon la dernière conversation libre.
- **FR-011b**: L'utilisateur MUST pouvoir commencer une nouvelle conversation libre depuis le panneau à tout moment, même sur une story.
- **FR-012**: L'historique des conversations MUST être accessible depuis le panneau, avec nom, story concernée et date ; renommer et supprimer y restent possibles.
- **FR-013**: Sur une version de spécification, la discussion 011 MUST se faire dans le panneau, avec la proposition de nouvelle version relue par différences ; « Discuter avec l'IA » ouvre le panneau sur cette discussion.
- **FR-014**: La page Conversation MUST devenir la vue plein écran du panneau : un bouton « Agrandir » du panneau y mène sur la conversation affichée, avec l'historique à gauche ; elle quitte le menu, qui garde Accueil et Stories. Le panneau ne s'affiche pas sur cette page.
- **FR-015**: La question posée depuis l'accueil MUST partir dans le panneau, ouvert sur place, dans une nouvelle conversation.
- **FR-016**: Le panneau MUST ne jamais montrer une conversation d'un autre projet que le projet courant.
- **FR-017**: Le panneau MUST être utilisable au clavier et par lecteur d'écran (focus à l'ouverture, retour au bouton à la fermeture, Échap, annonces de réponse comme aujourd'hui).
- **FR-018**: Les anciennes adresses (`/conversation`, `/conversations/:id`) MUST continuer de mener à la conversation demandée.
- **FR-019**: La visite guidée MUST présenter le bouton et le panneau de l'agent à la place de l'arrêt sur la page Conversation.

### Key Entities

- **Contexte d'écran** : ce que l'écran courant montre et déclare à l'agent (type d'objet, identifiant, libellé lisible, contenu transmis). Il appartient à l'écran, pas à la conversation.
- **Contexte d'un message** : copie du contexte d'écran au moment de l'envoi (type, identifiant, libellé), gardée avec le message de l'utilisateur.
- **Conversation** : inchangée dans sa nature (010/011) ; rattachée à une story (au plus une par story, la discussion 011 en devient une) ou libre.
- **État du panneau** : ouvert ou fermé, conversation affichée ; propre au poste.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Depuis n'importe quel écran du projet, l'utilisateur pose une question à l'agent en 2 actions au plus (ouvrir, envoyer), sans changer d'écran.
- **SC-002**: Sur une story ou une version, une question qui dit « cette story » ou « cette spécification » obtient une réponse sur le bon objet sans le nommer, dans 100 % des cas du jeu d'évaluation.
- **SC-003**: L'utilisateur voit avant l'envoi, en une ligne, ce que l'agent recevra.
- **SC-004**: Une conversation sur une story se retrouve en 1 action depuis cette story.
- **SC-005**: Aucune capacité actuelle de l'agent ni de la discussion d'une spécification n'est perdue (parcours de bout en bout existants toujours verts, adaptés au panneau).

## Assumptions

- Le contexte transmis réutilise les limites de taille déjà appliquées aux sources de l'agent (010, 025) ; il n'en ajoute pas.
- Le panneau est fermé par défaut à la première utilisation.
- Le consentement Copilot reste demandé comme aujourd'hui, au premier envoi.
- Les conversations existantes, y compris les discussions 011, sont reprises telles quelles.
- La page de présentation des séances (021) et l'assistant de premier lancement (018) restent sans agent : l'un est projeté devant des tiers, l'autre précède la configuration.
- Aucun écran ne montre aujourd'hui un seul ADR ou un seul document : les pages de la connaissance déclarent le projet seul ; un écran d'objet ajouté plus tard déclarera son contexte de la même façon.
- La largeur à partir de laquelle le panneau passe par-dessus l'écran est un choix de conception, fixé au plan.
