# Feature Specification: Accueil « où j'en suis » et une seule liste des stories

**Feature Branch**: `feature/030-accueil-stories`

**Created**: 2026-11-30

**Status**: Draft

**Input**: User description: "Une seule notion de story et accueil « où j'en suis » (chantier 2 de la refonte UX). La première chose que l'utilisateur veut voir : où il en est et ce qu'il lui reste à faire ; les dernières stories commencées et les derniers tickets arrivés. Une story peut naître dans Jira ou dans spec-writer ; la story est l'objet de travail, la spécification son contenu."

## Contexte

L'outil s'ouvre sur la conversation avec l'agent. Le travail est réparti entre deux pages : «
Spécifications » (ce qui a été commencé dans spec-writer, y compris les tickets repris) et « Tickets
Jira » (les tickets du projet, repris ou non). Un même ticket repris apparaît dans les deux, sous
deux noms. L'utilisateur trouve l'ensemble éparpillé, doit multiplier les clics pour savoir où il en
est, et ne sait pas facilement qui est quoi.

Le chantier 1 (026) a introduit la story reprise telle quelle, « pas encore rédigée ». Ce chantier
2 en tire les conséquences : une seule notion, la **story**, qu'elle naisse dans Jira ou dans
spec-writer ; sa **spécification** est son contenu rédigé (ses versions). L'accueil dit où en est
chaque story et ce qu'il reste à faire.

Hors périmètre : l'agent disponible sur tous les écrans (chantier 3) ; la feature Confluence comme
contexte d'une story (chantier 4) ; l'écriture dans Confluence (chantiers 5 et 6).

## Clarifications

### Session 2026-11-30

- Q: Écran d'ouverture ? → A: l'accueil, avec en tête une zone « Demander à l'agent… » qui ouvre une conversation (B).
- Q: Qu'est-ce qu'un ticket « arrivé » ? → A: tout ticket du périmètre non repris, les plus récents en tête, 10 au plus (C).
- Q: Place de la vue Tickets Jira ? → A: onglet « Tickets Jira » de la page Stories (A).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Voir où j'en suis en ouvrant l'outil (Priority: P1)

En ouvrant spec-writer, l'utilisateur voit d'abord ses stories en cours, les plus récemment
travaillées en tête, chacune avec son état en mots simples et l'action qui reste à faire (rédiger,
répondre aux questions, envoyer les modifications vers Jira, relire les tâches…). Il reprend son
travail en un clic.

**Why this priority**: c'est la demande première de l'utilisateur (« la première chose que je veux
voir, c'est où j'en suis et ce qu'il me reste à faire »).

**Independent Test**: avec trois stories dans des états différents (pas encore rédigée, en
questionnaire, rédigée avec des modifications à envoyer), ouvrir l'outil : les trois apparaissent
avec leur état et leur action suivante ; un clic sur l'action mène au bon écran.

**Acceptance Scenarios**:

1. **Given** des stories en cours dans le projet courant, **When** l'utilisateur ouvre l'outil,
   **Then** l'accueil liste ces stories, la dernière travaillée en tête, chacune avec son titre, sa
   clé Jira si elle en a une, son état et une action suivante.
2. **Given** une story pas encore rédigée, **When** l'utilisateur clique sur son action suivante «
   Rédiger la spécification », **Then** il arrive sur la page de la story.
3. **Given** une story rédigée dont la spécification est en avance sur Jira, **When** l'accueil
   s'affiche, **Then** son action suivante est « Envoyer vers Jira » et mène à la spécification.
4. **Given** aucune story ni ticket, **When** l'utilisateur ouvre l'outil, **Then** l'accueil
   propose de commencer une story ou d'en discuter avec l'agent.

---

### User Story 2 - Voir les tickets arrivés et les reprendre (Priority: P1)

L'accueil montre aussi les tickets Jira du périmètre que l'utilisateur n'a pas encore repris, les
plus récents en tête,
avec une action « Importer » qui en fait une story (import tel quel du chantier 1).

**Why this priority**: seconde moitié de la demande (« les derniers tickets qui sont arrivés ») ;
c'est par là que le travail entre.

**Independent Test**: après une synchronisation qui amène deux nouveaux tickets non repris,
l'accueil les montre ; « Importer » sur l'un d'eux le fait passer dans les stories en cours.

**Acceptance Scenarios**:

1. **Given** des tickets du périmètre Jira (label, non terminés) non repris,
   **When** l'accueil s'affiche, **Then** ils apparaissent dans une section « Tickets arrivés »,
   les plus récents en tête.
2. **Given** un ticket arrivé, **When** l'utilisateur clique sur « Importer », **Then** une story
   liée est créée sans appel au modèle et apparaît dans les stories en cours.
3. **Given** Jira non configuré pour le projet, **When** l'accueil s'affiche, **Then** la section
   des tickets arrivés est remplacée par une invitation à configurer Jira.

---

### User Story 3 - Une seule liste des stories (Priority: P2)

Une page « Stories » remplace « Spécifications » : toutes les stories du projet, nées dans Jira
ou dans spec-writer, avec leur état, filtrables par état et cherchables par titre ou clé. La vue
des tickets Jira non repris reste accessible depuis cette page.

**Why this priority**: supprime le doublon Spécifications / Tickets Jira ; l'accueil (P1) couvre
déjà l'usage quotidien.

**Independent Test**: avec une story née dans spec-writer et une story reprise de Jira, la page
Stories liste les deux une seule fois ; le filtre « Pas encore rédigée » ne garde que la seconde.

**Acceptance Scenarios**:

1. **Given** des stories nées dans spec-writer et d'autres reprises de Jira, **When** l'utilisateur
   ouvre « Stories », **Then** chacune apparaît une fois, avec sa clé Jira quand elle en a une.
2. **Given** la page Stories, **When** l'utilisateur filtre par état, **Then** seules les stories
   de cet état restent.
3. **Given** la page Stories, **When** l'utilisateur veut voir les tickets du projet non repris,
   **Then** il y accède en un clic par l'onglet « Tickets Jira » de la page.
4. **Given** une fonction de l'ancienne page Spécifications (renommer, supprimer, préparer une
   séance de relecture), **When** l'utilisateur la cherche, **Then** elle est disponible sur la
   page Stories.

---

### User Story 4 - Le même vocabulaire partout (Priority: P3)

Les libellés de l'interface parlent de « story » pour l'objet de travail et de « spécification »
pour son contenu rédigé : menu, titres de pages, boutons, messages.

**Why this priority**: cohérence ; sans effet fonctionnel.

**Independent Test**: parcourir menu, accueil, page Stories, page d'une story, page d'une
spécification : aucun libellé n'appelle « spécification » l'objet de travail.

**Acceptance Scenarios**:

1. **Given** le menu, **When** l'utilisateur le lit, **Then** il voit « Accueil », « Stories » et
   « Conversation », et plus « Spécifications » ni « Tickets Jira » comme entrées séparées.
2. **Given** la création d'une story depuis spec-writer, **When** l'utilisateur la lance, **Then**
   le bouton et le titre parlent de « Nouvelle story ».

### Edge Cases

- Story dont le ticket Jira a été supprimé (024, lien perdu) : elle reste dans les stories avec la
  mention du lien perdu ; son action suivante est de la consulter.
- Story terminée (implémentée, tâches finies) : elle quitte les stories en cours de l'accueil mais
  reste dans la page Stories (filtre « Terminée »).
- Beaucoup de stories en cours : l'accueil en montre un nombre borné et renvoie à la page Stories.
- Ticket arrivé déjà repris entre-temps (autre onglet) : « Importer » mène à la story existante
  (comportement du chantier 1).
- Changement de projet courant : l'accueil et la page Stories ne montrent que le projet courant.
- Séances de relecture préparées (021) : elles restent visibles là où elles l'étaient (page Stories).

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: L'outil DOIT s'ouvrir sur l'accueil. L'accueil DOIT offrir en tête une zone « Demander à l'agent… » : envoyer une question y ouvre une nouvelle conversation avec l'agent, la question déjà posée.
- **FR-002**: L'accueil DOIT lister les stories en cours du projet courant, triées par dernière activité décroissante, avec titre, clé Jira éventuelle, état et action suivante.
- **FR-003**: L'état d'une story DOIT être l'un de : pas encore rédigée, en questionnaire, prête à générer, rédigée, modifications à envoyer, ticket modifié dans Jira, lien Jira perdu, prête à implémenter, en cours d'implémentation, terminée.
- **FR-004**: Chaque état DOIT avoir une action suivante unique et un écran de destination (ex. pas encore rédigée → Rédiger la spécification ; en questionnaire → Répondre aux questions ; modifications à envoyer → Envoyer vers Jira ; prête à implémenter → Voir les tâches).
- **FR-005**: Une story est « en cours » tant qu'elle n'est pas terminée ; l'accueil en montre au plus 10 et renvoie à la page Stories pour le reste.
- **FR-006**: L'accueil DOIT montrer les tickets Jira non repris (non liés à une story) du périmètre Jira du projet (label de reconnaissance, non terminés), les plus récemment mis à jour en tête (l'index Jira ne garde pas la date de création), au plus 10, avec le nombre total et un lien vers la liste complète. Aucune notion de « déjà vu » : un ticket y reste tant qu'il n'est pas repris.
- **FR-007**: Chaque ticket arrivé DOIT offrir « Importer » (import tel quel, sans appel au modèle) et l'ouverture de sa page de détail.
- **FR-008**: Une page « Stories » DOIT lister toutes les stories du projet courant, qu'elles soient nées dans Jira ou dans spec-writer, chacune une seule fois, avec filtre par état et recherche par titre ou clé.
- **FR-009**: La page Stories DOIT reprendre les fonctions de l'ancienne page Spécifications (renommer, supprimer, sélectionner pour une séance, séances préparées, recherche).
- **FR-010**: La vue des tickets Jira du projet (y compris les non repris, filtres et tri actuels) DOIT rester accessible comme un onglet « Tickets Jira » de la page Stories ; le menu n'a plus d'entrée « Tickets Jira ».
- **FR-011**: Les anciennes adresses (`/sessions`, `/jira`) DOIVENT mener à leur nouvel équivalent.
- **FR-012**: Les libellés de l'interface DOIVENT employer « story » pour l'objet de travail et « spécification » pour son contenu rédigé.
- **FR-013**: La conversation avec l'agent DOIT rester accessible en un clic depuis le menu.
- **FR-014**: L'accueil DOIT être utilisable au clavier et au lecteur d'écran comme les autres pages (RGAA, audit axe sans violation).
- **FR-015**: L'accueil ne DOIT faire aucun appel au modèle ni à Jira à l'affichage : il lit l'état local et l'index Jira déjà synchronisé.

### Key Entities

- **Story** : objet de travail, née dans spec-writer ou reprise d'un ticket Jira ; a un titre, une clé Jira éventuelle, un état dérivé, une date de dernière activité, une spécification (versions) éventuelle.
- **État d'une story** : dérivé du questionnaire, des versions, du lien Jira et du statut d'implémentation ; détermine l'action suivante.
- **Ticket arrivé** : ticket de l'index Jira du projet, dans le périmètre, non lié à une story.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Depuis l'ouverture de l'outil, l'utilisateur reprend une story en cours en un seul clic.
- **SC-002**: Depuis l'ouverture de l'outil, l'utilisateur fait d'un ticket arrivé une story en un seul clic.
- **SC-003**: Un ticket repris n'apparaît qu'une seule fois dans la liste des stories.
- **SC-004**: L'accueil s'affiche en moins d'une seconde pour un projet de 500 stories et 5 000 tickets indexés.
- **SC-005**: Aucun libellé du menu, de l'accueil et de la page Stories n'appelle « spécification » l'objet de travail.

## Assumptions

- « Dernière activité » d'une story : la plus récente de sa création, d'une réponse, d'une version, d'un envoi vers Jira ou d'une reprise du texte du ticket.
- Une story est terminée quand son implémentation est terminée (015, 023) ; sans tâches, une story rédigée et synchronisée reste en cours jusqu'à ce qu'elle soit déclarée prête à implémenter.
- Le périmètre Jira (label, terminés exclus) est celui de la 024.
- Les séances de relecture (021) restent sur la page Stories, à l'endroit où elles étaient sur la page Spécifications.
- Les pages d'une story (026) et d'une spécification ne changent pas de structure dans ce chantier, seulement de libellés.
