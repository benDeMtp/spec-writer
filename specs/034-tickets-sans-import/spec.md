# Feature Specification: Tickets Jira servis aux agents sans import

**Feature Branch**: `feature/037-tickets-sans-import`

**Created**: 2026-12-18

**Status**: Draft

**Input**: User description: "Tickets Jira servis aux agents sans import (chantier 2 de la refonte du
lien Jira). Retour utilisateur : « Obligé d'importer explicitement un ticket jira pour pouvoir
travailler dessus avec son agent. Alors que le ticket dans jira peut être utilisé tel quel. Même non
importé, un ticket doit pouvoir être traité. » Les agents voient aussi les tickets du périmètre qui
sont à implémenter, sans import préalable, avec le sprint en cours pour prioriser (« il faut avoir
l'information si ça concerne le sprint en cours pour les prioriser »). Une écriture d'un agent sur un
ticket non importé l'importe tel quel, sans IA. Dans l'outil, un ticket non importé se rédige ou
change de statut directement."

## Contexte

Aujourd'hui, un agent de code (passerelle MCP) ne voit que les **stories** de spec-writer prêtes ou
en cours. Un ticket Jira qui n'a pas été importé n'existe pas pour lui, même s'il est planifié, dans
le sprint, et parfaitement lisible tel quel. L'utilisateur doit donc ouvrir spec-writer, trouver le
ticket dans l'onglet Tickets et l'importer avant que son agent puisse le prendre : c'est une étape
sans valeur, qui ne change pas le texte du ticket (l'import tel quel de la 026 recopie ce texte).

Par ailleurs, la liste rendue aux agents n'indique pas ce qui est dans le sprint en cours : un agent
ne peut pas savoir par quoi commencer.

Cette feature est le deuxième des trois chantiers de la refonte du lien Jira. Elle s'appuie sur le
premier (033) : le statut d'un ticket est traduit en statut spec-writer (Prête, En cours,
Implémentée) par la correspondance du projet, ce qui permet de dire quels tickets sont « à
implémenter » sans les importer. Le troisième chantier (surveillance des tickets en travail, conflit
montré par le diff Jira) s'appuiera sur les tickets lus par les agents.

## Clarifications

### Session 2026-12-18

- Q : Quels tickets non importés un agent voit-il ? → R : Les tickets du label de reconnaissance du
  projet (024), du premier niveau (pas les sous-tâches), dont le statut traduit est Prête ou En
  cours, et qui n'ont pas de story liée (sinon c'est la story qui est servie).
- Q : Un conflit sur le texte se règle-t-il par une fusion par l'IA ? → R : Non, hors de cette
  feature : l'import implicite est l'import tel quel, sans IA ; le conflit est l'objet du chantier
  suivant.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Un agent voit et lit un ticket non importé (Priority: P1)

Un développeur demande à son agent de code « quelles features sont à implémenter ? ». La liste
contient les stories prêtes ou en cours, comme aujourd'hui, **et** les tickets Jira du périmètre du
projet qui sont à implémenter sans avoir été importés. Chaque élément dit s'il s'agit d'une story de
spec-writer ou d'un ticket Jira. L'agent lit ensuite un ticket par sa clé Jira (« AGD-42 ») et reçoit
son titre, son texte complet relu dans Jira, son type, son ticket parent, son statut et son sprint.

**Why this priority**: c'est le retour utilisateur : un ticket Jira doit pouvoir être traité par un
agent sans passer par spec-writer.

**Independent Test**: un ticket du label, au statut « À faire », jamais importé : il figure dans la
liste rendue à l'agent, marqué comme ticket, et sa lecture par clé rend son texte entier.

**Acceptance Scenarios**:

1. **Given** un ticket du label de reconnaissance, du premier niveau, au statut « À faire » (Prête)
   et sans story liée, **When** un agent demande la liste des features du projet, **Then** le
   ticket y figure avec sa clé, son titre, son statut (Prête) et l'indication « ticket Jira ».
2. **Given** le même ticket, **When** l'agent demande la feature par sa clé Jira, **Then** il reçoit
   le titre, le texte complet du ticket relu dans Jira (sans la coupe de l'index), le type, le ticket
   parent, le statut Jira et le statut traduit, et l'indication qu'aucune spécification n'est
   rédigée.
3. **Given** un ticket lié à une story, **When** l'agent liste les features, **Then** seule la story
   figure (une fois), et la demander par la clé du ticket rend la story.
4. **Given** une sous-tâche, un ticket hors du label, un ticket terminé ou un ticket sans statut
   connu, **When** l'agent liste les features, **Then** ils n'y figurent
   pas.
5. **Given** une story liée, **When** l'agent la demande par son identifiant habituel ou par la clé
   de son ticket, **Then** il reçoit la même réponse.

---

### User Story 2 - Le sprint en cours d'abord (Priority: P1)

Chaque feature rendue à l'agent, story ou ticket, dit si elle fait partie du sprint en cours, et
lequel. La liste commence par celles du sprint en cours, dans l'ordre du sprint, puis donne les
autres, les plus récemment modifiées d'abord. L'agent peut demander le sprint en cours seulement. La
description de l'outil lui dit de traiter d'abord le sprint en cours.

**Why this priority**: retour utilisateur explicite ; sans cela, servir plus de tickets rend la liste
plus longue sans aider à choisir.

**Independent Test**: deux tickets à implémenter, l'un dans le sprint actif : il vient en tête avec le
nom du sprint ; la demande « sprint en cours seulement » ne rend que lui.

**Acceptance Scenarios**:

1. **Given** un sprint actif qui contient le ticket A, et un ticket B hors sprint plus récent,
   **When** l'agent liste les features, **Then** A vient avant B et porte le nom du sprint ; B porte
   « aucun sprint ».
2. **Given** plusieurs features du sprint en cours, **When** l'agent liste, **Then** elles suivent le
   même ordre que la rubrique « Sprint en cours » de l'accueil (031).
3. **Given** la demande « sprint en cours seulement », **When** l'agent liste, **Then** seules les
   features du sprint actif sont rendues ; sans sprint lisible (projet sans tableau Agile, erreur de
   lecture), la liste est vide et la raison est donnée.
4. **Given** une story liée dont le ticket est dans le sprint actif, **When** l'agent la lit, **Then**
   la réponse donne le sprint, comme aujourd'hui (031).

---

### User Story 3 - Un agent travaille sur un ticket non importé (Priority: P2)

L'agent veut changer le statut d'un ticket non importé (« je commence AGD-42 ») ou en prendre la
prochaine tâche. Le ticket est alors importé tel quel, sans IA, en story liée ; l'opération demandée
continue sur cette story ; le journal des accès dit quel agent l'a importé. L'agent n'a rien de plus à
faire, et l'utilisateur retrouve la story dans spec-writer.

**Why this priority**: lire suffit à beaucoup d'usages ; écrire demande une story (le statut, les
tâches et le journal sont rattachés à une story). L'import implicite garde ces règles sans étape
manuelle.

**Independent Test**: l'agent passe un ticket non importé à « En cours » : le ticket fait la
transition dans Jira, une story liée « pas encore rédigée » existe, et le journal dit « importé par »
le nom de l'agent.

**Acceptance Scenarios**:

1. **Given** un ticket non importé servi à l'agent, **When** l'agent change son statut, **Then** le
   ticket est importé tel quel, la transition est faite dans Jira (033) et la réponse est celle d'une
   story liée, avec son identifiant.
2. **Given** un ticket non importé, **When** l'agent demande sa prochaine tâche, **Then** le ticket est
   importé tel quel et la réponse est celle d'une story sans tâches (comme aujourd'hui pour une story
   sans tâches).
3. **Given** un import implicite, **When** l'utilisateur consulte le journal des agents, **Then** une
   ligne dit que l'agent X a importé le ticket, et à quelle heure.
4. **Given** deux agents qui écrivent sur le même ticket non importé au même moment, **When** les deux
   demandes arrivent, **Then** une seule story est créée et les deux opérations portent sur elle.
5. **Given** un ticket que Jira ne rend plus (supprimé, hors du label depuis la dernière lecture),
   **When** l'agent écrit dessus, **Then** l'écriture est refusée avec une raison claire et rien n'est
   importé.
6. **Given** une lecture seule (liste, lecture d'une feature), **When** l'agent lit un ticket non
   importé, **Then** rien n'est importé.

---

### User Story 4 - Dans l'outil, un ticket se traite sans import préalable (Priority: P3)

Dans l'onglet Tickets de la page Stories, l'utilisateur voit un ticket arrivé. Son action principale
est « Traiter » : le ticket est importé tel quel à la volée et la page de la story s'ouvre, où il
peut rédiger la spécification ou changer le statut, comme pour toute story. « Voir le ticket » (la
fiche du ticket, avec l'import par l'IA) reste disponible en action secondaire.

**Why this priority**: l'outil doit suivre la même logique que les agents, mais le parcours actuel
(voir le ticket, l'importer) reste possible.

**Independent Test**: depuis l'onglet Tickets, « Traiter » sur un ticket non importé ouvre la page de
la story créée à l'instant, « pas encore rédigée », avec le statut lu dans Jira ; aucun appel à l'IA
n'a servi à l'import.

**Acceptance Scenarios**:

1. **Given** un ticket non importé dans l'onglet Tickets, **When** l'utilisateur choisit « Traiter »,
   **Then** le ticket est importé tel quel et la page de la nouvelle story s'ouvre, avec « Rédiger la
   spécification » et le choix du statut.
2. **Given** un ticket déjà importé, **When** l'utilisateur regarde la ligne, **Then** l'action est
   « Ouvrir la story », sans nouvel import.
3. **Given** l'onglet Tickets, **When** il s'affiche, **Then** « Voir le ticket » apparaît comme
   action secondaire, après « Traiter ».
4. **Given** Jira injoignable, **When** l'utilisateur choisit « Traiter », **Then** un message dit que
   le ticket n'a pas pu être relu et rien n'est créé.

---

### Edge Cases

- **Ticket importé entre la liste et l'écriture** : l'écriture porte sur la story existante, aucun
  second import.
- **Clé Jira d'un autre projet spec-writer** : la clé est résolue dans le projet de l'agent ; un ticket
  d'un projet sur lequel l'agent n'interroge pas est refusé comme une feature inconnue.
- **Clé inconnue de l'index** : refus « feature inconnue », sans appel à Jira.
- **Jira injoignable à la lecture d'un ticket** : le texte de l'index est rendu, signalé comme
  possiblement coupé et non relu ; l'agent reçoit la date de dernière synchronisation.
- **Jira injoignable à l'écriture** : l'import implicite est refusé (il faut relire le ticket) et rien
  n'est créé.
- **Accès des agents coupé ou consentement Jira retiré** : mêmes refus qu'aujourd'hui.
- **Projet sans Jira** : la liste ne contient que les stories, comme aujourd'hui.
- **Ticket du sprint mais terminé** : il n'est pas servi (il n'est plus à implémenter).
- **Sprint illisible** : les features sont rendues sans sprint, dans l'ordre des dates ; la raison est
  donnée à l'agent.
- **Story non liée** : servie selon les règles actuelles, sans sprint ni clé Jira.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001** : La liste des features rendue à un agent DOIT contenir, en plus des stories servies
  aujourd'hui, les tickets de l'index du projet qui remplissent toutes ces conditions : ticket du
  premier niveau (pas une sous-tâche), dans le périmètre du label de reconnaissance (024), statut
  traduit Prête ou En cours (033), sans story liée.
- **FR-002** : Chaque feature de la liste DOIT indiquer sa source : story de spec-writer ou ticket Jira.
  Un ticket DOIT porter sa clé Jira ; une story liée DOIT porter la clé de son ticket.
- **FR-003** : Chaque feature DOIT porter le nom du sprint actif qui contient son ticket, ou rien.
- **FR-004** : La liste DOIT être ordonnée : d'abord les features du sprint en cours, dans l'ordre du
  sprint (031), puis les autres, de la plus récemment modifiée à la plus ancienne.
- **FR-005** : L'agent DOIT pouvoir demander les seules features du sprint en cours ; sans sprint
  lisible, la réponse est vide et dit pourquoi.
- **FR-006** : La description des outils DOIT dire aux agents de traiter d'abord les features du
  sprint en cours, et qu'un ticket se lit et se traite par sa clé Jira.
- **FR-007** : Toute opération d'un agent qui désigne une feature DOIT accepter son identifiant
  spec-writer ou la clé Jira de son ticket. Une clé est résolue vers la story liée si elle existe,
  sinon vers le ticket de l'index du projet.
- **FR-008** : La lecture d'un ticket non importé DOIT rendre son titre, son texte complet relu dans
  Jira et converti comme à l'import, son type, son ticket parent, son statut Jira, son statut
  traduit, son sprint et l'indication qu'aucune spécification n'est rédigée.
- **FR-009** : Une lecture (liste, lecture d'une feature) NE DOIT rien créer ni importer.
- **FR-010** : Une écriture d'un agent sur un ticket non importé (changement de statut, prochaine
  tâche, prise ou fin de tâche, synchronisation des tâches) DOIT d'abord importer le ticket tel quel,
  sans IA, puis faire l'opération sur la story créée, avec les règles de la 033.
- **FR-011** : L'import implicite DOIT être inscrit au journal des agents avec le nom de l'agent, la
  clé du ticket et l'heure.
- **FR-012** : Deux écritures simultanées sur le même ticket non importé NE DOIVENT créer qu'une
  story.
- **FR-013** : L'import implicite DOIT être refusé, sans rien créer, si le ticket ne peut pas être
  relu dans Jira ou n'est plus dans le périmètre.
- **FR-014** : Dans l'onglet Tickets, l'action principale d'un ticket non importé (« Traiter ») DOIT
  l'importer tel quel puis ouvrir la page de la story, où se rédigent la spécification et le statut ;
  « Voir le ticket » DOIT rester disponible comme action secondaire.
- **FR-015** : Les règles d'accès actuelles (accès des agents activé, consentement Jira, périmètre du
  label) DOIVENT s'appliquer aux tickets comme aux stories.

### Key Entities

- **Feature servie à un agent** : une story de spec-writer, ou un ticket Jira du périmètre à
  implémenter et sans story liée. Attributs vus par l'agent : identifiant (spec-writer ou clé Jira),
  source, titre, statut traduit, statut Jira, sprint, version rédigée ou non, date de modification.
- **Import implicite** : création d'une story liée tel quel à partir d'un ticket, déclenchée par une
  écriture ; inscrite au journal avec l'agent ou l'utilisateur à son origine.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001** : Un agent prend un ticket Jira du périmètre et commence à travailler dessus sans
  qu'aucune action ne soit faite dans spec-writer (zéro import manuel).
- **SC-002** : Dans la liste rendue à l'agent, 100 % des features du sprint en cours précèdent les
  autres, et chacune dit son sprint.
- **SC-003** : La liste des features d'un projet de 500 tickets indexés est rendue en moins de 2
  secondes.
- **SC-004** : La lecture d'un ticket rend son texte entier, même au-delà de la longueur gardée par
  l'index.
- **SC-005** : Aucune écriture concurrente ne crée deux stories pour un même ticket.
- **SC-006** : Aucun appel à l'IA n'est fait pour un import implicite.

## Assumptions

- La 033 est livrée : le statut d'un ticket se traduit par la correspondance du projet, et un
  changement de statut d'une story liée fait la transition dans Jira.
- L'index contient pour chaque ticket son statut, sa catégorie, son type, son parent, ses labels et
  ses sprints (022, 024, 031) ; un ticket n'est servi que s'il a été indexé.
- L'import tel quel de la 026 est l'import implicite ; il ne change pas.
- La surveillance des tickets lus par les agents et l'alerte de désynchronisation relèvent du
  chantier suivant (035).
- Les identifiants des stories ne changent pas ; la clé Jira est un second moyen de les désigner.
