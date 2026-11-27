# Feature Specification: Exploration des documents par des sous-agents

**Feature Branch**: `feature/028-exploration-documents`

**Created**: 2026-11-27

**Status**: Draft

**Input**: User description: "Exploration des documents par des sous-agents (hub et spokes), avec
qualification du modèle d'exploration. Un document coupé ou sans place est confié à un sous-agent
qui le lit en entier et rend des extraits mot pour mot rattachés à leur section ; modèle
d'exploration choisi parmi les modèles qualifiés et disponibles, repli sur le modèle de la
génération ; qualification livrée par le mainteneur, puis qualification locale à la demande."

## Contexte

Aujourd'hui, un document dépasse parfois sa part de la connaissance transmise à l'IA. C'est le cas
d'un document désigné par @, joint à la session ou trouvé dans un dossier synchronisé. Il est
alors coupé à la fin d'une section et marqué « document tronqué », ou il n'a pas de place du tout.
La spécification produite le signale (« texte source tronqué ») et des faits manquent. Le
plafond a été relevé à 600 000 caractères, mais un document peut encore dépasser sa part,
surtout avec un modèle à petite fenêtre.

Cette feature introduit deux rôles :

- l'**agent principal** (« hub ») rédige la spécification ou répond dans la conversation ;
- l'**agent d'exploration** (« spoke ») lit en entier un document trop long pour l'agent
  principal. Il en rend les passages utiles à la demande, mot pour mot, avec la section d'où
  chacun vient.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Un document trop long n'est plus tronqué (Priority: P1)

L'utilisateur désigne ou joint un long document, par exemple un cahier de règles de gestion de
plusieurs centaines de milliers de caractères, et lance la génération de la spécification. Le
document ne tient pas dans sa part. Au lieu d'être coupé, il est lu en entier par un agent
d'exploration. Celui-ci travaille à partir du besoin et des réponses au questionnaire. Il rend
les passages pertinents, mot pour mot, chacun avec sa section. La spécification s'appuie sur ces
passages, y compris ceux qui se trouvent en fin de document, et les cite avec la même provenance
qu'un document transmis entier (source, date, niveau de fiabilité). Dans la connaissance
transmise, l'utilisateur voit que ce document a été « lu par extraction ciblée ».

Sans aucun réglage, c'est le modèle choisi pour la génération qui explore (repli).

**Why this priority**: c'est le problème constaté. Des faits situés au-delà de la coupure
manquent dans la spécification. Le repli rend la feature utile à tout utilisateur, quels que
soient les modèles de son compte.

**Independent Test**: désigner un document dont un fait n'apparaît qu'après la coupure
actuelle, générer la spécification et vérifier que :
- le fait y figure, cité à sa section ;
- le document est marqué « lu par extraction ciblée » ;
- aucune mention « document tronqué » n'apparaît.

**Acceptance Scenarios**:

1. **Given** un document désigné qui dépasse sa part, **When** l'utilisateur génère la
   spécification, **Then** le document est exploré en entier, la spécification cite les passages
   rendus avec leur section, et la connaissance transmise indique « lu par extraction ciblée ».
2. **Given** un document qui tient dans sa part, **When** l'utilisateur génère, **Then** il est
   transmis entier, comme aujourd'hui, sans exploration.
3. **Given** l'agent d'exploration rend un passage qui ne figure pas mot pour mot dans le
   document, **When** les passages sont reçus, **Then** ce passage est écarté et n'atteint pas
   l'agent principal ; le nombre de passages écartés est inscrit au journal.
4. **Given** plusieurs documents à explorer dans la même génération, **When** l'utilisateur
   génère, **Then** ils sont explorés en même temps, et la génération ne dure pas sensiblement
   plus que l'exploration du plus long.
5. **Given** l'exploration d'un document échoue (modèle injoignable, délai dépassé, réponse
   inutilisable), **When** la génération continue, **Then** ce document est transmis comme
   aujourd'hui (coupé à une section, « document tronqué »), et l'utilisateur voit que
   l'exploration a échoué et pourquoi, en vocabulaire métier.
6. **Given** un document sans place (déjà quatre documents désignés transmis entiers, ou part
   épuisée), **When** l'utilisateur génère, **Then** il est exploré au lieu d'être écarté.

---

### User Story 2 - L'agent de la conversation explore un document à la demande (Priority: P2)

Dans la conversation avec l'agent (010), l'utilisateur pose une question sur un long document du
projet, par exemple « que dit le cahier de règles sur les conflits d'agenda ? ». L'agent peut
confier le document à un agent d'exploration, avec la question à traiter. Il reçoit les passages
rendus et répond en les citant. Si la réponse ne suffit pas, il peut relancer l'exploration du
même document avec une autre question. L'utilisateur voit chaque exploration dans les étapes de
la conversation, comme une recherche.

**Why this priority**: c'est le complément naturel de la story 1. L'agent n'a aujourd'hui que des
extraits courts issus de la recherche, et ne peut pas lire un long document en entier.

**Independent Test**: poser à l'agent une question dont la réponse se trouve au fond d'un long
document indexé, puis vérifier deux choses :
- l'étape « exploration du document X » est visible ;
- la réponse cite le passage avec sa section.

**Acceptance Scenarios**:

1. **Given** un long document du projet, **When** l'utilisateur pose une question qui le
   concerne, **Then** l'agent peut l'explorer avec cette question et répond en citant les
   passages rendus.
2. **Given** une première exploration ne contient pas la réponse, **When** l'agent relance une
   exploration du même document avec une autre question, **Then** il obtient de nouveaux passages ;
   le nombre d'explorations par tour reste plafonné, comme les recherches.
3. **Given** un document introuvable ou illisible, **When** l'agent demande son exploration,
   **Then** il reçoit un refus explicite et répond avec ce qu'il a.

---

### User Story 3 - Choisir un modèle d'exploration moins coûteux, qualifié (Priority: P3)

Dans les réglages, l'utilisateur choisit le modèle d'exploration des documents. Seuls les modèles
**qualifiés pour l'exploration** et **disponibles sur son compte** peuvent être choisis, car les
modèles accessibles varient d'une organisation à l'autre. L'outil livre les qualifications faites
par le mainteneur sur les modèles auxquels il a accès. Pour chaque modèle, l'utilisateur voit
l'état de qualification, le score et la date. Un modèle non qualifié n'est jamais choisi
automatiquement. Sans modèle qualifié disponible, le modèle de la génération est utilisé, et
l'écran le dit.

Si l'utilisateur se reconnecte et que le modèle choisi n'est plus disponible, l'outil revient au
modèle de la génération. Il le signale dans les réglages et dans la connaissance transmise de la
génération suivante.

La part d'un document exploré se calcule sur la fenêtre du modèle d'exploration. Un modèle
d'exploration à grande fenêtre lit donc en entier un document qu'un agent principal à petite
fenêtre ne pourrait pas lire.

**Why this priority**: l'exploration multiplie les requêtes. Un modèle d'exploration moins
coûteux réduit la dépense, mais seulement s'il est fiable : un fait oublié à l'exploration
manquera dans la spécification.

**Independent Test**: avec une qualification livrée pour un modèle disponible, le choisir dans les
réglages, générer avec un document à explorer et vérifier que l'exploration a utilisé ce modèle.
Retirer ensuite le modèle des modèles disponibles et vérifier le retour au modèle de la
génération, avec le signalement.

**Acceptance Scenarios**:

1. **Given** des qualifications livrées et la liste des modèles du compte, **When** l'utilisateur
   ouvre le réglage, **Then** il voit pour chaque modèle disponible son état : qualifié (score,
   date), pas assez fiable (score) ou non qualifié. Seuls les modèles qualifiés sont
   sélectionnables.
2. **Given** aucun modèle qualifié disponible, **When** l'utilisateur ouvre le réglage, **Then**
   l'écran indique que le modèle de la génération est utilisé pour l'exploration.
3. **Given** un modèle d'exploration choisi qui disparaît des modèles disponibles, **When**
   l'utilisateur génère, **Then** l'exploration utilise le modèle de la génération, et la
   connaissance transmise ainsi que les réglages le signalent.
4. **Given** un modèle d'exploration choisi, **When** un document est exploré, **Then** sa part
   est calculée sur la fenêtre de ce modèle.
5. **Given** une qualification livrée faite sur une évaluation dont l'empreinte a changé depuis,
   **When** l'utilisateur ouvre le réglage, **Then** le modèle apparaît comme « à requalifier »
   et n'est plus sélectionnable.

---

### User Story 4 - Le mainteneur qualifie les modèles (Priority: P3)

Le mainteneur lance à la main une évaluation de l'exploration sur un corpus de référence. Ce
corpus contient de longs documents (Word, classeur Excel de règles, PDF), une demande par cas et
les faits attendus, dont des détails enfouis en fin de document. L'évaluation appelle le vrai
modèle, comme l'évaluation actuelle de la génération. Elle mesure pour chaque modèle :
- le rappel des faits attendus ;
- la fidélité des extraits (mot pour mot) ;
- la justesse des sections indiquées ;
- l'absence d'invention.

Le résultat est enregistré avec la date et l'empreinte de l'évaluation, puis livré avec l'outil.
Un modèle est qualifié s'il atteint au moins 95 % de rappel et 100 % de fidélité.

**Why this priority**: sans qualification, la story 3 n'a rien à proposer. L'évaluation ne tourne
pas en intégration continue, car elle appelle le vrai service et consomme des requêtes.

**Independent Test**: lancer la qualification sur un modèle et vérifier deux choses :
- le résultat contient les cinq mesures, la date et l'empreinte ;
- l'outil construit ensuite propose ce modèle comme qualifié, ou pas assez fiable.

**Acceptance Scenarios**:

1. **Given** le corpus de référence, **When** le mainteneur qualifie un modèle, **Then** il
   obtient les mesures par cas et globales, et le verdict qualifié ou pas assez fiable.
2. **Given** un résultat de qualification, **When** l'outil est construit, **Then** le résultat
   est livré avec lui et lu par le réglage de la story 3.
3. **Given** la consigne d'exploration ou le corpus change, **When** la vérification de
   l'évaluation tourne, **Then** elle signale que les qualifications livrées sont à refaire, comme
   pour l'évaluation actuelle.

---

### User Story 5 - Qualifier soi-même un modèle disponible (Priority: P4)

Un utilisateur a accès à un modèle que le mainteneur n'a pas qualifié. Dans le réglage, il
clique sur « Qualifier ce modèle pour l'exploration ». L'outil annonce d'abord le nombre de
requêtes que la qualification va consommer et demande confirmation. Il fait ensuite tourner un
petit corpus synthétique embarqué, une dizaine de cas qui ne contiennent aucun document client.
Le résultat est gardé sur le poste et affiché : score, faits manqués, et verdict qualifié ou pas
assez fiable. Un modèle qualifié localement devient sélectionnable.

**Why this priority**: elle étend la story 3 aux modèles propres à une organisation. Elle n'est
pas nécessaire pour livrer la valeur des stories 1 à 3.

**Independent Test**: sur un modèle disponible non qualifié, lancer la qualification, confirmer,
et vérifier deux choses :
- le résultat est affiché et gardé après un redémarrage ;
- le modèle devient sélectionnable s'il atteint les seuils.

**Acceptance Scenarios**:

1. **Given** un modèle disponible non qualifié, **When** l'utilisateur clique sur « Qualifier ce
   modèle », **Then** l'outil annonce le nombre de requêtes et attend une confirmation avant tout
   appel.
2. **Given** une qualification locale terminée, **When** l'utilisateur rouvre le réglage, même
   après un redémarrage, **Then** il voit le score, les faits manqués et le verdict, avec la
   mention « qualifié sur ce poste ».
3. **Given** une qualification locale interrompue (modèle injoignable, outil fermé), **When**
   l'utilisateur rouvre le réglage, **Then** le modèle reste non qualifié et la qualification peut
   être relancée.
4. **Given** un modèle qualifié à la fois par le mainteneur et sur le poste, **When**
   l'utilisateur ouvre le réglage, **Then** la qualification la plus récente sur l'empreinte en
   vigueur fait foi.

---

### Edge Cases

- **Document plus long que la fenêtre du modèle d'exploration** : il est exploré par morceaux
  successifs, chacun dans la fenêtre, avec la même demande ; les passages sont réunis. Aucun
  morceau n'est sauté.
- **Exploration qui ne rend aucun passage** : le document est signalé « exploré, rien de
  pertinent trouvé », et rien de ce document n'est transmis. Ce n'est pas un échec.
- **Passages rendus plus longs que la part du document** : on les garde dans l'ordre du
  document jusqu'à la part, et le surplus est signalé.
- **Plusieurs documents à explorer** : leur nombre reste borné par les limites actuelles (4
  désignés, 5 joints, 2 trouvés) ; aucune exploration n'est lancée hors de ces limites.
- **Rejeu** : une génération rejouée en E2E rejoue aussi ses explorations, sans appel réel.
- **Document joint verrouillé** (lié à une spécification déjà validée) : il est exploré comme
  les autres, en lecture seule.
- **ADR trop long** : il reste coupé à une section comme aujourd'hui (hors périmètre).
- **Modèle d'exploration et agent principal identiques** (repli) : le comportement reste le même,
  seules les requêtes sont comptées sur ce modèle.

## Requirements *(mandatory)*

### Functional Requirements

**Exploration (stories 1 et 2)**

- **FR-001**: Un document désigné, joint ou trouvé qui dépasse sa part, ou qui n'a pas de place,
  MUST être confié à l'exploration au lieu d'être coupé ou écarté. Cela vaut pour toute opération
  qui transmet la connaissance d'une session à l'IA : génération, régénération et révision d'une
  spécification.
- **FR-002**: Un document qui tient dans sa part MUST rester transmis entier, sans exploration.
- **FR-003**: L'exploration MUST recevoir le document entier et la demande de l'agent principal :
  le besoin et les réponses au questionnaire pour une génération, la question posée pour l'agent
  de la conversation.
- **FR-004**: L'exploration MUST rendre des passages mot pour mot, chacun rattaché à la section
  du document d'où il vient, et jamais une synthèse.
- **FR-005**: Chaque passage rendu MUST être vérifié contre le texte du document. Un passage
  introuvable mot pour mot MUST être écarté avant d'atteindre l'agent principal. Le nombre de
  passages écartés MUST être inscrit au journal, sans leur contenu.
- **FR-006**: Les passages transmis MUST porter la même provenance qu'un document transmis entier
  (source, date, niveau de fiabilité, 016), et la section MUST pouvoir être citée.
- **FR-007**: Pour une génération, les explorations MUST être lancées par l'outil avant l'appel
  à l'agent principal, en parallèle, selon des règles fixes (pas à la décision d'un modèle).
- **FR-008**: L'agent de la conversation MUST disposer d'une exploration de document, avec le
  document et la question, qu'il peut appeler plusieurs fois dans un tour. Ces appels sont
  comptés dans le plafond des appels d'outils d'un tour.
- **FR-009**: Chaque exploration MUST être visible de l'utilisateur. Dans la connaissance
  transmise d'une génération, le document porte « lu par extraction ciblée », avec le modèle
  utilisé et le nombre de passages. Dans la conversation, elle apparaît comme une étape.
- **FR-010**: Un échec d'exploration MUST ramener le document au comportement actuel (coupé à
  une section ou écarté) sans faire échouer la génération. L'utilisateur MUST voir l'échec et
  son motif.
- **FR-011**: Un document plus long que la fenêtre du modèle d'exploration MUST être exploré en
  morceaux successifs qui le couvrent en entier.
- **FR-011a**: Une exploration réussie MUST être gardée sur le poste et réutilisée sans nouvel
  appel quand quatre éléments sont tous identiques :
  - le contenu du document ;
  - la demande ;
  - le modèle d'exploration ;
  - la consigne d'exploration.

  C'est le cas par exemple d'un nouveau tour de discussion, d'une révision ou d'une régénération
  avec le même besoin et les mêmes réponses, ou d'une même question posée par l'agent sur le même
  document. Si un seul de ces éléments change, une nouvelle exploration MUST être lancée. Une
  exploration réutilisée MUST être signalée comme telle dans la connaissance transmise (« lu par
  extraction ciblée, réutilisée du … »). Une exploration en échec MUST NOT être gardée.

**Modèle d'exploration (story 3)**

- **FR-012**: Sans réglage, ou sans modèle qualifié disponible, l'exploration MUST utiliser le
  modèle choisi pour la génération.
- **FR-013**: Le réglage du modèle d'exploration MUST ne proposer que des modèles à la fois
  disponibles sur le compte de l'utilisateur et qualifiés sur l'empreinte d'évaluation en
  vigueur. Un modèle non qualifié MUST NOT être choisi automatiquement.
- **FR-014**: Pour chaque modèle disponible, le réglage MUST afficher son état : qualifié (score,
  date, livré ou sur ce poste), pas assez fiable (score), à requalifier ou non qualifié.
- **FR-015**: Si le modèle choisi n'est plus disponible, l'exploration MUST revenir au modèle de
  la génération et le signaler dans les réglages et dans la connaissance transmise.
- **FR-016**: La part d'un document exploré MUST être calculée sur la fenêtre du modèle
  d'exploration.

**Qualification (stories 4 et 5)**

- **FR-017**: La qualification MUST mesurer, par cas et au global :
  - le rappel des faits attendus ;
  - la fidélité des passages (mot pour mot) ;
  - la justesse des sections ;
  - l'absence d'invention.

  Un modèle est qualifié s'il atteint au moins 95 % de rappel et 100 % de fidélité.
- **FR-018**: Les qualifications du mainteneur MUST être livrées avec l'outil. Chacune porte
  l'identifiant du modèle, les mesures, la date et l'empreinte de l'évaluation.
- **FR-019**: Un changement de la consigne d'exploration ou du corpus MUST rendre les
  qualifications existantes « à requalifier ». La vérification de l'évaluation MUST le signaler.
- **FR-020**: La qualification locale MUST annoncer le nombre de requêtes et obtenir une
  confirmation avant tout appel. Elle MUST n'utiliser que le corpus synthétique embarqué, sans
  aucun document du projet. Son résultat MUST être gardé sur le poste.
- **FR-021**: La qualification du mainteneur MUST NOT tourner en intégration continue. Les tests
  automatiques MUST rejouer des réponses enregistrées.

**Transverse**

- **FR-022**: Le contenu des documents et des passages MUST NOT apparaître au journal. Le journal
  ne contient que des identifiants, des nombres et des motifs.
- **FR-023**: Les écrans touchés (connaissance transmise, réglage, qualification locale) MUST
  respecter WCAG 2.1 AA et être utilisables au clavier.

### Key Entities

- **Exploration gardée** : une exploration réussie retrouvée par l'empreinte du document, de la
  demande, du modèle et de la consigne. Elle est supprimée avec le projet.
- **Exploration** : la lecture d'un document pour une demande. Elle porte le document, la
  demande, le modèle utilisé, les passages retenus, le nombre de passages écartés et l'issue
  (réussie, rien trouvé, échec et motif).
- **Passage** : un texte mot pour mot du document, avec la section d'où il vient et la
  provenance du document.
- **Qualification** : le résultat de l'évaluation d'un modèle pour l'exploration. Elle porte le
  modèle, les mesures, le verdict, la date, l'empreinte de l'évaluation et son origine (livrée ou
  sur ce poste).
- **Réglage du modèle d'exploration** : le modèle choisi, ou aucun (repli sur le modèle de la
  génération).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Sur un document de référence dont un fait n'apparaît qu'après la coupure actuelle,
  la spécification générée contient ce fait, cité à sa section, dans 100 % des générations
  rejouées.
- **SC-002**: Aucune spécification générée ne contient de passage attribué à un document sans que
  ce passage y figure mot pour mot (0 passage non vérifié transmis).
- **SC-003**: Une génération avec jusqu'à 4 documents à explorer dure au plus la génération sans
  exploration plus 1,5 fois la plus longue des explorations, grâce au parallélisme.
- **SC-004**: Un utilisateur dont le compte n'a aucun modèle qualifié obtient quand même des
  documents lus en entier (repli), sans aucun réglage.
- **SC-005**: Les modèles qualifiés atteignent au moins 95 % de rappel des faits attendus sur le
  corpus de référence.
- **SC-006**: La qualification locale d'un modèle consomme au plus le nombre de requêtes annoncé
  et se termine en moins de 10 minutes.
- **SC-007**: Plus aucune spécification générée à partir de documents désignés ou joints ne
  porte la mention « texte source tronqué », sauf si leur exploration a échoué, et ce cas est
  signalé.
- **SC-008**: Un tour de discussion ou une révision sur une session dont les documents et la
  demande n'ont pas changé ne déclenche aucune nouvelle exploration.

## Assumptions

- **Livraison par étapes** :
  1. l'exploration déléguée avec le repli et les passages vérifiés (stories 1 et 2) ;
  2. la qualification livrée et le réglage (stories 3 et 4) ;
  3. la qualification locale (story 5).
- **Périmètre des documents** : il couvre les documents désignés, joints et trouvés dans un
  dossier synchronisé. Les ADR, tickets et pages Confluence gardent leur traitement actuel. Une
  page Confluence est déjà découpée par sections et transmise par extraits.
- **Ce qui lance une exploration** : les états actuels de la place des documents désignés (« en
  partie » et « sans place »). Leur équivalent pour les documents joints et trouvés reste à
  préciser au plan.
- **Coût** : la facturation de Copilot est à la requête, multipliée par le coefficient du modèle.
  Chaque document exploré ajoute au moins une requête. Comme le compte du mainteneur n'annonce pas
  de coefficient, le choix d'un modèle moins coûteux repose sur le réglage, pas sur un tri
  automatique.
- **Délais** : une exploration a le même délai qu'un appel de génération ; au-delà, c'est un
  échec (FR-010).
- **Corpus de référence** : des documents fabriqués sur le modèle de documents réels, sans
  données client, versionnés avec l'outil comme les fixtures d'évaluation actuelles.
- **Seuils** : 95 % de rappel et 100 % de fidélité, révisables par le mainteneur. Un changement de
  seuil compte comme un changement d'empreinte.
- **Réutilisation entre spécifications** : une exploration faite pour une autre demande, sur
  le même document, n'est jamais réutilisée automatiquement. Une demande « similaire » ne garantit
  pas les mêmes passages utiles. Il reste à trancher au plan s'il faut la proposer à
  l'utilisateur (« exploré pour la spécification X le … »), qui déciderait de la reprendre.
- **Sans changement** : le budget de connaissance (plafond de 600 000 caractères) et ses
  proportions. L'exploration intervient seulement là où le budget coupe aujourd'hui.
