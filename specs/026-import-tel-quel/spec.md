# Feature Specification: Import d'un ticket Jira tel quel

**Feature Branch**: `feature/029-import-tel-quel`

**Created**: 2026-11-30

**Status**: Draft

**Input**: User description: "Import d'un ticket Jira tel quel, sans version générée (chantier 1 de la refonte UX). Le ticket entre dans spec-writer comme une story liée, avec son texte d'origine, sans appel au modèle ; l'utilisateur décide ensuite s'il veut en faire rédiger une spécification, en discuter avec l'agent, ou la garder comme référence de travail."

## Contexte

La page d'un ticket Jira n'offre qu'une action, « Discuter avec l'IA ». Elle reprend le ticket dans
spec-writer en le liant à une spécification, fait aussitôt rédiger par le modèle une première
version structurée à partir de la description, puis ouvre la discussion de cette version. Reprendre
un ticket exige donc le consentement à l'envoi vers GitHub Copilot, consomme une requête, prend
plusieurs secondes et produit une version que l'utilisateur n'a pas toujours demandée.

L'utilisateur veut faire entrer un ticket dans spec-writer tel qu'il est écrit dans Jira, pour
l'avoir sous la main, le suivre et décider plus tard s'il en fait rédiger une spécification.

Cette feature est le premier chantier d'une refonte de l'expérience. Le vocabulaire visé par la
suite est le suivant : la **story** est l'objet de travail, qu'elle naisse dans Jira ou dans
spec-writer ; la **spécification** est son contenu rédigé (ses versions). Une story peut exister
sans spécification rédigée. Cette feature ne renomme rien à l'écran, mais n'introduit rien qui
contredise ce vocabulaire.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Reprendre un ticket Jira tel quel (Priority: P1)

Depuis la page d'un ticket Jira, l'utilisateur reprend le ticket dans spec-writer sans
qu'aucune version ne soit rédigée. Le ticket devient une story du projet courant, liée au ticket,
dont le texte est la description du ticket telle qu'elle est dans Jira (mise en forme conservée).
Aucun appel au modèle n'est fait, et l'import fonctionne même sans consentement Copilot.

**Why this priority**: c'est la demande de l'utilisateur, et elle suffit seule à rendre service :
le ticket est dans spec-writer, lié et suivi, sans coût ni attente.

**Independent Test**: sur une installation sans consentement Copilot, ouvrir un ticket non lié,
le reprendre tel quel, constater que la story existe, montre le texte du ticket et son lien Jira,
et qu'aucune requête n'est partie vers le modèle.

**Acceptance Scenarios**:

1. **Given** un ticket Jira non encore lié, **When** l'utilisateur le reprend tel quel, **Then**
   une story liée au ticket est créée dans le projet courant, avec le titre et la description du
   ticket, sans version rédigée, en moins de 2 secondes.
2. **Given** le consentement Copilot n'est pas accordé, **When** l'utilisateur reprend un ticket
   tel quel, **Then** l'import réussit et aucune donnée n'est envoyée au modèle.
3. **Given** un ticket déjà lié à une story, **When** l'utilisateur ouvre ce ticket, **Then** il
   est mené à la story existante, rien n'est importé une seconde fois.
4. **Given** un label de reconnaissance est réglé pour le projet (024), **When** un ticket est
   repris tel quel, **Then** le ticket reçoit ce label dans Jira comme lors d'une reprise
   aujourd'hui, et un échec de l'étiquetage est signalé sans annuler l'import.

---

### User Story 2 - Voir et suivre une story sans spécification (Priority: P1)

Une story reprise telle quelle se lit et se suit comme les autres : l'utilisateur voit le texte
du ticket, le lien vers Jira, l'état de synchronisation, et une mention claire « pas encore de
spécification rédigée ». Les listes (spécifications, tickets Jira) et les agents de code la
montrent sans erreur ni état trompeur.

**Why this priority**: une story importée qui serait mal affichée ou invisible ferait perdre
l'intérêt de l'import tel quel.

**Independent Test**: après un import tel quel, ouvrir la story, puis les listes Spécifications et
Tickets Jira, puis interroger la passerelle des agents de code : chaque vue présente la story,
son lien et l'absence de spécification rédigée.

**Acceptance Scenarios**:

1. **Given** une story reprise telle quelle, **When** l'utilisateur l'ouvre, **Then** il voit le
   texte du ticket rendu lisiblement, le lien vers le ticket, l'état de synchronisation, et la
   mention qu'aucune spécification n'est encore rédigée.
2. **Given** une story reprise telle quelle, **When** l'utilisateur consulte la liste des
   spécifications, **Then** la story y figure avec son ticket et un état distinct (« pas encore
   rédigée »), et non comme une spécification vide ou en erreur.
3. **Given** une story reprise telle quelle, **When** l'utilisateur consulte la vue Tickets Jira,
   **Then** le ticket apparaît lié à sa story, avec un accès direct à celle-ci.
4. **Given** le ticket est modifié dans Jira après l'import, **When** la synchronisation passe,
   **Then** la story signale que le ticket a changé, et l'utilisateur peut reprendre le nouveau
   texte du ticket.
5. **Given** un agent de code interroge la passerelle sur une story sans spécification, **When**
   il demande la feature liée à ce ticket, **Then** il reçoit le texte du ticket et l'indication
   qu'aucune spécification n'est rédigée, jamais une erreur.

---

### User Story 3 - Faire rédiger la spécification plus tard (Priority: P2)

À partir d'une story reprise telle quelle, l'utilisateur lance quand il le souhaite la rédaction
de la spécification à partir du texte du ticket, ou en discute avec l'agent.

**Why this priority**: c'est ce qui rend l'import tel quel sans regret : rien n'est perdu à ne pas
rédiger tout de suite.

**Independent Test**: depuis une story reprise telle quelle, lancer la rédaction et obtenir une
première version fondée sur le texte du ticket ; séparément, ouvrir une discussion avec l'agent
sur cette story.

**Acceptance Scenarios**:

1. **Given** une story sans spécification, **When** l'utilisateur lance la rédaction, **Then**
   le questionnaire s'ouvre, avec des questions déduites du texte du ticket comme pour une
   nouvelle spécification, puis la première version est rédigée à partir du texte et des réponses.
2. **Given** le questionnaire d'une story reprise telle quelle, **When** l'utilisateur choisit de
   passer les questions restantes, **Then** la première version est rédigée aussitôt, chaque
   question passée devenant une hypothèse tracée dans la spécification.
3. **Given** une story sans spécification, **When** l'utilisateur ouvre la discussion avec
   l'agent sur cette story, **Then** l'agent connaît le texte du ticket et peut en discuter, sans
   qu'une version ait été rédigée.
4. **Given** le consentement Copilot n'est pas accordé, **When** l'utilisateur lance la rédaction,
   **Then** il lui est demandé comme aujourd'hui, et la story reste intacte s'il refuse.

---

### Edge Cases

- Ticket sans description : la story est créée avec le seul titre ; elle est montrée comme telle,
  et la rédaction reste possible à partir du titre.
- Description plus longue que ce qu'accepte un besoin : la story garde le texte entier pour la
  lecture ; si la rédaction est lancée, la troncature éventuelle est annoncée comme aujourd'hui.
- Ticket hors du périmètre Jira du projet (024, label ou projet) : l'import tel quel suit les
  mêmes règles qu'une reprise aujourd'hui.
- Jira injoignable au moment de l'import : rien n'est créé, le message dit quoi faire.
- Ticket supprimé dans Jira après l'import : comme aujourd'hui (024), la story perd son lien et le
  signale.
- Double clic ou deux onglets : un seul import, l'autre mène à la story créée.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: L'utilisateur DOIT pouvoir reprendre un ticket Jira dans spec-writer sans qu'aucune
  version de spécification ne soit rédigée et sans appel au modèle.
- **FR-002**: L'import tel quel NE DOIT exiger ni le consentement Copilot ni une connexion à
  GitHub Copilot ; il exige seulement Jira configuré, comme la lecture du ticket.
- **FR-003**: La page d'un ticket non lié DOIT proposer une seule action, « Importer », qui reprend
  le ticket tel quel puis ouvre la story ; la rédaction se lance ensuite depuis la story, où
  « Rédiger la spécification » est l'action mise en évidence tant qu'aucune spécification n'existe.
  L'actuelle reprise avec rédaction immédiate (« Discuter avec l'IA ») est remplacée par ce
  parcours en deux temps.
- **FR-004**: Une story reprise telle quelle DOIT garder le titre du ticket et sa description
  convertie dans la mise en forme de l'outil, sans perte de texte.
- **FR-005**: La story DOIT être liée au ticket avec le même suivi qu'une reprise aujourd'hui :
  lien vers Jira, détection d'un ticket modifié depuis l'import, état de synchronisation, et
  retrait du lien si le ticket est supprimé.
- **FR-006**: Un ticket déjà lié NE DOIT PAS être importé une seconde fois ; l'ouvrir mène à sa
  story.
- **FR-007**: Le label de reconnaissance du projet (024) DOIT être posé sur le ticket repris tel
  quel, dans les mêmes conditions qu'une reprise aujourd'hui.
- **FR-008**: La story sans spécification DOIT être présentée comme telle (« pas encore de
  spécification rédigée ») sur sa page, dans la liste des spécifications et dans la vue Tickets
  Jira.
- **FR-009**: Depuis une story sans spécification, l'utilisateur DOIT pouvoir lancer la rédaction,
  qui passe par le questionnaire : questions déduites du texte du ticket, puis première version
  rédigée à partir du texte et des réponses. Il DOIT aussi pouvoir ouvrir une discussion avec
  l'agent sur la story.
- **FR-009a**: Le questionnaire DOIT permettre de passer d'un coup les questions restantes pour
  obtenir aussitôt la première version ; chaque question passée devient une hypothèse tracée
  (principe I de la constitution). Cette possibilité vaut pour tout questionnaire, pas seulement
  pour une story reprise.
- **FR-010**: Quand le ticket a changé dans Jira depuis l'import, l'utilisateur DOIT pouvoir
  reprendre le nouveau texte dans une story encore sans spécification, sans autre effet.
- **FR-011**: La passerelle des agents de code DOIT rendre une story sans spécification avec le
  texte du ticket et l'indication qu'aucune spécification n'est rédigée, sans erreur.
- **FR-012**: Un échec de l'import (Jira injoignable, ticket introuvable, hors périmètre) NE DOIT
  rien créer, et le message DOIT dire ce qui s'est passé et quoi faire.
- **FR-013**: Les écrans ajoutés ou modifiés DOIVENT respecter le niveau WCAG 2.1 AA.

### Key Entities

- **Story reprise telle quelle** : story du projet courant, liée à un ticket Jira, dont le texte
  est celui du ticket et qui n'a encore aucune version de spécification. Elle a un titre, le texte
  du ticket, son lien Jira et son état de synchronisation.
- **Lien au ticket** : rattachement de la story à son ticket (clé, adresse, date de mise à jour
  du ticket à l'import, empreinte du texte), qui sert à détecter les changements.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Reprendre un ticket tel quel prend un seul clic depuis la page du ticket et
  aboutit en moins de 2 secondes, Jira joignable.
- **SC-002**: Un import tel quel n'envoie aucune requête au modèle (0 requête Copilot consommée).
- **SC-003**: 100 % des stories reprises telles quelles apparaissent dans la liste des
  spécifications et dans la vue Tickets Jira, avec leur lien et la mention « pas encore de
  spécification rédigée ».
- **SC-004**: Une modification du ticket dans Jira après l'import est signalée sur la story à la
  synchronisation suivante, comme pour une story déjà rédigée.
- **SC-005**: Depuis une story sans spécification, la rédaction se lance en un clic, et une
  première version s'obtient sans répondre à aucune question en deux clics de plus au plus.

## Assumptions

- La reprise avec rédaction immédiate n'est plus un bouton de la page du ticket : elle devient
  « Importer » puis « Rédiger la spécification » sur la story (décision de l'utilisateur, Q1 : C).
  La rédaction passe par le questionnaire (Q2 : A), qu'on peut écourter.
- Le texte d'une story reprise telle quelle sert de besoin pour la rédaction ; s'il dépasse la
  taille d'un besoin, la troncature est annoncée au moment de la rédaction, pas à l'import.
- Les stories reprises telles quelles appartiennent au projet courant, comme les reprises
  actuelles (012).
- Le renommage « spécification » vers « story » à l'écran, l'accueil « où j'en suis » et l'agent
  disponible partout relèvent des chantiers suivants de la refonte, pas de celui-ci.
- Une story reprise telle quelle n'a pas de tâches tant qu'aucune spécification n'est rédigée.
