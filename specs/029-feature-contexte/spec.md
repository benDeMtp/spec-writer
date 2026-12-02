# Feature Specification: La feature comme contexte

**Feature Branch**: `feature/032-feature-contexte`

**Created**: 2026-12-02

**Status**: Draft

**Input**: User description: "La feature comme contexte (chantier 4 de la refonte UX) : quand on travaille une story, l'outil retrouve sa feature (story → Epic parent, même dans un autre projet Jira → page Confluence de la feature) et la transmet d'office à l'agent et aux opérations qui rédigent, avec sa source et sa fiabilité ; l'utilisateur voit quelle feature est prise en compte et peut la corriger ou l'écarter. La feature est un contexte, pas un niveau de navigation."

## Contexte

Dans l'organisation de l'utilisateur, une story vit dans le projet Jira de l'équipe, et son
ticket est rattaché par son lien d'Epic (« Epic Link ») à un Epic rangé dans un autre projet Jira,
celui des features. Ce lien est fiable : il pointe sur le bon Epic. Cet Epic pointe
vers une page Confluence qui décrit la feature métier : c'est le texte de référence dont la story
n'est qu'un morceau.

Aujourd'hui, l'outil ne connaît cette page que si la recherche dans la connaissance du projet tombe
dessus, et seulement si elle est sous une racine Confluence indexée. L'agent (028) voit la story ou
la version affichée, jamais la feature dont elle découle. Pour que les questions, la spécification
ou les réponses de l'agent tiennent compte de la feature, l'utilisateur doit la retrouver lui-même
et la redonner à la main (@-mention, copier-coller).

Ce chantier fait de la feature un contexte donné d'office : l'outil la retrouve à partir de la
story, la montre, et la transmet à tout ce qui travaille sur la story. La feature n'est pas un
nouvel écran ni un niveau de navigation (décision de la refonte : option A).

Hors périmètre : corriger la page de la feature dans Confluence à partir des écarts relevés
(chantier 5) ; créer une feature à partir des documents de référence (chantier 6) ; un écran ou une
liste « features » ; l'indexation complète du projet Jira des features.

## Clarifications

### Session 2026-12-02

- Q: Comment le ticket est-il rattaché à son Epic ? → A: par le lien d'Epic de Jira (« Epic Link »), qui pointe bien sur le bon Epic ; c'est la définition de la feature qui vit dans Confluence, l'Epic n'en est que le relais.
- Q: Quelle page retenir quand l'Epic pointe vers plusieurs pages Confluence ? → A: aucune tant que l'utilisateur n'a pas choisi ; les pages trouvées lui sont proposées (C).
- Q: Fiabilité de la page de feature ? → A: un réglage par projet, « Référence » par défaut (C).
- Q: Les agents de code (MCP) reçoivent-ils la feature ? → A: non, ce chantier ne concerne que spec-writer (A).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - La feature retrouvée et montrée sur la story (Priority: P1)

L'utilisateur ouvre une story liée à un ticket Jira. Sans rien faire, il voit sur la story la
feature dont elle découle : le titre de la page Confluence, l'Epic par lequel elle a été trouvée
(clé et titre, même s'il est dans un autre projet Jira), et un lien pour ouvrir la page dans
Confluence. Quand la feature ne peut pas être retrouvée, il voit pourquoi en une phrase (pas
d'Epic, Epic sans page, Confluence non configuré…).

**Why this priority**: c'est la base de tout le reste : sans feature retrouvée et vérifiable par
l'utilisateur, rien ne peut être transmis en confiance.

**Independent Test**: lier une story à un ticket dont l'Epic, dans un autre projet Jira,
porte un lien vers une page Confluence ; ouvrir la story : la feature s'affiche avec son Epic et
son lien.

**Acceptance Scenarios**:

1. **Given** une story liée à un ticket dont l'Epic (autre projet Jira) a un lien vers une page Confluence, **When** l'utilisateur ouvre la story, **Then** il voit le titre de la page, la clé et le titre de l'Epic, et un lien vers la page.
2. **Given** un ticket sans lien d'Epic, **When** l'utilisateur ouvre la story, **Then** il lit « Pas de feature : le ticket n'a pas d'Epic » et peut en choisir une lui-même.
3. **Given** un Epic sans lien vers une page Confluence, **When** l'utilisateur ouvre la story, **Then** il lit que l'Epic ne pointe vers aucune page, avec un lien vers l'Epic, et peut choisir une page.
4. **Given** une page de feature hors des racines Confluence indexées du projet, **When** la feature est retrouvée, **Then** elle est montrée et utilisée comme les autres, sans avoir à ajouter de racine.
5. **Given** une story sans ticket Jira (née dans spec-writer), **When** l'utilisateur l'ouvre, **Then** il peut lui attribuer une page de feature à la main.

---

### User Story 2 - La feature donnée d'office à l'agent et à la rédaction (Priority: P1)

Quand l'utilisateur travaille une story (questions, rédaction de la spécification, révision,
conversation de la story dans le panneau de l'agent), la page de la feature est transmise d'office
au modèle, en place réservée, avec sa source et sa fiabilité. La ligne « L'agent voit » du panneau
la mentionne. Les réponses et les spécifications citent la feature quand elles s'en servent.

**Why this priority**: c'est la valeur attendue : ne plus redonner la feature à la main, et des
questions et spécifications cohérentes avec elle.

**Independent Test**: sur une story dont la feature est retrouvée, poser à l'agent une question
dont la réponse n'est que dans la page de la feature : la réponse la cite ; générer la
spécification : la page figure dans les sources transmises.

**Acceptance Scenarios**:

1. **Given** une story avec une feature, **When** l'utilisateur ouvre le panneau de l'agent sur la story ou l'une de ses versions, **Then** la ligne « L'agent voit » indique la story (ou la version) et la feature.
2. **Given** une story avec une feature, **When** l'utilisateur pose une question dans la conversation de la story, **Then** la page de la feature est transmise à l'agent avec sa source et sa fiabilité, et l'agent peut la citer.
3. **Given** une story avec une feature, **When** l'outil propose des questions, rédige la spécification ou propose une révision, **Then** la page de la feature fait partie des sources transmises, même si le budget de contexte est serré.
4. **Given** une page de feature trop longue pour sa place, **When** elle est transmise, **Then** ce sont les sections les plus utiles qui sont transmises, la page est signalée comme coupée, et le reste peut être exploré comme un document trop long (025).
5. **Given** l'utilisateur a retiré le contexte de l'écran dans le panneau (028), **When** il pose une question, **Then** la feature n'est pas transmise non plus.

---

### User Story 3 - Corriger ou écarter la feature (Priority: P2)

La feature retrouvée n'est pas toujours la bonne : l'Epic pointe vers plusieurs pages, vers une
page obsolète, ou la story a été rangée sous le mauvais Epic. L'utilisateur peut choisir une autre
page de feature pour la story, ou écarter la feature pour qu'elle ne soit plus transmise. Son choix
est gardé et l'emporte sur ce que l'outil retrouve ensuite ; il peut revenir à la feature retrouvée
automatiquement.

**Why this priority**: sans correction possible, une feature mal retrouvée pollue toutes les
rédactions de la story ; mais le cas nominal (P1) apporte déjà la valeur.

**Independent Test**: sur une story avec une feature retrouvée, choisir une autre page : c'est elle
qui est montrée et transmise ; l'écarter : plus rien n'est transmis ; revenir à l'automatique : la
feature retrouvée revient.

**Acceptance Scenarios**:

1. **Given** un Epic qui pointe vers plusieurs pages Confluence, **When** l'outil retrouve la feature, **Then** il n'en retient aucune d'office : la story affiche « Plusieurs pages possibles » et les propose, une seule action suffit pour en choisir une.
2. **Given** une feature retrouvée, **When** l'utilisateur choisit une autre page (par son adresse ou parmi les pages connues du projet), **Then** cette page devient la feature de la story, marquée « choisie », et elle est transmise à la place.
3. **Given** une feature, **When** l'utilisateur l'écarte, **Then** la story affiche « Feature écartée », rien n'est transmis, et le choix survit au rechargement et à la resynchronisation Jira.
4. **Given** une feature choisie ou écartée, **When** l'utilisateur revient à l'automatique, **Then** la feature retrouvée à partir de l'Epic est de nouveau utilisée.

---

### User Story 4 - La feature tenue à jour (Priority: P2)

La page de la feature évolue dans Confluence, et une story peut changer d'Epic. L'outil transmet
toujours la version actuelle de la page et suit le changement d'Epic, sans que l'utilisateur ait à
le demander, et lui dit quand la feature a changé.

**Why this priority**: une feature périmée donnée d'office est pire que pas de feature ; mais la
mise à jour peut suivre la première livraison.

**Independent Test**: modifier la page de la feature dans Confluence, puis poser une question sur
la story : c'est le nouveau texte qui est transmis ; changer l'Epic du ticket : la story montre la
nouvelle feature.

**Acceptance Scenarios**:

1. **Given** une page de feature modifiée dans Confluence, **When** elle est transmise ensuite, **Then** c'est sa version actuelle, et la story indique la date de la dernière modification lue.
2. **Given** un ticket rattaché à un autre Epic, **When** la story est rouverte ou le ticket resynchronisé, **Then** la feature automatique suit le nouvel Epic, sauf si l'utilisateur a choisi ou écarté la feature.
3. **Given** une page de feature supprimée ou devenue inaccessible, **When** l'outil essaie de la lire, **Then** la story le signale, rien de périmé n'est transmis, et l'utilisateur peut choisir une autre page.
4. **Given** Jira ou Confluence injoignable, **When** l'utilisateur travaille la story, **Then** la dernière version lue de la feature est utilisée et signalée comme non vérifiée, sans bloquer le travail.

---

### Edge Cases

- L'Epic est dans un projet Jira que l'utilisateur ne peut pas lire : la feature n'est pas retrouvée, la raison est dite, le choix manuel reste possible.
- Le ticket de la story est une sous-tâche : l'outil remonte à son parent, puis au lien d'Epic de celui-ci (au plus deux niveaux).
- Le lien de l'Epic pointe vers un autre serveur Confluence que celui configuré : la page n'est pas lue, l'utilisateur en est informé et peut choisir une page du serveur configuré.
- La page est protégée et l'utilisateur n'y a pas accès : traité comme une page inaccessible.
- Deux stories du même Epic : chacune a sa feature ; la page n'est lue qu'une fois tant qu'elle n'a pas changé.
- La page de feature est aussi sous une racine indexée : elle n'est pas transmise deux fois (la place réservée l'emporte, la recherche ne la redonne pas).
- La story est hors du périmètre Jira du projet (024) : la feature est montrée et transmise à la rédaction, mais l'Epic et son projet n'entrent pas dans le périmètre des agents de code.
- Le ticket est importé tel quel et pas encore rédigé (026) : la feature est retrouvée de la même manière et sert dès les premières questions.

## Requirements *(mandatory)*

### Functional Requirements

**Retrouver la feature**

- **FR-001**: Pour une story liée à un ticket Jira, le système DOIT retrouver l'Epic du ticket par son lien d'Epic (« Epic Link » de Jira), ou à défaut par son parent quand celui-ci est un Epic, y compris quand l'Epic est dans un autre projet Jira, en le lisant seul, sans indexer ce projet.
- **FR-002**: Quand le ticket de la story est une sous-tâche, le système DOIT remonter à son ticket parent pour en lire le lien d'Epic (au plus deux niveaux).
- **FR-003**: Le système DOIT chercher la page de la feature dans les liens de l'Epic vers Confluence (liens distants de l'Epic), puis, à défaut, dans les adresses Confluence citées par la description de l'Epic, en ne retenant que les pages du serveur Confluence configuré.
- **FR-004**: Quand plusieurs pages sont trouvées, le système NE DOIT en retenir aucune d'office : il DOIT les proposer à l'utilisateur, ne rien transmettre tant qu'il n'a pas choisi, et garder son choix.
- **FR-005**: Le système DOIT lire la page de la feature même si elle n'est sous aucune racine Confluence indexée du projet.
- **FR-006**: Quand la feature ne peut pas être retrouvée, le système DOIT en donner la raison parmi : pas de ticket Jira, pas d'Epic, plusieurs pages possibles, Epic illisible, Epic sans page, page sur un autre serveur, page inaccessible, Confluence non configuré.

**Montrer, corriger, écarter**

- **FR-007**: La page d'une story DOIT montrer sa feature : titre de la page, lien vers la page, Epic d'origine (clé, titre, lien) ou mention « choisie », date de la dernière version lue.
- **FR-008**: L'utilisateur DOIT pouvoir choisir la page de feature d'une story, par son adresse Confluence ou parmi les pages Confluence connues du projet, y compris pour une story sans ticket Jira.
- **FR-009**: L'utilisateur DOIT pouvoir écarter la feature d'une story, puis revenir à la feature retrouvée automatiquement.
- **FR-010**: Un choix ou un écart de l'utilisateur DOIT être gardé avec la story et l'emporter sur la feature retrouvée automatiquement, y compris après une resynchronisation Jira ou un changement d'Epic.
- **FR-011**: La ligne « L'agent voit » du panneau de l'agent DOIT mentionner la feature transmise quand l'écran montre une story ou l'une de ses versions.

**Transmettre**

- **FR-012**: Le système DOIT transmettre la page de la feature, d'office, à la conversation de la story (et à toute question posée depuis un écran de la story) et aux opérations qui rédigent pour la story : questions, spécification, révision et proposition de nouvelle version.
- **FR-013**: La feature DOIT être transmise en place réservée, avant les autres documents, et ne DOIT PAS être évincée par les résultats de recherche quand le budget de contexte est serré.
- **FR-014**: La feature DOIT être transmise avec sa source (titre, adresse, date de version) et sa fiabilité. La fiabilité des pages de feature DOIT être réglable par projet, avec les niveaux existants (Référence, Interprétation, À confirmer), « Référence » par défaut ; elle s'applique à la feature quelle que soit la racine Confluence qui contient la page.
- **FR-015**: Une page trop longue pour sa place DOIT être coupée aux sections les plus utiles à la story, signalée comme coupée, et son reste DOIT pouvoir être exploré comme les autres documents trop longs.
- **FR-016**: La feature ne DOIT PAS être transmise deux fois dans une même demande (place réservée et résultats de recherche).
- **FR-017**: Quand l'utilisateur retire le contexte de l'écran dans le panneau de l'agent, la feature NE DOIT PAS être transmise à la question.

**Tenir à jour**

- **FR-018**: Le système DOIT transmettre la version actuelle de la page : la version lue est revérifiée avant usage, et le texte relu quand la page a changé.
- **FR-019**: Le système DOIT suivre un changement d'Epic du ticket à la resynchronisation ou à la réouverture de la story, sauf choix ou écart de l'utilisateur.
- **FR-020**: Quand Jira ou Confluence est injoignable, le système DOIT utiliser la dernière version lue, la signaler comme non vérifiée, et ne DOIT PAS bloquer le travail sur la story.
- **FR-021**: Quand la page est supprimée ou devenue inaccessible, le système DOIT cesser de la transmettre et le signaler sur la story.

**Périmètre**

- **FR-022**: Lire l'Epic d'un autre projet Jira NE DOIT PAS élargir le périmètre Jira du projet (024) : ni l'Epic ni son projet ne deviennent visibles des agents de code, ni n'entrent dans l'index ou la vue Jira du projet.
- **FR-023**: Les réponses de la passerelle des agents de code (MCP) NE DOIVENT PAS changer : la feature n'y est pas exposée dans ce chantier.

### Key Entities

- **Feature d'une story**: la page Confluence qui décrit la feature métier dont découle la story. Attributs : page (identifiant, titre, adresse), origine (retrouvée par un Epic, choisie, écartée), Epic d'origine (clé, titre, projet), raison quand elle n'est pas retrouvée, version et date de la dernière lecture, état (à jour, non vérifiée, inaccessible). Une par story au plus.
- **Epic**: ticket parent du ticket de la story, éventuellement dans un autre projet Jira, lu seul. Attributs utiles : clé, titre, type, liens vers Confluence, adresses citées par sa description.
- **Page de feature lue**: texte de la page, découpé en sections, avec son numéro de version ; partagée par les stories d'un même Epic.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Pour une story dont l'Epic pointe vers une seule page du serveur Confluence configuré, la feature est retrouvée et montrée à l'ouverture de la story, sans action de l'utilisateur, dans 100 % des cas.
- **SC-002**: L'utilisateur n'a plus à redonner la feature à l'agent : une question dont la réponse n'est que dans la page de la feature reçoit une réponse qui la cite, dans au moins 90 % des cas de l'évaluation.
- **SC-003**: Quand le contexte est serré, la page de la feature reste dans les sources transmises à la rédaction dans 100 % des cas.
- **SC-004**: Corriger ou écarter la feature d'une story prend au plus deux actions, et le choix est respecté par toutes les opérations suivantes.
- **SC-005**: Une page modifiée dans Confluence est transmise dans sa nouvelle version dès la demande suivante, Confluence étant joignable.
- **SC-006**: Aucun ticket du projet des features n'apparaît dans la vue Jira, l'index ou les réponses des agents de code du projet.
- **SC-007**: Retrouver la feature n'allonge pas l'ouverture d'une story de plus d'une seconde ; la story s'affiche d'abord, la feature ensuite.

## Assumptions

- Jira et Confluence sont ceux déjà configurés dans l'outil, avec les mêmes accès : le compte de l'utilisateur peut lire le projet des features et la page de la feature. Aucun nouveau compte ni réglage n'est demandé.
- Le lien entre le ticket et l'Epic est le lien d'Epic de Jira (« Epic Link », champ propre à chaque instance Jira, retrouvé par son nom) ; le parent standard est aussi accepté quand c'est un Epic (Jira récent). Le lien est fiable : l'outil ne vérifie pas que l'Epic est « le bon ».
- La page de la feature est une page Confluence du serveur configuré (016). Une page SharePoint ou un autre document ne peut pas être la feature dans ce chantier.
- La feature est la page entière (toutes ses sections), pas ses pages filles.
- La place réservée à la feature se prend sur le budget de contexte existant (008), comme les documents @-mentionnés.
- Le contexte de l'écran (028) et la feature sont indépendants : la feature d'une story est aussi transmise à la conversation de la story quand elle est ouverte ailleurs que sur un écran de la story (question posée sur la story elle-même).
