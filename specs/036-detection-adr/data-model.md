# Data Model: Détection complète des ADR du projet

Aucune migration. Les entités ci-dessous réutilisent les tables existantes.

## ADR des sources (`knowledge_item`)

| Champ | Valeur |
|---|---|
| `kind` | `ADR` |
| `ref` | `src:<rootId>/<chemin relatif>` (séparateur `/`, au plus 2 000 caractères) |
| `chunk` | 0..n, découpage de `Sections` |
| `title` | premier titre `#` ou `=` du fichier, sinon nom du fichier sans extension (≤ 500) |
| `body` | texte du morceau (≤ 8 000) |
| `status`, `superseded_by` | lus par `AdrParser.statement` (inchangé) |
| `source_id` | `null` (la racine est dans la ref) |
| `content_hash` | empreinte du morceau ; un ADR inchangé n'est pas réécrit |

Cycle de vie : écrit à l'étape `SOURCES` ; retiré quand le fichier disparaît d'une racine lue sans
erreur, ou quand la racine est retirée du projet ; gardé quand la racine est illisible.

## Page lue dans une racine (`DocumentationReader.Page`)

`ref`, `title`, `text`, `sections` (kind `ADR` sauf index et modèle), `updatedAt` = date de
modification du fichier.

## `SourceAdrReader.Result`

- `pages` : liste de `Page` ;
- `skipped` : liste de `(chemin relatif, raison)` avec raison `TOO_LARGE`, `BINARY`, `UNREADABLE` ;
- `problem` : `SourceTree.RootProblem` ou `null`.

## `IndexationScope`

`(boolean jira, Set<UUID> docSources, boolean architecture, boolean sources)` ; identifiant
`SOURCES` ; `all()` inclut les sources.

## `IndexableSource.Kind`

`JIRA, DOCUMENTATION, ARCHITECTURE, SOURCES` ; `SOURCES` a l'id `SOURCES` et le libellé
« Sources du code (ADR) », proposé seulement si le projet a une racine.

## `AdrTwins` (domaine)

- Entrée : les ADR (morceau 0) avec ref, titre et numéro.
- Clé : `(numéro, titre normalisé)` si numéro, sinon `(null, titre normalisé)`.
- Origine : `SOURCES` si la ref commence par `src:`, sinon `DOCUMENTATION`.
- Sortie : pour chaque groupe qui contient les deux origines, l'ADR de la documentation est gardé et
  les refs des sources lui sont rattachées comme autres emplacements ; un groupe d'une seule origine
  reste tel quel.

## `AdrSummary` (vue)

Champs existants plus :
- `origin` : `DOCUMENTATION` | `SOURCES` ;
- `location` : `"<libellé de la racine>/<chemin>"` pour un ADR des sources, sinon `null` ;
- `alsoIn` : emplacement du jumeau des sources, sinon `null`.
