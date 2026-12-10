# Feature Specification: Story fonctionnelle ou technique

**Feature Branch**: `feature/033-story-technique`

**Created**: 2026-12-08

**Status**: Draft

**Input**: User description: "Nature de la story : fonctionnelle ou technique. Aujourd'hui toute spécification doit contenir au moins un use case (avec sa source et ses scénarios d'acceptation), un énoncé « En tant que… » et des scénarios : c'est trop pénible pour une story technique (ex. « Migrer la CD des modules RelaiV2 vers GitLab CI et Helm », dont l'utilisateur veut un descriptif « Réalisé / Reste à faire »). Règle voulue : une story fonctionnelle garde les règles actuelles (au moins un use case, traçabilité, scénarios). Une story technique n'est pas obligée d'avoir des use cases ni d'énoncé de story ; des cas d'acceptation restent possibles « à la limite » (facultatifs). La rédaction (génération, révision par la discussion, structuration d'un ticket importé) et la validation doivent suivre la nature de la story ; l'utilisateur doit pouvoir dire ou changer la nature d'une story."

## Contexte

Toute spécification produite par l'outil a aujourd'hui la même forme : un énoncé de story
(« En tant que…, je veux…, afin de… »), au moins un use case rattaché au besoin ou à une réponse,
et des scénarios d'acceptation rattachés aux use cases. Cette forme est vérifiée à chaque
rédaction : une sortie du modèle qui ne la respecte pas est redemandée, puis refusée.

Elle convient aux stories fonctionnelles, qui décrivent ce qu'un utilisateur peut faire. Elle ne
convient pas aux stories techniques : migration d'une chaîne de déploiement, montée de version,
étude de faisabilité, refonte interne. Leur contenu utile est un descriptif (contexte, ce qui a
été fait, ce qu'il reste à faire, contraintes, exigences techniques), pas des cas d'usage.
L'outil force aujourd'hui le modèle à inventer des use cases et des scénarios artificiels. Et
quand l'utilisateur demande de les retirer par la discussion, la révision échoue (« La
génération n'a pas produit une spécification valide »), parce que la règle « au moins un use
case » refuse chaque version proposée.

Ce chantier donne une nature à chaque story, fonctionnelle ou technique. Une story fonctionnelle
garde toutes les règles actuelles. Une story technique se rédige sans use case ni énoncé de story
obligatoires, avec des scénarios d'acceptation facultatifs.

Hors périmètre : un modèle de document propre à chaque type de story technique (étude, migration,
dette…) ; d'autres natures que fonctionnelle et technique ; la modification du questionnaire de
départ, qui reste le même pour les deux natures (voir Assumptions).

## Clarifications

_Aucune session pour l'instant._

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Rédiger une story technique sans use case (Priority: P1)

L'utilisateur travaille une story technique. Elle a été déclarée technique à sa création, ou il
vient de la passer en technique. La spécification rédigée par l'outil (première version,
structuration d'un ticket importé, nouvelle version proposée par la discussion) peut ne contenir
ni énoncé de story, ni use case, ni scénario. Elle porte son contenu dans le résumé, les détails
(par exemple des rubriques « Réalisé » et « Reste à faire ») et les exigences, surtout techniques.
Le modèle n'est plus poussé à inventer des cas d'usage, et la version n'est plus refusée faute de
use case.

**Why this priority**: c'est le blocage constaté. Sans cette règle assouplie, une story technique
ne peut pas obtenir une spécification qui lui ressemble.

**Independent Test**: sur une story technique dont la version courante contient des use cases,
demander dans la discussion « retire les use cases, les scénarios et le En tant que… ; garde
Réalisé et Reste à faire », puis proposer une nouvelle version : la version proposée n'a ni use
case, ni scénario, ni énoncé de story, et elle s'applique.

**Acceptance Scenarios**:

1. **Given** une story technique, **When** l'utilisateur demande la première version, **Then** la spécification rédigée peut ne contenir aucun use case ni énoncé de story, et elle est acceptée.
2. **Given** une story technique dont la version courante a des use cases, **When** l'utilisateur demande dans la discussion de les retirer avec les scénarios et l'énoncé de story, puis propose une nouvelle version, **Then** la version proposée en est dépourvue et peut être appliquée.
3. **Given** un ticket Jira technique importé tel quel en story technique, **When** l'utilisateur fait structurer son texte, **Then** la spécification reprend le texte du ticket sans y ajouter de use case inventé.
4. **Given** une story technique, **When** l'outil rédige une version, **Then** aucun use case ni scénario n'est ajouté d'office ; ceux que la discussion ou le besoin réclame explicitement restent possibles.

---

### User Story 2 - Dire et changer la nature d'une story (Priority: P1)

L'utilisateur voit la nature de chaque story (fonctionnelle ou technique) sur la story et dans la
liste des stories. Il la choisit à la création d'une story, à l'import d'un ticket Jira, et peut
la changer à tout moment. Le changement s'applique aux prochaines rédactions ; les versions déjà
écrites ne changent pas.

**Why this priority**: la règle de rédaction dépend de la nature. Sans moyen de la dire ou de la
corriger, la User Story 1 ne peut pas s'appliquer.

**Independent Test**: créer une story, la déclarer technique, vérifier la nature affichée ; la
repasser en fonctionnelle : la nature affichée change, et la version existante est intacte.

**Acceptance Scenarios**:

1. **Given** la création d'une nouvelle story, **When** l'utilisateur la décrit, **Then** il peut la déclarer fonctionnelle ou technique, fonctionnelle étant proposé par défaut.
2. **Given** l'import d'un ticket Jira dont le type Jira désigne une tâche technique (voir FR-004), **When** l'utilisateur l'importe, **Then** la nature proposée est technique, et il peut la corriger en un clic depuis la story juste importée.
3. **Given** une story existante, **When** l'utilisateur change sa nature, **Then** la nouvelle nature est affichée sur la story et dans la liste, et les versions déjà écrites restent telles quelles.
4. **Given** une story technique dont la dernière version n'a pas de use case, **When** l'utilisateur la repasse en fonctionnelle, **Then** il est prévenu que la prochaine version devra contenir des use cases et des scénarios, et la discussion peut les faire rédiger.
5. **Given** une story existante avant ce chantier, **When** l'utilisateur l'ouvre, **Then** elle est fonctionnelle.

---

### User Story 3 - Des cas d'acceptation facultatifs pour une story technique (Priority: P2)

Une story technique peut avoir des cas d'acceptation quand ils sont utiles (« la CD d'un module
migré se déclenche depuis GitLab CI »), sans use case auquel les rattacher. Ils suivent le même
format et le même contrôle de structure que les scénarios des stories fonctionnelles, et sont
rattachés à la spécification elle-même.

**Why this priority**: utile mais facultatif (« à la limite ») ; la User Story 1 se suffit sans.

**Independent Test**: sur une story technique, demander dans la discussion d'ajouter deux cas
d'acceptation : la version proposée les contient, sans use case, et ils sont affichés et exportés.

**Acceptance Scenarios**:

1. **Given** une story technique, **When** la discussion demande des cas d'acceptation, **Then** la nouvelle version les contient, au format « En tant que…, [Étant donné…,] Quand…, Alors… », sans use case.
2. **Given** un cas d'acceptation incomplet (acteur, action ou résultat vide), **When** l'outil le vérifie, **Then** il est redemandé au modèle et n'est jamais présenté comme valide.
3. **Given** une story technique avec cas d'acceptation, **When** l'utilisateur l'exporte en Markdown ou la publie dans Jira, **Then** les cas d'acceptation y figurent.

---

### User Story 4 - La suite de l'outil suit la nature (Priority: P2)

Tout ce qui s'appuie sur la spécification fonctionne avec une story technique sans use case :
affichage et export, publication dans Jira, proposition de tâches, séances de relecture,
conversation de l'agent, comparaison au ticket Jira.

**Why this priority**: sans cela, une story technique serait rédigée puis bloquée plus loin.

**Independent Test**: sur une story technique sans use case, afficher la version, l'exporter, la
publier dans Jira, faire proposer des tâches et préparer une séance de relecture : rien ne
réclame de use case.

**Acceptance Scenarios**:

1. **Given** une version sans use case ni énoncé de story, **When** l'utilisateur l'affiche ou l'exporte, **Then** les rubriques absentes ne laissent ni titre vide ni message d'erreur.
2. **Given** une story technique sans use case, **When** l'utilisateur demande des tâches, **Then** elles sont proposées à partir des modules touchés, des exigences et des détails.
3. **Given** une story technique sans use case, **When** l'utilisateur prépare une séance de relecture, **Then** les éléments parcourus sont ceux de la version (résumé, détails, exigences, hypothèses, cas d'acceptation s'il y en a).

---

### Edge Cases

- Une story fonctionnelle dont la discussion demande de retirer tous les use cases : la version proposée reste refusée, avec un message qui le dit et suggère de passer la story en technique, au lieu de l'erreur générique actuelle.
- Le modèle renvoie, pour une story technique, un énoncé de story à moitié rempli : il est redemandé, comme aujourd'hui ; un énoncé entièrement vide vaut absence.
- Changement de nature pendant qu'une rédaction est en cours : la rédaction en cours finit selon la nature de son lancement ; la suivante suit la nouvelle nature.
- Story technique dont une version ancienne a des use cases : ils restent affichés dans cette version ; la révision peut les garder, les modifier ou les retirer.
- Story liée à un ticket Jira dont le type change après l'import : la nature de la story ne change pas d'elle-même.
- Agents de code (MCP) : la nature de la story leur est donnée avec la story, sans autre changement de comportement.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Chaque story DOIT avoir une nature, fonctionnelle ou technique. Les stories existantes avant ce chantier DOIVENT être fonctionnelles.
- **FR-002**: L'utilisateur DOIT pouvoir choisir la nature à la création d'une story (fonctionnelle par défaut) et à l'import d'un ticket Jira, et la changer à tout moment depuis la story.
- **FR-003**: La nature DOIT être visible sur la story, dans la liste des stories et sur l'accueil.
- **FR-004**: À l'import d'un ticket Jira, la nature proposée DOIT être technique quand le type du ticket figure dans une liste de types techniques réglable par projet ; fonctionnelle sinon. L'utilisateur garde le dernier mot.
- **FR-005**: Pour une story fonctionnelle, les règles actuelles DOIVENT s'appliquer sans changement : au moins un use case, chacun rattaché à sa source, scénarios rattachés à un use case, énoncé de story.
- **FR-006**: Pour une story technique, une version DOIT être acceptée sans use case, sans scénario et sans énoncé de story. Les use cases présents restent soumis aux règles de traçabilité actuelles.
- **FR-007**: Pour une story technique, des cas d'acceptation facultatifs DOIVENT être possibles sans use case. Ils suivent le format « En tant que <acteur>, [Étant donné <contexte>,] Quand <action>, Alors <résultat> » et le même contrôle de structure que les scénarios.
- **FR-008**: Les consignes données au modèle pour rédiger (première version, structuration d'un ticket importé, révision par la discussion, résolution de conflit) DOIVENT suivre la nature de la story. Pour une story technique, elles NE DOIVENT PAS demander de use case ni d'énoncé de story, et DOIVENT orienter vers un descriptif (contexte, réalisé, reste à faire, exigences techniques) appuyé sur les sources.
- **FR-009**: Les autres règles restent communes aux deux natures : aucun comportement inventé, hypothèses marquées comme telles, exigences fonctionnelles et techniques distinguées, sources citées, écarts aux ADR et entre sources relevés.
- **FR-010**: Un changement de nature NE DOIT PAS modifier les versions déjà écrites. Il s'applique à la prochaine rédaction.
- **FR-011**: Quand une story technique sans use case repasse en fonctionnelle, l'utilisateur DOIT être prévenu que la prochaine version devra contenir des use cases.
- **FR-012**: Quand la révision d'une story fonctionnelle est refusée faute de use case, le message DOIT le dire et suggérer de passer la story en technique.
- **FR-013**: L'affichage, l'export Markdown, la publication dans Jira, la proposition de tâches, les séances de relecture, la comparaison au ticket Jira et la conversation de l'agent DOIVENT fonctionner avec une version sans use case, sans scénario et sans énoncé de story.
- **FR-014**: La nature de la story DOIT être transmise à l'agent de conversation et aux agents de code (MCP) avec la story.
- **FR-015**: Quand une rédaction échoue à la validation, les raisons du refus DOIVENT être écrites au journal, sans contenu du besoin ni de la spécification.

### Key Entities

- **Nature de la story**: fonctionnelle ou technique ; portée par la story ; choisie à la création ou à l'import, modifiable ; détermine les règles de rédaction et de validation des prochaines versions.
- **Types Jira techniques**: liste, réglable par projet, des types de ticket Jira (par exemple « Tâche technique », « Spike ») pour lesquels l'import propose la nature technique.
- **Cas d'acceptation d'une story technique**: scénario au format habituel, rattaché à la spécification plutôt qu'à un use case ; facultatif.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Sur une story technique, la demande « retirer les use cases, les scénarios et le En tant que… » aboutit à une version applicable dans 100 % des essais de l'évaluation, au lieu d'échouer.
- **SC-002**: Une story technique rédigée de zéro ne contient aucun use case inventé : aucun use case dans les cas techniques du jeu d'évaluation dont le besoin n'en décrit pas.
- **SC-003**: Les scores de l'évaluation sur les cas fonctionnels ne reculent pas : mêmes seuils de traçabilité et de structure des scénarios qu'avant le chantier.
- **SC-004**: L'utilisateur voit et change la nature d'une story en un clic depuis la story, et la voit dans la liste sans l'ouvrir.
- **SC-005**: Aucune étape de l'outil (affichage, export, publication, tâches, séance, agent) n'échoue ni n'affiche de rubrique vide sur une story technique sans use case.

## Assumptions

- Le questionnaire de départ reste le même pour les deux natures. Ses réponses servent la rédaction, quelle que soit la nature.
- La nature est une propriété de la story, pas de la version : toutes les versions d'une story sont rédigées selon sa nature du moment.
- Une story technique peut garder des use cases si le besoin ou la discussion les réclame. Ils restent alors soumis aux règles de traçabilité actuelles.
- La liste des types Jira techniques est vide par défaut. Sans réglage, l'import propose toujours fonctionnelle.
- **Amendement de la constitution requis** : le principe II impose que chaque scénario soit rattaché à un use case. Ce chantier propose un amendement (MINOR) : pour une story technique, un cas d'acceptation est rattaché à la spécification, et les use cases ne sont pas obligatoires. Il sera soumis au mainteneur avec le plan, avant l'implémentation.
- Le correctif « une story entièrement vide est lue comme absente » (branche `fix/story-cloture-depuis-a-faire`) est un prérequis. Il sera fusionné avant ou repris dans ce chantier.
- L'évaluation LLM gagne des cas de stories techniques. Elle est relancée avec l'accord du mainteneur, puisqu'elle consomme des crédits Copilot.
