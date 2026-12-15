# Feature Specification: Stories du sprint en cours

**Feature Branch**: `feature/034-sprint-en-cours`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "Voir facilement les stories planifiées dans le sprint en cours. L'utilisateur veut, depuis spec-writer, repérer d'un coup d'œil les stories (et tickets Jira du projet) qui sont planifiées dans le sprint Jira actif, pour savoir lesquelles rédiger ou relire en priorité. Prérequis exprimé avant le chantier 5 de la refonte UX."

## Clarifications

### Session 2026-12-14

- Q : Où voir les stories du sprint en cours ? → R : une rubrique « Sprint en cours » sur l'accueil,
  avec l'étape et l'action suivante de chaque story, **et** un filtre « Sprint en cours » sur la
  page Stories (onglet des stories et onglet des tickets).

### Session 2026-12-15

- Q : L'agent doit-il connaître les stories du sprint en cours ? → R : oui. L'agent conversationnel
  reçoit un outil qui rend le sprint en cours (tickets, étape et action suivante de chaque story),
  appelé quand la question porte sur le sprint. La rubrique de l'accueil et l'outil donnent la même
  information.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Le sprint en cours sur l'accueil (Priority: P1)

En ouvrant l'outil, l'utilisateur voit sur l'accueil une rubrique « Sprint en cours » : le nom du
sprint actif, sa date de fin, et la liste des tickets du projet planifiés dans ce sprint. Pour
chacun, il voit s'il a déjà une story dans l'outil, l'étape où elle en est (pas encore rédigée,
rédigée, tâches proposées…) et l'action suivante, en un clic. Il sait ainsi quelles stories rédiger
ou relire en priorité, sans ouvrir Jira.

**Why this priority**: c'est le besoin exprimé : repérer d'un coup d'œil ce qui est engagé dans le
sprint, là où l'utilisateur arrive.

**Independent Test**: avec un projet Jira dont le sprint actif contient trois tickets (l'un sans
story dans l'outil, l'un importé mais pas encore rédigé, l'un rédigé), l'accueil montre les trois,
avec le nom du sprint, et l'action suivante adaptée à chacun.

**Acceptance Scenarios**:

1. **Given** un sprint actif contenant des tickets du projet, **When** l'utilisateur ouvre
   l'accueil, **Then** la rubrique « Sprint en cours » affiche le nom du sprint, sa date de fin et
   chaque ticket avec sa clé, son titre, son statut Jira et l'étape de sa story.
2. **Given** un ticket du sprint sans story dans l'outil, **When** l'utilisateur le voit dans la
   rubrique, **Then** l'action proposée est de l'importer ; **Given** une story déjà liée,
   **Then** l'action proposée est l'action suivante de la story (rédiger, relire, proposer les
   tâches…).
3. **Given** un ticket du sprint qui vient d'y être ajouté dans Jira, **When** la synchronisation
   du projet a eu lieu, **Then** il apparaît dans la rubrique ; **Given** un ticket retiré du
   sprint, **Then** il n'y apparaît plus.
4. **Given** aucun sprint actif pour le projet, **When** l'utilisateur ouvre l'accueil, **Then**
   la rubrique dit qu'aucun sprint n'est en cours, sans erreur, et le reste de l'accueil est
   inchangé.

---

### User Story 2 - Filtrer la page Stories sur le sprint en cours (Priority: P2)

Sur la page Stories, l'utilisateur coche un filtre « Sprint en cours ». L'onglet des stories ne
montre plus que les stories liées à un ticket du sprint actif, l'onglet des tickets que les tickets
du sprint actif. Chaque ligne d'un ticket ou d'une story du sprint porte une marque discrète du
sprint, même sans filtre.

**Why this priority**: l'accueil donne la vue d'ensemble ; la page Stories permet de trier, chercher
et agir sur la liste complète, en la restreignant au sprint.

**Independent Test**: sur un projet avec des tickets dans et hors du sprint actif, activer le
filtre ne laisse que ceux du sprint, dans les deux onglets ; le retirer rend la liste complète.

**Acceptance Scenarios**:

1. **Given** des stories liées à des tickets dans et hors du sprint, **When** l'utilisateur active
   le filtre « Sprint en cours », **Then** seules les stories du sprint restent affichées.
2. **Given** l'onglet des tickets, **When** le filtre est actif, **Then** seuls les tickets du
   sprint restent, et les autres filtres (label, terminés, nature…) se combinent avec lui.
3. **Given** le filtre actif, **When** l'utilisateur change d'onglet ou recharge la page,
   **Then** le filtre est conservé pendant la session de navigation, comme les autres filtres.
4. **Given** aucun sprint actif, **When** l'utilisateur regarde la page Stories, **Then** le
   filtre est indisponible et explique pourquoi.

---

### User Story 3 - Demander à l'agent où en est le sprint (Priority: P3)

L'utilisateur demande à l'agent « qu'est-ce qui reste à rédiger dans le sprint ? » ou « quelles
stories du sprint attendent une relecture ? ». L'agent lit le sprint en cours du projet et répond
avec les tickets concernés, leur étape et l'action suivante, en citant chaque ticket comme une
source.

**Why this priority**: l'agent est présent sur tous les écrans (028). Sans cette information, il ne
peut pas répondre à une question sur le sprint, alors que l'accueil la connaît.

**Independent Test**: sur un projet dont le sprint actif compte un ticket à importer et une story
pas encore rédigée, poser la question à l'agent. La réponse cite ces deux tickets, avec ce qu'il
reste à faire pour chacun.

**Acceptance Scenarios**:

1. **Given** un sprint actif lu à la dernière synchronisation, **When** l'utilisateur pose une
   question sur le sprint, **Then** l'agent lit le sprint en cours (étape visible dans la
   réponse) et cite les tickets du sprint avec leur étape et leur action suivante.
2. **Given** aucun sprint actif, un Jira sans sprints ou des sprints jamais lus, **When** la
   question porte sur le sprint, **Then** l'agent le dit en clair, sans inventer de tickets.
3. **Given** une question sans rapport avec le sprint, **When** l'agent répond, **Then** il ne lit
   pas le sprint.

---

### Edge Cases

- **Plusieurs sprints actifs** (plusieurs tableaux sur le même projet Jira) : tous sont pris en
  compte ; l'accueil regroupe les tickets par sprint, chacun avec son nom.
- **Jira sans gestion de sprints** (pas de Jira Software, ou projet sans tableau Scrum) : pas de
  rubrique d'erreur ; l'accueil et le filtre disent que le projet n'a pas de sprint.
- **Jira injoignable** : la dernière appartenance au sprint connue reste affichée, avec la date de
  la dernière synchronisation.
- **Sous-tâches** dans le sprint : elles ne sont pas listées comme des stories ; seul leur ticket
  parent compte (cohérent avec la vue Jira par tickets du premier niveau).
- **Ticket hors du périmètre** du projet (label de reconnaissance de la 024) : il n'apparaît pas,
  comme ailleurs dans l'outil.
- **Ticket terminé** dans le sprint actif : il reste listé dans la rubrique de l'accueil, marqué
  terminé, en fin de liste.
- **Projet sans Jira configuré** : la rubrique de l'accueil n'est pas affichée.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: L'outil MUST connaître, pour chaque ticket du projet, le ou les sprints auxquels il
  appartient et l'état de ces sprints (actif, futur, terminé), et les tenir à jour à chaque
  synchronisation du projet.
- **FR-002**: L'outil MUST connaître pour chaque sprint actif son nom et sa date de fin prévue.
- **FR-003**: L'accueil MUST afficher une rubrique « Sprint en cours » listant les tickets du
  premier niveau du projet planifiés dans un sprint actif, avec clé, titre, statut Jira, étape et
  action suivante de la story liée (ou « à importer » si aucune).
- **FR-004**: La rubrique MUST trier les tickets pour mettre en tête ceux qui demandent une action
  (pas de story, pas encore rédigée, à relire), et en fin ceux qui sont terminés.
- **FR-005**: La page Stories MUST offrir un filtre « Sprint en cours » dans ses deux onglets, qui
  se combine avec les filtres existants et est conservé pendant la session de navigation.
- **FR-006**: Chaque ligne de story ou de ticket appartenant à un sprint actif MUST porter une
  marque de sprint lisible par les technologies d'assistance.
- **FR-007**: En l'absence de sprint actif, de gestion de sprints ou de Jira, l'outil MUST le dire
  en clair, sans message d'erreur ni blocage du reste de l'écran.
- **FR-008**: L'agent et la passerelle MCP SHOULD pouvoir savoir si une story est dans le sprint en
  cours (même information que l'écran).
- **FR-009**: Les nouvelles parties d'écran MUST respecter les règles d'accessibilité du projet.
- **FR-010**: L'agent conversationnel MUST pouvoir lire le sprint en cours du projet à la demande :
  nom et fin de chaque sprint actif, tickets du premier niveau dans le périmètre, étape et action
  suivante de leur story, ou l'absence de sprint et sa raison. Les tickets lus deviennent des
  sources citables de la réponse. La lecture compte comme une étape de recherche, n'appelle jamais
  Jira et se fait au plus une fois par réponse.

### Key Entities

- **Sprint** : période de travail d'un tableau Jira ; nom, état (actif, futur, terminé), date de
  début et de fin prévue.
- **Appartenance d'un ticket à un sprint** : un ticket peut avoir été dans plusieurs sprints
  (reporté) ; seul l'état du sprint compte pour « sprint en cours ».

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Depuis l'ouverture de l'outil, l'utilisateur identifie les stories du sprint en cours
  qui restent à rédiger en moins de 10 secondes, sans ouvrir Jira.
- **SC-002**: Après une synchronisation, 100 % des tickets du premier niveau du sprint actif (dans le
  périmètre du projet) figurent dans la rubrique, et aucun ticket hors sprint n'y figure.
- **SC-003**: Avec le filtre actif, les deux onglets de la page Stories ne montrent que des éléments
  du sprint actif, dans 100 % des cas de test.
- **SC-004**: L'affichage de l'accueil n'est pas ralenti de manière perceptible (aucune lecture de
  Jira à l'ouverture de l'accueil : l'information vient de la dernière synchronisation).
- **SC-005**: À une question sur le sprint en cours, l'agent cite 100 % des tickets du sprint qui
  répondent à la question (jeu d'évaluation), et aucun ticket hors sprint.

## Assumptions

- Le Jira utilisé est Jira Server / Data Center avec Jira Software (sprints Scrum), comme pour les
  features précédentes ; l'information de sprint est lue avec les tickets lors de la synchronisation
  existante, sans nouvel accès ni nouveau droit.
- Le projet concerné est le projet Jira par défaut du projet courant, restreint par son label de
  reconnaissance (024) s'il est réglé.
- « Sprint en cours » désigne un sprint à l'état actif ; les sprints futurs (planifiés mais pas
  démarrés) ne sont pas concernés par cette feature.
- L'étape et l'action suivante d'une story réutilisent celles de l'accueil actuel (027).
- Le choix du filtre est gardé comme les autres filtres de la page Stories (pour la session de
  navigation).
