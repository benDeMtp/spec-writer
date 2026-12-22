# Feature Specification: Relire et retoucher un ticket repris tel quel, sans rédiger de spécification

**Feature Branch**: `feature/040-ticket-tel-quel-retouche`

**Created**: 2026-12-21

**Status**: Draft

**Input**: User description: "Relire et retoucher un ticket importé tel quel sans rédiger de
spécification. Discuter avec l'IA pour apporter des modifications au texte du ticket, relues par
diff ; faire une séance de relecture du texte du ticket avec les sachants ; modifier le texte
soi-même. Le texte retouché reste le texte du ticket, renvoyable dans Jira avec la détection de
conflit de la 035, vu par les agents. Il ne faut pas avoir à « Rédiger la spécification » pour
travailler sur un ticket."

## Contexte

Un ticket Jira repris tel quel (026), ou servi aux agents sans import (034), donne une story « pas
encore rédigée » : son texte est affiché en lecture seule, avec deux actions, « Rédiger la
spécification » et « Discuter avec l'IA ».

Pour toute retouche, l'utilisateur doit aujourd'hui passer par la rédaction d'une spécification :

1. la discussion avec l'IA (011) répond, mais toute demande de modification est refusée
   (« Rédigez d'abord la spécification ») ;
2. la séance de relecture avec les sachants (021) n'accepte que des spécifications rédigées ;
3. le texte ne peut pas être modifié à la main.

Or beaucoup de tickets se suffisent à eux-mêmes : il s'agit de les relire, de les préciser ou de les
corriger, pas de les réécrire sous la forme structurée d'une spécification (use cases, cas
d'acceptation codés). Obliger à rédiger une spécification pour corriger une phrase alourdit le
travail, coûte des appels au modèle et éloigne le texte de celui que l'équipe lit dans Jira.

Cette feature fait du **texte du ticket** un document de travail à part entière : on le retouche, on
le relit, on le renvoie dans Jira, sans jamais créer de spécification.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Demander des modifications du ticket à l'IA (Priority: P1)

Sur une story pas encore rédigée, l'utilisateur ouvre « Discuter avec l'IA » et demande une
modification (« ajoute le cas où le client n'a pas d'adresse », « reformule le critère 2 »). L'IA
propose un nouveau texte du ticket ; l'utilisateur voit le diff entre le texte actuel et la
proposition, puis l'accepte ou la rejette. Accepté, le texte retouché remplace le texte du ticket
dans spec-writer ; la story reste « pas encore rédigée ».

**Why this priority**: c'est le blocage remonté : on ne peut pas retoucher un ticket sans rédiger de
spécification. La discussion existe déjà, seule la proposition manque.

**Independent Test**: reprendre un ticket tel quel, demander une modification dans la discussion,
accepter la proposition : le texte affiché est le texte retouché, aucune spécification n'existe.

**Acceptance Scenarios**:

1. **Given** une story reprise telle quelle, pas encore rédigée, **When** l'utilisateur demande une
   modification à l'IA, **Then** une proposition de nouveau texte du ticket est montrée sous forme
   de diff avec le texte actuel, sans refus « Rédigez d'abord la spécification ».
2. **Given** une proposition affichée, **When** l'utilisateur l'accepte, **Then** le texte du ticket
   devient le texte proposé, la story reste « pas encore rédigée » et indique que le texte est en
   avance sur Jira.
3. **Given** une proposition affichée, **When** l'utilisateur la rejette, **Then** le texte du ticket
   ne change pas.
4. **Given** une proposition, **When** l'IA a reformulé un passage que l'utilisateur n'a pas demandé
   de changer, **Then** le diff le montre (aucun changement n'est appliqué sans être visible).

---

### User Story 2 - Renvoyer le texte retouché dans Jira (Priority: P1)

Une fois le texte retouché, l'utilisateur l'envoie dans Jira : la description du ticket est
remplacée par le texte retouché. Si le ticket a changé dans Jira depuis la reprise, le conflit est
signalé avec le diff Jira de la 035, et l'utilisateur choisit d'écraser ou de reprendre la version
Jira.

**Why this priority**: sans renvoi, la retouche reste dans spec-writer et l'équipe continue de lire
l'ancien texte dans Jira. Les deux stories P1 forment ensemble le MVP.

**Independent Test**: retoucher le texte d'un ticket, l'envoyer vers Jira : la description Jira
correspond au texte retouché et le ticket n'est plus « en avance sur Jira ».

**Acceptance Scenarios**:

1. **Given** un texte retouché non envoyé, **When** l'utilisateur l'envoie vers Jira, **Then** la
   description du ticket Jira est remplacée par le texte retouché, mise en forme Jira comprise
   (titres, listes, gras, liens, tableaux).
2. **Given** un ticket modifié dans Jira depuis la dernière reprise, **When** l'utilisateur envoie
   son texte retouché, **Then** l'envoi est suspendu et la boîte de conflit montre ce qui a changé
   dans Jira, avec les choix « Écraser avec ma version » et « Reprendre la version Jira ».
3. **Given** « Reprendre la version Jira » choisi, **When** le choix est confirmé, **Then** le texte
   du ticket redevient le texte Jira actuel et les retouches non envoyées sont abandonnées après
   confirmation.

---

### User Story 3 - Modifier le texte du ticket soi-même (Priority: P2)

L'utilisateur corrige directement le texte du ticket (une faute, un chiffre, un paragraphe) dans un
éditeur, sans passer par l'IA, et enregistre.

**Why this priority**: pour une petite correction, passer par l'IA est plus long et coûte un appel
au modèle ; c'est un complément naturel du P1.

**Independent Test**: modifier le texte à la main, enregistrer : le texte affiché est le nouveau
texte, la story est « en avance sur Jira ».

**Acceptance Scenarios**:

1. **Given** une story pas encore rédigée, **When** l'utilisateur modifie le texte et enregistre,
   **Then** le texte du ticket est remplacé par le texte saisi.
2. **Given** une saisie en cours, **When** l'utilisateur annule, **Then** le texte du ticket ne change
   pas.
3. **Given** une saisie vide, **When** l'utilisateur enregistre, **Then** l'enregistrement est refusé
   avec un message.

---

### User Story 4 - Relire le texte du ticket en séance avec les sachants (Priority: P2)

Depuis la liste des stories, l'utilisateur sélectionne une ou plusieurs stories — spécifications
rédigées ou tickets pas encore rédigés — et prépare une séance de relecture (021). Pour un ticket,
la séance parcourt son texte passage par passage (par titre, à défaut par paragraphe) ; les points
soulevés sont rattachés au passage. À la fin, le compte rendu est produit et la révision est
proposée en une fois, comme un nouveau texte du ticket relu par diff (même acceptation qu'en
User Story 1). Les points « à reporter » vont vers les sources de vérité comme aujourd'hui.

**Why this priority**: la relecture avec les sachants est un usage établi ; l'étendre aux tickets
évite de rédiger une spécification pour l'occasion. Elle s'appuie sur la proposition de la User
Story 1.

**Independent Test**: préparer une séance avec un ticket pas encore rédigé, parcourir ses passages,
noter deux points, terminer : un compte rendu est produit et un nouveau texte du ticket est proposé
par diff.

**Acceptance Scenarios**:

1. **Given** une story pas encore rédigée, **When** l'utilisateur la sélectionne dans la liste des
   stories, **Then** elle peut être ajoutée à une séance de relecture, seule ou avec des
   spécifications rédigées.
2. **Given** une séance qui contient un ticket, **When** elle est parcourue, **Then** les éléments
   présentés sont les passages du texte du ticket, dans l'ordre du texte.
3. **Given** une séance terminée avec des points tranchés sur un ticket, **When** la révision est
   demandée, **Then** un nouveau texte du ticket est proposé par diff ; accepté, il remplace le
   texte du ticket et la story reste « pas encore rédigée ».
4. **Given** une séance terminée, **When** le compte rendu est copié, **Then** il cite les passages
   du ticket concernés par chaque point.

---

### User Story 5 - Les agents et la rédaction partent du texte retouché (Priority: P3)

Le texte retouché est le texte de référence du ticket dans spec-writer : les agents de code le
lisent par `get_feature`, la conversation l'utilise comme contexte, et « Rédiger la spécification »,
lancé plus tard, part du texte retouché.

**Why this priority**: conséquence attendue des stories précédentes ; sans elle, les retouches
seraient ignorées par les autres usages.

**Independent Test**: retoucher un ticket, puis le lire par `get_feature` et lancer « Rédiger la
spécification » : les deux partent du texte retouché.

**Acceptance Scenarios**:

1. **Given** un texte retouché non encore envoyé dans Jira, **When** un agent lit la feature, **Then**
   il reçoit le texte retouché et l'indication qu'il est en avance sur Jira.
2. **Given** un texte retouché, **When** l'utilisateur lance « Rédiger la spécification », **Then**
   le besoin de départ est le texte retouché.

---

### Edge Cases

- Ticket servi aux agents sans import (034) : la première retouche (demande à l'IA, saisie, ajout à
  une séance) le reprend tel quel à la volée, sans appel au modèle, puis s'applique.
- Story « Implémentée » : la retouche, l'acceptation d'une proposition et l'ajout à une séance sont
  refusés tant qu'elle n'est pas rouverte, comme pour une spécification (verrou existant).
- Ticket modifié dans Jira pendant la retouche (surveillance de la 035) : le bandeau du ticket
  modifié s'affiche ; accepter une proposition ou enregistrer une saisie demande la même
  confirmation qu'avant une rédaction.
- Proposition de l'IA devenue obsolète (le texte a changé entre-temps par une autre acceptation ou
  une saisie) : son acceptation est refusée et une nouvelle demande est nécessaire.
- Texte du ticket vide ou absent dans Jira : la retouche part d'un texte vide ; l'IA peut proposer un
  premier texte.
- Une story déjà rédigée (avec une spécification) garde le fonctionnement actuel : discussion et
  séance portent sur la spécification, pas sur le texte du ticket.
- Texte très long : la proposition de l'IA porte sur le texte entier ; au-delà de la taille que le
  modèle peut traiter, la demande est refusée avec un message plutôt que de tronquer le texte.
- Story locale (non liée à Jira) pas encore rédigée : hors périmètre, elle garde le parcours actuel.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Sur une story liée à un ticket et pas encore rédigée, la discussion avec l'IA DOIT
  pouvoir proposer un nouveau texte du ticket, sans exiger de spécification rédigée.
- **FR-002**: Toute modification du texte du ticket proposée par l'IA DOIT être montrée sous forme
  de diff avec le texte actuel et n'être appliquée qu'après acceptation explicite de l'utilisateur.
- **FR-003**: Le texte du ticket DOIT rester un texte libre (mise en forme du ticket conservée) : la
  retouche NE DOIT PAS le restructurer en spécification ni imposer use cases ou cas d'acceptation.
- **FR-004**: L'utilisateur DOIT pouvoir modifier le texte du ticket directement et l'enregistrer ;
  un texte vide DOIT être refusé.
- **FR-005**: Une retouche acceptée ou enregistrée DOIT laisser la story « pas encore rédigée » et
  marquer le ticket comme en avance sur Jira.
- **FR-006**: Le texte précédent DOIT rester consultable après chaque retouche (historique des
  retouches : date, origine — IA, saisie, séance —, texte), pour comparer ou revenir en arrière.
- **FR-007**: L'utilisateur DOIT pouvoir envoyer le texte retouché dans Jira comme description du
  ticket, avec la détection de conflit et le diff Jira de la 035 ; après un envoi réussi, le ticket
  n'est plus en avance sur Jira et le texte envoyé devient la référence de la surveillance.
- **FR-008**: Une story pas encore rédigée liée à un ticket DOIT pouvoir être ajoutée à une séance de
  relecture, seule ou avec des spécifications rédigées.
- **FR-009**: Dans une séance, les éléments à relire d'un ticket DOIVENT être les passages de son
  texte (découpage par titres, à défaut par paragraphes), dans l'ordre du texte.
- **FR-010**: La révision de fin de séance d'un ticket DOIT être proposée comme un nouveau texte du
  ticket relu par diff (FR-002), et garantir comme aujourd'hui que les points tranchés sont pris en
  compte et que les points reportés sont listés.
- **FR-011**: Les agents (`get_feature`), la conversation et « Rédiger la spécification » DOIVENT
  utiliser le texte retouché du ticket.
- **FR-012**: Sur un ticket non encore repris (034), la première retouche ou l'ajout à une séance
  DOIT le reprendre tel quel, sans appel au modèle, puis s'appliquer.
- **FR-013**: Une story « Implémentée » DOIT refuser toute retouche de son texte, comme elle refuse
  toute nouvelle version de spécification.
- **FR-014**: Une proposition de l'IA dont le texte de départ n'est plus le texte actuel du ticket
  NE DOIT PAS pouvoir être acceptée.
- **FR-015**: Les stories déjà rédigées et les stories locales NE DOIVENT PAS changer de
  comportement.

### Key Entities

- **Texte du ticket**: le texte de travail d'une story pas encore rédigée liée à un ticket ; repris
  de Jira, puis retouché ; état par rapport à Jira (à jour, en avance, ticket modifié dans Jira).
- **Retouche**: une modification du texte du ticket ; date, origine (IA, saisie, séance), texte
  avant et après.
- **Proposition de retouche**: un nouveau texte proposé par l'IA, rattaché au texte de départ, en
  attente d'acceptation ou de rejet.
- **Passage**: une partie du texte du ticket (sous un titre, ou un paragraphe), élément relu en
  séance et support des points soulevés.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Un utilisateur corrige le texte d'un ticket repris et l'envoie dans Jira sans jamais
  lancer « Rédiger la spécification » (0 spécification créée dans le parcours).
- **SC-002**: Une petite correction à la main (saisie, enregistrement, envoi) se fait en moins d'une
  minute.
- **SC-003**: 100 % des modifications appliquées au texte du ticket ont été vues en diff (IA,
  séance) ou saisies par l'utilisateur ; aucune n'est appliquée sans action de sa part.
- **SC-004**: Après envoi, la description Jira est identique au texte retouché, à la conversion de
  mise en forme près, sur le jeu d'essai (titres, listes, gras, liens, tableaux).
- **SC-005**: Un ticket pas encore rédigé peut être relu en séance avec les sachants, avec compte
  rendu et révision, sans spécification.

## Assumptions

- Le renvoi dans Jira reste une action explicite (« Envoyer vers Jira »), comme pour une
  spécification : une retouche n'écrit pas seule dans Jira.
- Le texte du ticket est manipulé en Markdown dans spec-writer et converti vers la mise en forme
  Jira à l'envoi, avec les conversions déjà en place pour les spécifications.
- La proposition de l'IA porte sur le texte entier du ticket ; les éléments du ticket autres que la
  description (titre, champs, pièces jointes) ne sont pas retouchés par cette feature.
- La séance de relecture d'un ticket ne propose pas de points pré-remplis (hypothèses, questions
  ouvertes) : les sachants soulèvent les points sur les passages.
- Une seule proposition de l'IA est en attente à la fois par story, comme aujourd'hui.
- Toute nouvelle consigne du modèle (retouche d'un texte libre, révision de séance d'un ticket) est
  qualifiée par l'évaluation LLM du projet, avec l'accord du mainteneur pour la consommation de
  crédits.
