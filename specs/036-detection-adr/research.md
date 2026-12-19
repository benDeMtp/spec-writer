# Research: Détection complète des ADR du projet

## R1 — Reconnaissance d'un ADR par sa forme

- **Decision** : `AdrParser.isAdr` reçoit, en plus de la ref et du titre, les titres des rubriques, le
  texte de la page et les menus parents (`AdrParser.Page`). Une page est un ADR par la forme quand
  elle a une rubrique **Décision** et au moins **deux** marqueurs parmi : rubrique Contexte, rubrique
  Conséquences, ligne ou rubrique Statut. Sous un menu d'ADR (R2), un seul marqueur suffit.
  Les titres sont comparés repliés (sans accents, minuscules) par leur début : `decision`,
  `contexte`/`context`, `consequence`, `statut`/`status` (« Décision retenue », « Conséquences et
  risques », « Statut de la décision » passent). Les règles actuelles (titre, fichier, numéroté)
  restent et passent avant. Une page nommée `index`, `readme`, `sommaire`, `template` ou numérotée
  `0000` n'est jamais un ADR.
- **Rationale** : la rubrique Décision est le cœur du gabarit de Nygard ; l'exiger évite les faux
  positifs sur une page qui parle de décision sans en porter une, et deux marqueurs de plus excluent
  une FAQ ou un compte rendu qui auraient une rubrique « Décisions ». Les titres de rubriques sont
  déjà connus de `Sections` (h2 Antora, titres `#` des documents).
- **Alternatives considered** : score pondéré sur le texte (opaque, difficile à tester) ; modèle de
  langage (coûteux, non déterministe) ; Décision seule (faux positifs, FR-004).

## R2 — Menu parent d'une page Antora

- **Decision** : `AntoraReader.page` lit, dans le HTML déjà téléchargé, les libellés des éléments
  `li.nav-item` ancêtres de l'entrée de la page dans `nav.nav-menu`. L'entrée est celle marquée
  `is-current-page`, sinon celle dont le lien pointe sur le fichier de la page. À défaut de menu, le
  fil d'Ariane (`nav.breadcrumbs`) donne les parents. Un menu désigne des ADR quand son libellé replié
  contient `adr`, `architecture decision record`, `decisions`, `décisions d'architecture`.
- **Rationale** : le menu est présent dans chaque page générée par l'UI par défaut d'Antora, aucune
  lecture supplémentaire n'est nécessaire. Confluence et les dossiers de documents n'ont pas de menu :
  seule la forme compte (Assumptions).
- **Alternatives considered** : lire `nav.adoc` (les sources Antora ne sont pas lues, `ADOC_SOURCES`) ;
  lire l'arborescence Confluence (hors du besoin de l'issue).

## R3 — Lecture des ADR des racines de sources

- **Decision** : nouveau port `SourceAdrReader` (`domain/port`) : `Result read(SourceRoot root,
  SourceTree.Limits limits, BooleanSupplier cancelled)` qui rend les pages (`DocumentationReader.Page`)
  et les fichiers ignorés avec leur raison. L'adaptateur `LocalSourceAdrs` réutilise
  `LocalSourceTree.Walk` (dossiers ignorés, `.gitignore`, motifs d'exclusion de la racine, fichiers
  sensibles, liens non suivis, limites) et ne lit que les fichiers `.md`, `.markdown` et `.adoc` dont
  le chemin relatif passe par un dossier d'ADR : un segment `adr`, `adrs` ou `decisions`, ou la suite
  `architecture/decisions`. Lecture par `SourceSearch.read` (taille maximale, binaires refusés, UTF-8).
  Chaque fichier lu devient une page de ref `src:<rootId>/<chemin relatif>`, titrée par son premier
  titre (`#` ou `=`) ou, à défaut, par son nom de fichier.
- **Rationale** : un seul parcours et les mêmes protections que l'analyse de périmètre (FR-007), sans
  dupliquer la logique de filtrage. Les conventions adr-tools (`doc/adr`), Log4brains
  (`docs/adr`) et MADR (`docs/decisions`) sont couvertes par la règle de segment.
- **Alternatives considered** : ajouter les racines comme `DocSource` de type FOLDER (formats `.md` et
  `.adoc` absents, et les racines n'ont pas les mêmes filtres) ; tout indexer des sources (hors besoin,
  risque de confidentialité).

## R4 — Un fichier d'un dossier d'ADR est-il un ADR ?

- **Decision** : oui, sauf s'il est une page d'index ou un modèle (R1). La forme n'est pas exigée :
  le dossier suffit, comme `NUMBERED` aujourd'hui. Les motifs `FILE` et `NUMBERED` acceptent aussi
  `.md`, `.markdown` et `.adoc`. `Sections.ofText` reconnaît aussi les titres AsciiDoc `=` à `===`.
- **Rationale** : un dossier `adr/` d'un dépôt ne contient que des ADR, leur index et leur modèle ; les
  exiger construits comme R1 ferait manquer les ADR courts (MADR « light »).
- **Alternatives considered** : exiger aussi la forme (manque des ADR) ; tout fichier `.md` d'une racine
  reconnu par la forme (lecture de tout le dépôt).

## R5 — Étape « Sources du code » de l'indexation

- **Decision** : `IndexationScope` gagne un booléen `sources`, identifiant `SOURCES` (comme `JIRA` et
  `ARCHITECTURE`). `SynchronizeKnowledge` lit les racines déclarées après la documentation, quel que
  soit le mode (peu de fichiers), sauvegarde les ADR dont l'empreinte change et, pour chaque racine
  lue sans erreur, retire les ADR disparus par `index.retainUnder(projectId, "src:<rootId>/", keep)`.
  Une racine illisible (`LocalSourceTree.problem`) donne une erreur de source et garde ses ADR. Les ADR
  des racines retirées du projet sont supprimés (`retainUnder("src:", …)` sur les racines restantes).
  `IndexableSource.Kind.SOURCES` (« Sources du code ») n'est proposé à la réindexation que si le
  projet a au moins une racine. L'étape `IndexationProgress.Step.SOURCES` est annoncée. Le bilan par
  source (017) compte les ADR à ref `src:` sous la clé `SOURCES`.
- **Rationale** : même modèle que Jira et l'architecture ; aucune table ni migration nouvelle.
  `source_sync.source_key` accepte `SOURCES`.
- **Alternatives considered** : nouvelle table des fichiers lus (inutile, les empreintes suffisent) ;
  synchronisation automatique propre (pas de nouveau réglage, Assumptions).

## R6 — Provenance et fiabilité

- **Decision** : un ADR à ref `src:` a pour sorte `ARCHITECTURE` (« Modèle d'architecture ») dans
  `ProvenanceResolver`, avec le niveau de fiabilité réglé pour cette sorte ; sa provenance montre le
  chemin dans la racine.
- **Rationale** : un ADR versionné avec le code a l'autorité du modèle d'architecture, aussi versionné
  avec le code. Une nouvelle sorte imposerait de reconstruire deux CHECK (V27, V40) et un réglage de
  fiabilité de plus, sans besoin exprimé.
- **Alternatives considered** : nouvelle `SourceOrigin.SOURCES` (migration et réglage) ; `ANTORA`
  (faux).

## R7 — Doublons

- **Decision** : règle du domaine `AdrTwins` : deux ADR sont jumeaux quand ils ont le même numéro
  (`AdrNumber`) et le même titre normalisé (accents, casse, ponctuation et préfixe `ADR-n` retirés),
  ou, sans numéro, le même titre normalisé, et qu'ils viennent de deux origines différentes
  (documentation et sources). Le jumeau de la documentation est gardé ; celui des sources devient
  « autre emplacement ». `ListAdrs`, `KnowledgeQueries.status` (compteur) et `SelectKnowledge.adrs`
  (candidats) appliquent la règle. Deux ADR de même numéro et de titres différents restent deux
  entrées, signalées `duplicate` comme aujourd'hui.
- **Rationale** : une règle unique pour les trois lecteurs ; le titre évite de réunir deux séries de
  numérotation (US3, scénario 2).
- **Alternatives considered** : comparer les textes (fragile à la mise en forme Antora) ; réunir par
  numéro seul (faux jumeaux).

## R8 — Page des ADR

- **Decision** : `AdrSummary` gagne `origin` (`DOCUMENTATION` ou `SOURCES`), `location` (chemin dans
  la racine, préfixé du libellé de la racine, ou `null` pour la documentation qui a déjà son lien) et
  `alsoIn` (emplacement du jumeau des sources, ou `null`). `url` reste `null` pour un ADR des sources.
  La page affiche « Sources du code : `<racine>/docs/adr/0003-….md` » et « Aussi dans les sources :
  … ». Le compteur `adrs` de `GET /knowledge` compte les ADR réunis.
- **Rationale** : champs ajoutés seulement ; la page dit d'où vient chaque ADR (FR-011).
- **Alternatives considered** : servir le fichier des sources par une route (exposition du dépôt hors
  besoin).
