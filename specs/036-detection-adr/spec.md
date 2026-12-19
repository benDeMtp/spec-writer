# Feature Specification: Détection complète des ADR du projet

**Feature Branch**: `feature/039-detection-adr`

**Created**: 2026-12-19

**Status**: Draft

**Input**: User description: "Détection complète des ADR du projet (issue GitHub #46). Aujourd'hui
seuls les ADR dont le titre ou le fichier suit la convention ADR-<n> (ou rangés numérotés dans adr/,
adrs/, decisions/) sont reconnus. Il manque les ADR de la documentation rangés ailleurs dans le menu
mais construits comme un ADR, et les ADR versionnés dans les racines de sources du projet. Pas de
faux positif sur une page qui contient seulement le mot « Décision » ; une page d'index d'ADR n'est
pas un ADR ; un même ADR présent deux fois n'apparaît qu'une fois."

## Contexte

La page des ADR d'un projet (004) et les compteurs de la connaissance du projet ne listent qu'une
partie des décisions d'architecture. Un ADR n'est reconnu que si son titre cite `ADR-<n>` ou
« Architecture Decision Record », ou si son fichier suit une convention de nommage (`adr-<n>`, ou
numéroté dans un dossier `adr`, `adrs` ou `decisions`). Sur un projet réel, cela revient aux pages du
sous-menu « Architecture decision record » de la documentation.

Deux familles d'ADR échappent à l'outil :

1. des pages de la documentation rangées dans un autre sous-menu, au titre libre (« Choix du mode de
   persistance »), mais écrites comme un ADR : rubriques Contexte, Décision, Conséquences, et un
   statut ;
2. les ADR versionnés avec le code, dans les racines de sources déclarées par le projet (013) :
   `docs/adr/0001-….md`, `doc/decisions/….adoc`, etc. Ces racines ne sont aujourd'hui lues que pour
   l'analyse de périmètre.

Un ADR manqué reste au mieux une simple section de documentation : il n'a ni statut ni successeur,
n'est pas compté, et n'est pas transmis entier à la rédaction. Une spécification peut alors
contredire une décision d'architecture sans que l'outil le signale.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Un ADR de la documentation est reconnu à sa forme, où qu'il soit rangé (Priority: P1)

Un architecte range ses décisions dans la documentation du projet sous plusieurs menus (« Conception »,
« Choix techniques »…), avec des titres libres. Chaque page suit le gabarit d'un ADR : Contexte,
Décision, Conséquences, et une ligne « Statut : Accepté ». Après l'indexation, ces pages figurent sur
la page des ADR avec leur statut, et les compteurs les incluent.

**Why this priority**: c'est le cas le plus fréquent signalé par l'issue ; il ne demande aucune
nouvelle source et corrige directement la sous-estimation des décisions.

**Independent Test**: indexer une documentation qui contient une page « Choix du mode de persistance »
rangée sous « Conception », construite comme un ADR, et une page ordinaire qui contient le mot
« Décision » ; vérifier que la première seule est listée comme ADR, avec son statut.

**Acceptance Scenarios**:

1. **Given** une page de documentation sans `ADR-<n>` dans le titre, rangée hors d'un menu d'ADR,
   avec les rubriques Contexte, Décision et Conséquences et une ligne « Statut : Accepté »,
   **When** le projet est indexé, **Then** la page apparaît sur la page des ADR avec le statut
   « Accepté ».
2. **Given** une page qui a une rubrique « Décision » mais ni contexte, ni conséquences, ni statut,
   **When** le projet est indexé, **Then** elle reste une page de documentation ordinaire.
3. **Given** une page rangée sous un menu intitulé « Architecture decision record », « ADR » ou
   « Décisions », qui a une rubrique Décision et une seule autre rubrique propre aux ADR (Contexte,
   Conséquences ou Statut), **When** le projet est indexé, **Then** elle est reconnue comme ADR.
4. **Given** une page d'index ou de sommaire des ADR (qui liste les décisions sans en porter une),
   **When** le projet est indexé, **Then** elle n'est pas comptée comme ADR.
5. **Given** les ADR déjà reconnus aujourd'hui (titre `ADR-<n>`, fichier conventionnel), **When** le
   projet est indexé, **Then** ils restent reconnus, avec le même statut.

---

### User Story 2 - Les ADR versionnés dans les sources du projet sont indexés (Priority: P2)

Une équipe garde ses ADR dans le dépôt du code (`docs/adr/0003-titre.md`, format adr-tools ou
Log4brains). Le projet déclare ce dépôt comme racine de sources (013). Après l'indexation, ces ADR
apparaissent sur la page des ADR avec leur statut, et sont transmis entiers à la rédaction comme les
autres ADR.

**Why this priority**: c'est une nouvelle source de connaissance ; elle compte autant que la
première mais suppose de lire des fichiers jusqu'ici réservés à l'analyse de périmètre.

**Independent Test**: déclarer une racine de sources qui contient `docs/adr/0003-titre.md` et
`docs/adr/README.md`, indexer le projet, vérifier que l'ADR est listé avec son statut et que le
README ne l'est pas.

**Acceptance Scenarios**:

1. **Given** une racine de sources qui contient `docs/adr/0003-choix-du-cache.md`, **When** le projet
   est indexé, **Then** l'ADR apparaît sur la page des ADR, avec son titre, son statut et son
   emplacement dans les sources.
2. **Given** des ADR rangés dans `adr/`, `adrs/`, `decisions/`, `doc/adr/`, `docs/adr/`,
   `doc/architecture/decisions/` ou `docs/architecture/decisions/`, en Markdown ou en AsciiDoc,
   **When** le projet est indexé, **Then** chacun est reconnu.
3. **Given** un fichier `README.md` ou `index.md` dans un dossier d'ADR, ou un modèle d'ADR
   (`template.md`, `0000-template.md`), **When** le projet est indexé, **Then** il n'est pas compté
   comme ADR.
4. **Given** un ADR des sources modifié, ajouté ou supprimé, **When** le projet est réindexé, **Then**
   la page des ADR reflète le changement.
5. **Given** un projet sans racine de sources, **When** il est indexé, **Then** rien ne change par
   rapport à aujourd'hui.

---

### User Story 3 - Un même ADR présent deux fois n'apparaît qu'une fois (Priority: P3)

La documentation Antora d'une équipe republie les ADR versionnés dans le code. Le même ADR est donc
trouvé deux fois. La page des ADR ne le montre qu'une fois, en disant qu'il existe aussi à l'autre
endroit, et les compteurs ne le comptent qu'une fois.

**Why this priority**: sans elle, les deux premières stories peuvent gonfler les compteurs et
transmettre deux fois le même texte ; elle n'a de sens qu'une fois la story 2 livrée.

**Independent Test**: indexer une documentation et une racine de sources qui contiennent le même ADR
(même numéro et même titre) ; vérifier une seule entrée et un seul compte.

**Acceptance Scenarios**:

1. **Given** le même ADR dans la documentation et dans les sources, **When** le projet est indexé,
   **Then** la page des ADR le montre une seule fois et indique son autre emplacement.
2. **Given** deux ADR différents qui partagent un numéro (deux séries de numérotation), **When** le
   projet est indexé, **Then** les deux restent listés.

---

### Edge Cases

- Une rubrique nommée en anglais (Context, Decision, Consequences, Status) ou avec une variante
  (« Décision retenue », « Conséquences et risques », « Statut de la décision ») est reconnue.
- Une rubrique Statut sans ligne « Statut : … » : le statut est lu dans la rubrique, comme aujourd'hui.
- Un ADR sans statut lisible est listé avec un statut inconnu, comme aujourd'hui.
- Un fichier d'ADR des sources dans un dossier exclu par les motifs de la racine, ou parmi les
  fichiers sensibles, n'est jamais lu.
- Un fichier d'ADR des sources trop gros, illisible ou binaire est ignoré, avec un avertissement dans
  le bilan de l'indexation.
- Un ADR qui en remplace un autre (« Remplacé par ADR-7 ») garde le lien vers son successeur, quelle
  que soit son origine.
- Une racine de sources inaccessible au moment de l'indexation n'efface pas les ADR qu'elle avait
  apportés ; l'erreur est signalée comme pour les autres sources.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Une page de documentation DOIT être reconnue comme ADR quand elle a une rubrique
  Décision et au moins deux des éléments suivants : rubrique Contexte, rubrique Conséquences, ligne
  ou rubrique Statut.
- **FR-002**: Sous un menu de documentation dont le titre désigne des ADR (« Architecture decision
  record », « ADR », « Décisions », « Decisions »), une rubrique Décision et un seul des éléments de
  FR-001 DOIVENT suffire.
- **FR-003**: Les règles actuelles (titre `ADR-<n>` ou « Architecture Decision Record », fichier
  `adr-<n>`, fichier numéroté dans `adr/`, `adrs/` ou `decisions/`) DOIVENT continuer de s'appliquer.
- **FR-004**: Une page dont la seule trace d'ADR est le mot « Décision » (dans le texte ou un titre de
  rubrique isolé) NE DOIT PAS être reconnue comme ADR.
- **FR-005**: Une page d'index ou de sommaire d'ADR (nommée `index`, `README` ou `sommaire`, ou qui
  liste plusieurs ADR sans rubrique Décision propre) NE DOIT PAS être reconnue comme ADR ; un modèle
  d'ADR (`template`, numéro `0000`) non plus.
- **FR-006**: Les fichiers Markdown et AsciiDoc des dossiers d'ADR des racines de sources du projet
  (`adr`, `adrs`, `decisions`, `doc/adr`, `docs/adr`, `doc/architecture/decisions`,
  `docs/architecture/decisions`, à toute profondeur de la racine) DOIVENT être indexés comme ADR,
  avec leur titre, leur statut et leur successeur éventuel.
- **FR-007**: La lecture des ADR des sources DOIT respecter les motifs d'exclusion de la racine et ne
  JAMAIS lire les fichiers sensibles (013).
- **FR-008**: Le contenu des ADR des sources NE DOIT être gardé que dans l'index local de l'outil ; il
  n'est envoyé au modèle que comme les autres ADR, à la rédaction, quand il est retenu.
- **FR-009**: Les ADR des sources DOIVENT être relus à chaque indexation du projet et à la
  réindexation de la source des sources de code ; un ADR supprimé des sources DOIT disparaître de la
  page des ADR.
- **FR-010**: Un même ADR trouvé dans la documentation et dans les sources (même numéro et même titre
  normalisé, ou même titre normalisé à défaut de numéro) DOIT apparaître une seule fois sur la page
  des ADR et dans les compteurs, avec la mention de son autre emplacement.
- **FR-011**: La page des ADR DOIT indiquer l'origine de chaque ADR (documentation ou sources), et son
  emplacement.
- **FR-012**: Les compteurs de la connaissance du projet DOIVENT refléter le total des ADR reconnus,
  sans doublon.
- **FR-013**: Les ADR nouvellement reconnus DOIVENT être transmis entiers à la rédaction dans les
  mêmes conditions que les ADR déjà reconnus (004).

### Key Entities

- **ADR**: une décision d'architecture reconnue ; titre, numéro éventuel, statut, successeur éventuel,
  origine (documentation ou sources), emplacement, autre emplacement éventuel (doublon).
- **Racine de sources**: dossier du code déclaré par le projet (013), avec ses motifs d'exclusion ;
  elle devient aussi une source d'ADR.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Sur le jeu d'essai de l'issue, 100 % des ADR construits comme tels hors du menu dédié
  sont listés avec leur statut.
- **SC-002**: 100 % des ADR des dossiers conventionnels d'une racine de sources sont listés.
- **SC-003**: Aucune page ordinaire ne contenant que le mot « Décision », aucune page d'index ni aucun
  modèle d'ADR n'est compté comme ADR sur le jeu d'essai (zéro faux positif).
- **SC-004**: Un ADR présent dans la documentation et dans les sources est compté une seule fois.
- **SC-005**: L'indexation d'un projet sans racine de sources donne exactement les mêmes ADR
  qu'avant pour les pages déjà reconnues.

## Assumptions

- La reconnaissance par la forme s'applique à toutes les pages de documentation déjà lues par
  l'outil (Antora, Confluence, dossier de documents), puisqu'elles passent par le même découpage en
  rubriques.
- Le titre d'un menu parent n'est connu que pour la documentation Antora ; ailleurs, seule la forme
  de la page compte.
- Les ADR des sources sont lus comme une partie de la source « Sources du code » : pas de nouveau
  réglage, la racine déclarée suffit.
- Un doublon est identifié par son numéro et son titre normalisé ; deux textes légèrement différents
  du même ADR comptent comme un seul. Quand les deux existent, la version de la documentation est
  celle montrée et transmise, la version des sources étant mentionnée comme autre emplacement.
- Une taille maximale de fichier, du même ordre que pour les autres documents, protège l'indexation.
