# Feature Specification: Surveillance des tickets en travail et conflit montré par le diff Jira

**Feature Branch**: `feature/038-surveillance-tickets`

**Created**: 2026-12-18

**Status**: Draft

**Input**: User description: "Surveillance des tickets Jira en travail et conflit montré par le diff
Jira (chantier 3 de la refonte du lien Jira). Retours utilisateur : « quand on travaille sur un
ticket provenant de jira, ou étant présent dans jira, il faut le surveiller plus souvent (synchro) et
détecter une modification avec une alerte en cas de désynchro afin de ne pas travailler (rédiger ou
implémenter) sur un ticket qui change » ; « en cas de désynchro, la fusion par IA est coûteuse et
opaque ; je veux voir le diff entre l'ancien et le nouveau texte Jira »."

## Contexte

Une story liée à un ticket Jira peut changer dans Jira pendant qu'on la rédige dans spec-writer, ou
pendant qu'un agent de code l'implémente. Aujourd'hui :

- la synchronisation de la connaissance relit les tickets à son rythme (plusieurs minutes à plusieurs
  heures selon le réglage de la source) et ne touche jamais l'état du lien ;
- une story rédigée ne découvre le changement qu'au prochain envoi vers Jira, sous forme de conflit ;
- une story importée telle quelle le signale, mais seulement d'après l'index, donc tard ;
- un agent qui implémente n'est jamais prévenu ;
- le conflit présente les deux textes côte à côte et propose une fusion par l'IA, coûteuse, opaque et
  susceptible de mal interpréter la mise en forme de Jira.

Cette feature est le troisième et dernier chantier de la refonte du lien Jira. Elle s'appuie sur la
033 (statut d'une story liée = statut de son ticket) et la 034 (tickets servis aux agents par leur
clé, import implicite à la première écriture).

## Clarifications

### Session 2026-12-18

- Q : Qu'est-ce qu'un « changement » d'un ticket ? → R : Son titre ou sa description. Un changement
  de statut suit déjà la 033 ; un commentaire, un label ou une affectation ne déclenchent pas
  d'alerte.
- Q : Que devient la fusion par l'IA ? → R : Retirée. Le conflit montre le diff du texte Jira depuis
  le dernier échange ; l'utilisateur choisit d'écraser Jira, de reprendre la version Jira, ou
  d'intégrer lui-même les changements.
- Q : Un changement « vu » suffit-il ? → R : Non : tant que l'utilisateur n'a ni repris le texte Jira
  ni dit qu'il intègre lui-même les changements, l'alerte reste et la génération d'une version
  demande confirmation.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Être alerté quand le ticket d'une story en travail change dans Jira (Priority: P1)

Une analyste rédige la story « Relances des devis » liée au ticket AGD-42. Pendant ce temps, le
product owner complète la description du ticket dans Jira. En moins de trois minutes, l'analyste
reçoit une notification du navigateur « AGD-42 a changé dans Jira » ; la page de la story affiche un
bandeau « Le ticket a changé dans Jira » avec ce qui a été ajouté et retiré dans le texte du ticket
depuis le dernier échange. L'accueil montre la story à l'étape « Ticket modifié dans Jira ».

**Why this priority**: c'est le cœur du retour utilisateur : ne pas travailler sur un ticket qui
change sans le savoir.

**Independent Test**: une story liée, en cours de rédaction ; le texte du ticket change dans Jira ;
moins de trois minutes plus tard, le bandeau et le diff apparaissent sur la page de la story, sans
synchronisation manuelle.

**Acceptance Scenarios**:

1. **Given** une story liée en travail, **When** la description de son ticket change dans Jira,
   **Then** au plus tard au cycle de surveillance suivant le lien passe à « modifié dans Jira », une
   notification du navigateur est émise (si les notifications sont permises) et la page de la story
   montre le bandeau avec le diff du texte Jira (ancien → nouveau).
2. **Given** le ticket n'a changé que de statut ou a reçu un commentaire, **When** la surveillance le
   relit, **Then** aucune alerte n'est émise.
3. **Given** une story liée qui n'est pas en travail (implémentée, ou sans activité depuis plus de
   24 heures), **When** son ticket change, **Then** la surveillance rapprochée ne la relit pas ; la
   synchronisation habituelle et l'ouverture de sa page la détectent.
4. **Given** la page d'une story liée est ouverte, **When** elle se charge, **Then** son ticket est
   relu tout de suite et un changement s'affiche sans attendre le cycle.
5. **Given** un lien créé avant cette feature (sans texte de référence), **When** son ticket a changé
   depuis le dernier échange connu, **Then** l'alerte s'affiche avec le texte Jira actuel entier et la
   mention que l'ancien texte n'est pas connu.

---

### User Story 2 - Reprendre ou intégrer les changements, et rédiger en connaissance de cause (Priority: P1)

Devant le bandeau, l'analyste choisit : « Reprendre le texte du ticket » (story pas encore rédigée)
ou « Reprendre la version Jira » (story rédigée), ou « Je les intègre moi-même ». Tant qu'elle n'a pas
choisi, générer une nouvelle version lui demande une confirmation qui rappelle que le ticket a changé.

**Why this priority**: l'alerte n'a de valeur que si l'on peut en sortir proprement, et si l'on ne
rédige pas par mégarde sur un texte dépassé.

**Independent Test**: après une alerte, « Je les intègre moi-même » retire le bandeau et la
confirmation ; un nouveau changement dans Jira les fait revenir, avec le diff depuis ce nouveau
point de départ.

**Acceptance Scenarios**:

1. **Given** une alerte sur une story pas encore rédigée, **When** l'utilisateur choisit « Reprendre
   le texte du ticket », **Then** le texte importé est remplacé par celui de Jira et l'alerte disparaît.
2. **Given** une alerte sur une story rédigée, **When** l'utilisateur choisit « Reprendre la version
   Jira », **Then** une nouvelle version est produite depuis le texte Jira (comme aujourd'hui) et le
   lien redevient à jour.
3. **Given** une alerte, **When** l'utilisateur choisit « Je les intègre moi-même », **Then** le texte
   Jira actuel devient la nouvelle référence, rien n'est écrit ni dans la story ni dans Jira, et
   l'alerte disparaît ; si la story a des modifications locales non envoyées, elle reste « à
   envoyer ».
4. **Given** une alerte non traitée, **When** l'utilisateur lance la génération d'une version,
   **Then** une confirmation « Le ticket AGD-42 a changé dans Jira » propose « Voir les changements »,
   « Générer quand même » et « Annuler ».

---

### User Story 3 - Un agent qui implémente est prévenu et doit relire (Priority: P2)

Un agent de code a lu la feature AGD-42 puis implémente ses tâches. Le ticket change dans Jira. À
son prochain appel (`next_task`, `start_task`, `complete_task`, `get_feature`), la réponse dit que le
ticket a changé et donne le diff du texte depuis sa dernière lecture. `start_task` et `complete_task`
sont refusés (« TICKET_CHANGED ») tant que l'agent n'a pas relu la feature par `get_feature`.

**Why this priority**: un agent qui implémente un texte périmé produit du code faux ; c'est le second
volet du retour (« ne pas implémenter sur un ticket qui change »).

**Independent Test**: un agent lit une feature, le ticket change dans Jira, `start_task` répond
`TICKET_CHANGED` avec le diff ; après `get_feature`, `start_task` réussit.

**Acceptance Scenarios**:

1. **Given** une connexion d'agent qui a lu la feature, **When** le ticket change dans Jira puis
   l'agent appelle `start_task` ou `complete_task`, **Then** l'appel est refusé avec `TICKET_CHANGED`,
   un message qui demande de relire la feature, et le diff depuis la lecture de cette connexion.
2. **Given** ce refus, **When** l'agent appelle `get_feature`, **Then** il reçoit le texte à jour,
   `ticketChanged` vrai et le diff ; ses appels suivants ne sont plus refusés pour ce changement.
3. **Given** une connexion qui n'a jamais lu la feature, **When** elle appelle `start_task`, **Then**
   l'appel n'est pas refusé, mais la réponse signale le changement si le ticket est « modifié dans
   Jira ».
4. **Given** une autre connexion qui a relu la feature, **When** la première connexion appelle
   `start_task`, **Then** la première est quand même refusée : chaque connexion relit pour elle-même.
5. **Given** un ticket lu par un agent sans être importé (034), **When** il change dans Jira avant la
   première écriture de l'agent, **Then** cette écriture est refusée avec `TICKET_CHANGED` après
   l'import, comme pour une story.

---

### User Story 4 - Le conflit à l'envoi montre le diff Jira, sans fusion par l'IA (Priority: P2)

L'analyste envoie une nouvelle version vers Jira alors que le ticket a changé. La boîte de conflit
montre ce qui a changé **dans Jira** depuis le dernier échange (diff ligne à ligne), sa version en
regard, et propose « Écraser avec ma version », « Reprendre la version Jira » ou « Je les intègre
moi-même ». « Fusionner avec l'IA » n'existe plus.

**Why this priority**: c'est le second retour utilisateur ; il dépend du texte de référence posé par
la US1.

**Independent Test**: provoquer un conflit à l'envoi ; la boîte montre le diff Jira et trois choix,
pas de fusion par l'IA.

**Acceptance Scenarios**:

1. **Given** un ticket modifié dans Jira et une version locale à envoyer, **When** l'utilisateur
   envoie, **Then** la boîte de conflit montre le diff du texte Jira (référence → actuel).
2. **Given** la boîte de conflit, **When** l'utilisateur choisit « Je les intègre moi-même », **Then**
   rien n'est envoyé, la référence avance au texte Jira actuel, et un envoi ultérieur n'est plus en
   conflit pour ce changement.
3. **Given** un appel de l'API qui demande encore une fusion par l'IA, **When** il arrive, **Then** il
   est refusé avec un message qui liste les choix possibles.

### Edge Cases

- Jira injoignable pendant la surveillance : le cycle saute ce ticket, sans alerte ni changement
  d'état ; le cycle suivant réessaie.
- Ticket supprimé ou devenu illisible : traité par le mécanisme existant (lien perdu), pas par une
  alerte de changement.
- Plusieurs changements successifs avant traitement : le diff montre l'écart entre la référence et le
  texte actuel, pas une suite de diffs.
- Le changement est annulé dans Jira (texte revenu à la référence) : l'alerte disparaît au cycle
  suivant.
- Changement local et changement Jira en même temps : la story est en conflit dès la surveillance,
  avant même l'envoi ; l'étape de l'accueil le dit.
- Beaucoup de tickets en travail : au plus 200 relus par cycle, les plus récemment actifs d'abord.
- Deux onglets ouverts : une seule notification (comme les notifications de la 017).
- Texte très long : le diff porte sur le texte complet (jusqu'à 100 000 caractères) ; la page le
  montre replié au-delà de quelques dizaines de lignes.

## Requirements *(mandatory)*

### Functional Requirements

**Surveillance**

- **FR-001** : Les tickets liés **en travail** sont relus dans Jira à un rythme rapproché (toutes les
  2 minutes par défaut, réglable), indépendamment de la synchronisation de la connaissance.
- **FR-002** : Un ticket lié est en travail quand sa story n'est pas implémentée **et** au moins une de
  ces conditions est vraie : la story a été modifiée dans les dernières 24 heures (questionnaire,
  génération, proposition, discussion, statut) ; elle est « En cours » ; une de ses tâches est tenue
  par un agent ; un agent l'a lue dans la dernière heure.
- **FR-003** : L'ouverture de la page d'une story liée relit son ticket immédiatement.
- **FR-004** : Un ticket a changé quand son titre ou sa description diffèrent de la référence du lien ;
  la date de modification de Jira sert à ne relire en détail que les tickets touchés.
- **FR-005** : Un ticket changé met son lien à l'état « modifié dans Jira » ; avec des modifications
  locales non envoyées, le lien est « en conflit ». Un ticket revenu à la référence efface l'état.
- **FR-006** : Le texte de référence d'un lien est le texte du ticket (converti pour l'affichage) au
  dernier échange : création du ticket, envoi d'une version, import, reprise du texte ou de la version
  Jira, « Je les intègre moi-même ».

**Alerte dans l'outil**

- **FR-007** : Chaque nouveau changement émet un événement vers l'interface ; une notification du
  navigateur « KEY a changé dans Jira » est montrée si l'utilisateur les a permises, une seule fois
  quel que soit le nombre d'onglets, et peut être coupée dans les réglages des notifications.
- **FR-008** : La page d'une story au lien « modifié dans Jira » ou « en conflit » montre un bandeau
  avec le diff du texte Jira (référence → actuel) et les actions de la US2.
- **FR-009** : L'accueil et la liste des stories montrent l'étape « Ticket modifié dans Jira » et
  l'action « Voir les changements ».
- **FR-010** : « Je les intègre moi-même » avance la référence au texte Jira actuel sans rien écrire
  ailleurs ; « Reprendre le texte du ticket » et « Reprendre la version Jira » gardent leur
  comportement et avancent aussi la référence.
- **FR-011** : Générer une version d'une story au lien « modifié dans Jira » demande une confirmation
  côté interface ; le serveur ne bloque pas la génération.

**Agents**

- **FR-012** : Chaque lecture d'une feature par `get_feature` est retenue par connexion d'agent : la
  clé du ticket, sa date de modification Jira et le texte lu.
- **FR-013** : `get_feature`, `next_task`, `start_task` et `complete_task` portent `ticketChanged` et,
  s'il est vrai, `jiraDiff` : le diff du texte du ticket depuis la dernière lecture de cette connexion
  (ou depuis la référence du lien si la connexion ne l'a jamais lue).
- **FR-014** : `start_task` et `complete_task` sont refusés avec `TICKET_CHANGED` quand la connexion a
  lu la feature et que le ticket a changé dans Jira depuis cette lecture ; `get_feature` lève ce
  refus pour la connexion.
- **FR-015** : Les descriptions des outils MCP expliquent cette règle.

**Conflit à l'envoi**

- **FR-016** : La réponse de conflit à l'envoi porte le diff du texte Jira (référence → actuel), en plus
  des deux textes.
- **FR-017** : La boîte de conflit montre ce diff et propose « Écraser avec ma version », « Reprendre la
  version Jira » et « Je les intègre moi-même ».
- **FR-018** : La fusion d'un conflit par l'IA est retirée de l'interface, de l'API et des consignes du
  modèle.

### Key Entities

- **Lien Jira** : gagne un texte de référence, l'état « modifié dans Jira », le texte Jira actuel et la
  date de détection du changement.
- **Lecture d'une feature par une connexion d'agent** : connexion, clé du ticket, date de modification
  Jira lue, texte lu, date de lecture.
- **Événement « ticket modifié »** : projet, story, clé, titre, date.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001** : Un changement du texte d'un ticket en travail est signalé sur la page de sa story en
  moins de 3 minutes, sans action de l'utilisateur.
- **SC-002** : 100 % des appels `start_task` et `complete_task` d'une connexion qui a lu une feature
  avant un changement de son ticket sont refusés jusqu'à sa relecture.
- **SC-003** : Le conflit à l'envoi se règle sans appel au modèle dans deux des trois choix, et aucun
  choix ne fusionne par l'IA.
- **SC-004** : Un cycle de surveillance de 200 tickets en travail se fait en au plus 4 lectures
  groupées de Jira, plus une lecture par ticket effectivement modifié.
- **SC-005** : Aucune alerte pour un changement de statut, de commentaire ou de label seul.

## Assumptions

- Le rythme est un réglage de l'application (pas par projet) ; 2 minutes par défaut.
- « Modifiée dans les dernières 24 heures » s'appuie sur la date de dernière activité de la story déjà
  tenue (027) ; l'ouverture d'une page relit le ticket à la demande (FR-003).
- La surveillance ne porte que sur les tickets liés à une story ; un ticket lu par un agent sans import
  (034) est couvert par la règle des lectures par connexion à sa première écriture (US3, scénario 5).
- « Reprendre la version Jira » d'une story rédigée reste une structuration par le modèle (consentement
  Copilot), clairement dite comme telle dans la boîte.
- Les notifications de changement de ticket suivent la permission du navigateur et un réglage propre,
  activé par défaut.
- Aucune consigne LLM n'est ajoutée ; la consigne de fusion est supprimée. L'évaluation n'est pas
  requise (aucune consigne restante modifiée).
