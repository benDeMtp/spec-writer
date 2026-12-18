# Feature Specification: Statuts reliés à Jira

**Feature Branch**: `feature/036-statuts-jira`

**Created**: 2026-12-18

**Status**: Draft

**Input**: User description: "Statuts reliés à Jira (chantier 1 de la refonte du lien Jira).
Brouillon devient un statut propre à spec-writer : une story locale, pas encore liée à un ticket.
Prête à implémenter, En cours et Implémentée correspondent au statut du ticket lié dans Jira (ou
dans tout autre gestionnaire de tickets) : le statut affiché est lu dans Jira, et le changer (par
l'utilisateur, par un agent de code ou par le suivi des tâches) déclenche la transition Jira ; un
refus de Jira refuse le changement. Réglage par projet qui associe chaque statut à un ou plusieurs
statuts Jira ; sans réglage, repli sur les catégories Jira. Lier une story la sort du Brouillon ;
une story liée ne revient plus en Brouillon. Retour utilisateur : « Les status de spec-writer
manquent de clarté, brouillon devrait être uniquement sur spec-writer, puis les autres status
correspondre à un status dans Jira (ou n'importe quel autre backend) »."

## Contexte

Aujourd'hui, le statut d'implémentation d'une story (Brouillon, Prête à implémenter, En cours,
Implémentée) est une valeur propre à spec-writer, sans rapport avec le statut du ticket Jira lié :

- une story peut être « Prête » dans spec-writer et « Terminé » dans Jira ;
- changer le statut dans spec-writer ne change rien dans Jira, sauf quand un agent ou les tâches
  font avancer la story ;
- « Brouillon » s'applique aussi bien à une idée locale qu'à un ticket Jira déjà planifié.

L'utilisateur ne sait donc pas lequel des deux statuts fait foi. Cette feature fait de Jira la
référence du statut d'une story liée et réserve Brouillon au travail local. C'est le premier des
trois chantiers de la refonte du lien Jira ; les deux suivants (tickets servis aux agents sans
import, surveillance des tickets et conflit par diff) s'appuient sur ce statut.

## Clarifications

### Session 2026-12-18

- Q : Une story non liée à un ticket peut-elle prendre d'autres statuts que Brouillon ? → R : Dans
  un projet relié à Jira, non : elle reste Brouillon, et la passer « Prête » propose de créer son
  ticket. Dans un projet sans Jira, les quatre statuts restent locaux, comme aujourd'hui.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Le statut d'une story liée est celui de son ticket (Priority: P1)

L'utilisateur ouvre une story liée à un ticket Jira. Le statut affiché est celui du ticket, traduit
en statut spec-writer, avec le nom du statut Jira à côté (par exemple « En cours · Jira : En revue »).
Partout où le statut d'une story apparaît (page de la story, page d'une version, accueil, page
Stories, sprint en cours, agents de code), c'est ce statut qui s'affiche. Quand quelqu'un fait
avancer le ticket dans Jira, spec-writer le montre sans action de l'utilisateur.

**Why this priority**: c'est la cause de la confusion remontée. Tant que deux statuts coexistent,
aucune autre amélioration du lien Jira ne sera claire.

**Independent Test**: lier une story à un ticket, passer le ticket à « Terminé » dans Jira,
synchroniser : la story est dite Implémentée, avec « Jira : Terminé ».

**Acceptance Scenarios**:

1. **Given** une story liée à un ticket au statut Jira « À faire », **When** l'utilisateur ouvre sa
   page, **Then** il voit « Prête à implémenter · Jira : À faire ».
2. **Given** le ticket passe à « En cours » dans Jira, **When** spec-writer relit le ticket
   (synchronisation ou ouverture de la story), **Then** la story est dite « En cours » partout où
   son statut s'affiche.
3. **Given** le ticket passe à un statut terminé dans Jira, **When** spec-writer le relit,
   **Then** la story est Implémentée, et donc verrouillée comme aujourd'hui (ni réponse, ni
   version, ni envoi vers Jira).
4. **Given** une story liée était « Brouillon » dans spec-writer avant cette feature, **When** son
   ticket est relu, **Then** elle prend le statut traduit de son ticket et n'est plus en Brouillon.
5. **Given** Jira est injoignable, **When** l'utilisateur ouvre la story, **Then** il voit le
   dernier statut connu, avec la date de sa dernière lecture et une mention qu'il n'a pas pu être
   relu.

---

### User Story 2 - Changer le statut dans spec-writer fait avancer le ticket (Priority: P1)

L'utilisateur change le statut d'une story liée depuis spec-writer. Le ticket change de statut dans
Jira, par une transition. Un agent de code qui passe une feature en cours ou implémentée, et le
suivi des tâches qui fait avancer une story, font de même. Si Jira refuse, le statut ne change pas
et l'utilisateur ou l'agent apprend pourquoi.

**Why this priority**: sans écriture, la story liée deviendrait en lecture seule et l'utilisateur
devrait aller dans Jira pour la moindre action.

**Independent Test**: passer une story liée de « Prête » à « En cours » dans spec-writer ; le
ticket est « En cours » dans Jira.

**Acceptance Scenarios**:

1. **Given** une story liée « Prête à implémenter », **When** l'utilisateur choisit « En cours »,
   **Then** le ticket passe au statut Jira associé à « En cours », et la story est dite « En cours ».
2. **Given** Jira n'offre aucune transition vers le statut visé depuis le statut actuel, **When**
   l'utilisateur fait ce choix, **Then** le statut ne change ni dans Jira ni dans spec-writer, et un
   message dit quelle transition manque et qu'elle peut se faire dans Jira.
3. **Given** Jira est injoignable ou refuse la transition, **When** l'utilisateur change le statut,
   **Then** rien ne change, et un message dit ce qui s'est passé et quoi faire ensuite.
4. **Given** une story liée « Implémentée », **When** l'utilisateur choisit un statut antérieur,
   **Then** la confirmation qui rappelle la date d'implémentation est demandée comme aujourd'hui,
   puis la transition est faite dans Jira.
5. **Given** un agent de code appelle le passage d'une feature liée de « Prête » à « En cours » (ou
   de « En cours » à « Implémentée »), **When** Jira accepte la transition, **Then** le ticket et
   la story changent de statut ; **When** Jira la refuse, **Then** l'agent reçoit un refus explicite
   et rien ne change.
6. **Given** une story liée dont le statut suit ses tâches, **When** l'avancement des tâches change
   son statut (toutes à faire, au moins une commencée, toutes terminées), **Then** le ticket fait la
   transition correspondante dans Jira.
7. **Given** une story liée, **When** l'utilisateur ouvre le choix du statut, **Then** Brouillon
   n'est pas proposé.

---

### User Story 3 - Régler la correspondance des statuts d'un projet (Priority: P2)

L'utilisateur indique, dans les réglages Jira du projet, quels statuts Jira correspondent à « Prête
à implémenter », à « En cours » et à « Implémentée ». Il peut en associer plusieurs à chacun (par
exemple « En cours » et « En revue » pour « En cours »). Le premier statut de chaque liste est celui
que vise spec-writer quand il fait une transition. Sans réglage, spec-writer s'appuie sur les
catégories de Jira.

**Why this priority**: le repli sur les catégories suffit à la plupart des projets ; le réglage sert
les workflows Jira où un statut « en cours » signifie autre chose (par exemple « En recette »
considéré comme implémenté).

**Independent Test**: associer « En recette » à « Implémentée », passer un ticket « En recette »
dans Jira : la story est dite Implémentée.

**Acceptance Scenarios**:

1. **Given** un projet sans réglage, **When** un ticket lié est dans un statut de catégorie « à
   faire », « en cours » ou « terminé », **Then** la story est respectivement Prête à implémenter,
   En cours ou Implémentée.
2. **Given** un réglage qui associe « En recette » à « Implémentée », **When** le ticket lié passe à
   « En recette », **Then** la story est Implémentée.
3. **Given** un statut Jira absent du réglage, **When** un ticket lié y passe, **Then** la story
   suit la catégorie de ce statut.
4. **Given** l'utilisateur ouvre le réglage, **When** il choisit les statuts, **Then** il les choisit
   parmi les statuts Jira déjà vus dans le projet, et peut en saisir un autre.
5. **Given** un même statut Jira associé à deux statuts spec-writer, **When** l'utilisateur
   enregistre, **Then** le réglage est refusé avec un message qui nomme le statut en double.

---

### User Story 4 - Brouillon, le statut d'une story pas encore dans Jira (Priority: P2)

Dans un projet relié à Jira, une story qui n'a pas de ticket est en Brouillon : c'est un travail
local. Pour la rendre prête, l'utilisateur crée son ticket ; elle prend alors le statut de ce
ticket. Une story qui a un ticket ne redevient jamais Brouillon. Dans un projet sans Jira, rien ne
change : les quatre statuts restent locaux.

**Why this priority**: c'est la seconde moitié de la demande. Elle donne un sens net à Brouillon,
mais les stories liées (User Stories 1 et 2) portent l'essentiel de la valeur.

**Independent Test**: dans un projet relié à Jira, créer une story locale : elle est Brouillon et ne
propose que « Prête — créer le ticket ». Créer le ticket : elle prend son statut Jira.

**Acceptance Scenarios**:

1. **Given** un projet relié à Jira et une story sans ticket, **When** l'utilisateur ouvre le choix
   du statut, **Then** il voit Brouillon et une action « Prête à implémenter : créer le ticket
   Jira », qui ouvre la création du ticket depuis la dernière version.
2. **Given** une story sans ticket ni version, **When** l'utilisateur veut la rendre prête,
   **Then** l'outil explique qu'il faut d'abord une version (ou importer un ticket) et n'offre pas
   l'action.
3. **Given** une story Brouillon, **When** son ticket est créé ou qu'un ticket est importé en story,
   **Then** la story prend le statut traduit du ticket.
4. **Given** le ticket lié d'une story est supprimé dans Jira (lien perdu), **When** spec-writer le
   constate, **Then** la story redevient Brouillon, et la mention du lien perdu reste affichée.
5. **Given** un projet sans Jira configuré, **When** l'utilisateur change le statut d'une story,
   **Then** les quatre statuts sont proposés et enregistrés localement, comme aujourd'hui.

---

### Edge Cases

- **Statut Jira inconnu de spec-writer** (nouveau statut ajouté au workflow) : la catégorie Jira du
  statut décide, et le statut apparaît ensuite dans les choix du réglage.
- **Transition indirecte** : si Jira n'a pas de transition directe vers le statut visé, spec-writer
  passe par un statut « en cours » quand c'est le seul détour possible, comme le suivi des tâches le
  fait déjà ; il ne passe jamais par une annulation. Sinon, le changement est refusé (User Story 2,
  scénario 2).
- **Ticket réouvert dans Jira** : une story Implémentée dont le ticket revient à « à faire » ou « en
  cours » n'est plus verrouillée. La confirmation n'est demandée que pour un changement fait dans
  spec-writer.
- **Story liée avec des tâches** : « En cours » et « Implémentée » restent réservés aux tâches, comme
  aujourd'hui. Choisir « Prête à implémenter » suspend le suivi des tâches ; Brouillon n'étant plus
  proposé à une story liée, c'est le seul moyen de le suspendre.
- **Tâches terminées sans réglage du statut d'arrivée** (023) : la story ne passe pas en Implémentée
  dans Jira, comme aujourd'hui ; la story reste dans le statut que donne son ticket.
- **Écart entre le statut local et Jira** (changement fait dans Jira pendant que spec-writer était
  fermé) : Jira gagne à la relecture suivante, sans confirmation.
- **Ticket hors du label de reconnaissance** (024) : son statut est lu et changé de la même façon ;
  le label ne règle que ce que voient les agents.
- **Stories non liées existantes dans un projet relié à Jira**, à un autre statut que Brouillon :
  elles gardent leur statut affiché, mais le choix du statut ne leur propose plus que Brouillon et la
  création du ticket.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Le statut d'une story liée à un ticket DOIT être déduit du statut de ce ticket, par la
  correspondance du projet (FR-008) ou, à défaut, par la catégorie du statut Jira.
- **FR-002**: Partout où le statut d'une story liée s'affiche, le nom du statut Jira DOIT être
  visible à côté du statut spec-writer, au moins sur la page de la story et sur celle d'une version.
- **FR-003**: Le statut d'une story liée DOIT être relu dans Jira à chaque synchronisation Jira et à
  l'ouverture de sa page ; une relecture impossible DOIT laisser le dernier statut connu, affiché
  avec la date de sa lecture et l'indication qu'il n'est peut-être plus à jour.
- **FR-004**: Changer le statut d'une story liée, par l'utilisateur, par un agent de code ou par le
  suivi des tâches, DOIT déclencher une transition du ticket vers le premier statut Jira associé au
  statut visé, ou vers un statut de la catégorie correspondante à défaut de réglage.
- **FR-005**: Si la transition est impossible (aucune transition offerte, refus, Jira injoignable),
  le statut NE DOIT changer ni dans Jira ni dans spec-writer, et la réponse DOIT dire la cause et
  l'action possible, dans un vocabulaire métier.
- **FR-006**: Une transition NE DOIT jamais passer par un statut d'annulation ; un seul détour par un
  statut « en cours » est permis quand aucune transition directe n'existe.
- **FR-007**: Les règles actuelles restent : un agent ne peut que passer de Prête à En cours et
  d'En cours à Implémentée, sur une feature sans tâches ; quitter Implémentée depuis spec-writer
  demande une confirmation ; une story Implémentée est verrouillée.
- **FR-008**: Chaque projet DOIT pouvoir associer à « Prête à implémenter », « En cours » et
  « Implémentée » une liste ordonnée de statuts Jira, chaque statut Jira n'apparaissant qu'une fois
  dans l'ensemble du réglage ; le réglage DOIT pouvoir être supprimé pour revenir aux catégories.
- **FR-009**: Le réglage DOIT proposer les statuts Jira déjà connus du projet et accepter un statut
  saisi.
- **FR-010**: Dans un projet relié à Jira, une story sans ticket DOIT être en Brouillon, et le seul
  autre choix offert DOIT être de créer son ticket (à partir de sa dernière version).
- **FR-011**: Une story liée NE DOIT jamais revenir en Brouillon par un choix de l'utilisateur ou
  d'un agent ; Brouillon NE DOIT pas lui être proposé.
- **FR-012**: Créer le ticket d'une story, ou importer un ticket en story, DOIT donner à la story le
  statut traduit du ticket.
- **FR-013**: Une story dont le ticket lié a disparu de Jira DOIT redevenir Brouillon.
- **FR-014**: Dans un projet sans Jira configuré, les quatre statuts DOIVENT rester choisis et
  enregistrés localement, sans changement de comportement.
- **FR-015**: Le statut servi aux agents de code (liste et contenu des features) DOIT être le statut
  déduit de Jira pour une story liée.
- **FR-016**: La lecture et le changement du statut DOIVENT passer par une capacité indépendante de
  Jira, de sorte qu'un autre gestionnaire de tickets puisse fournir le même service sans changer les
  règles des statuts.
- **FR-017**: Chaque changement de statut fait dans Jira par spec-writer DOIT être tracé (qui :
  utilisateur, agent nommé ou tâches ; statut Jira de départ et d'arrivée), comme les changements
  faits aujourd'hui par les agents.

### Key Entities

- **Statut d'implémentation** : Brouillon, Prête à implémenter, En cours, Implémentée. Brouillon est
  propre à spec-writer ; les trois autres, pour une story liée, sont la traduction du statut de son
  ticket.
- **Correspondance des statuts d'un projet** : pour chaque statut spec-writer sauf Brouillon, liste
  ordonnée de statuts Jira ; le premier est la cible des transitions. Absente, les catégories Jira
  s'appliquent.
- **Statut du ticket** : nom du statut Jira, sa catégorie, la date de dernière lecture.
- **Gestionnaire de tickets** : ce qui lit et change le statut d'un ticket ; Jira aujourd'hui.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Pour 100 % des stories liées, le statut affiché dans spec-writer correspond au statut
  du ticket dans Jira après la synchronisation suivante ou à l'ouverture de la story.
- **SC-002**: Un changement de statut fait dans spec-writer sur une story liée est visible dans Jira
  dès la réponse de l'outil, sans autre action de l'utilisateur.
- **SC-003**: Aucun changement de statut refusé par Jira ne laisse un statut différent entre
  spec-writer et Jira.
- **SC-004**: Un utilisateur sait, sans quitter la page de la story, quel est le statut Jira du
  ticket et si ce statut est à jour.
- **SC-005**: Dans un projet relié à Jira, aucune story liée n'est en Brouillon, et aucune story non
  liée n'est proposée « Prête » sans création de ticket.
- **SC-006**: Un projet sans Jira garde exactement le comportement actuel des statuts (tests
  existants inchangés).

## Assumptions

- « Projet relié à Jira » : Jira est configuré dans l'outil et le projet a une clé de projet Jira
  (la sienne ou la clé par défaut).
- La relecture du statut à l'ouverture d'une story est un appel léger à Jira ; elle n'attend pas la
  synchronisation complète.
- Le réglage « Suivi des tâches dans Jira » (023) garde son rôle pour les sous-tâches ; son statut
  d'arrivée reste celui des tâches. La correspondance de cette feature ne concerne que la story.
- Les catégories Jira (à faire, en cours, terminé) existent dans toute instance Jira Server / Data
  Center visée.
- Le chantier 2 (tickets servis aux agents sans import) et le chantier 3 (surveillance et conflit par
  diff) sont hors périmètre ; ils réutiliseront la traduction des statuts définie ici.
- Les stories non liées d'un projet relié à Jira qui ont aujourd'hui un autre statut que Brouillon ne
  sont pas modifiées par la mise à jour ; seule l'offre de choix change.
