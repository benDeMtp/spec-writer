# Data Model: Exploration des documents (025)

## Base (V37)

### `document_exploration` (cache, R8)

| Colonne | Type | Règle |
|---|---|---|
| `id` | `text`, clé | UUID |
| `project_id` | `text`, non nul | `references project (id) on delete cascade` |
| `document_ref` | `text`, non nul | `docs:<source>/<chemin>` ou `joint:<id>`, 1 à 1 000 caractères |
| `content_hash` | `text`, non nul | SHA-256 hexadécimal du texte entier |
| `request_hash` | `text`, non nul | SHA-256 hexadécimal de la demande normalisée |
| `model` | `text`, non nul | identifiant du modèle, 1 à 100 caractères |
| `prompt_fingerprint` | `text`, non nul | `ExplorationFingerprint` |
| `passages` | `text`, non nul | JSON `[{"section":n,"title":"…","text":"…"}]`, 40 au plus |
| `discarded` | `integer`, non nul | ≥ 0 |
| `corrected_anchors` | `integer`, non nul | ≥ 0 |
| `overflow` | `integer`, non nul | ≥ 0, passages au-delà de la part |
| `created_at` | `text`, non nul | instant ISO |

- Contrainte unique sur `(project_id, document_ref, content_hash, request_hash, model,
  prompt_fingerprint)`.
- Index sur `(project_id, created_at)` pour la purge : au-delà de 200 lignes par projet, les plus
  anciennes sont retirées.

### `model_qualification` (qualifications locales, R12)

| Colonne | Type | Règle |
|---|---|---|
| `model` | `text`, clé avec `fingerprint` | 1 à 100 caractères |
| `fingerprint` | `text`, clé | empreinte de l'exploration au moment de la qualification |
| `recall` | `real`, non nul | 0 à 1 |
| `fidelity` | `real`, non nul | 0 à 1 |
| `anchors` | `real`, non nul | 0 à 1 |
| `inventions` | `integer`, non nul | ≥ 0 |
| `cases` | `integer`, non nul | ≥ 1 |
| `missed` | `text`, non nul | JSON `["F-03", …]`, identifiants de faits seulement |
| `qualified_at` | `text`, non nul | instant ISO |

### `copilot_settings.exploration_model`

- `text`, nul par défaut : pas de réglage, repli sur le modèle de la génération.

## Domaine (`domain/exploration`)

- **`ExplorationRequest(ref, title, kind, text, provenance, part)`** : un document à explorer.
  - `kind` vaut `DESIGNATED`, `ATTACHED` ou `FOUND`.
  - `part` est la part, en caractères, calculée sur la fenêtre du modèle d'exploration.
- **`Demand(text, focus)`** : la demande normalisée et son empreinte (`hash()`).
- **`Passage(section, title, text)`** : `text` est l'extrait pris dans la source (R3).
- **`PassageCheck`** :
  - `verify(document, sections, rendered)` rend `Checked(kept, discarded, corrected)` ;
  - la normalisation suit le R3.
- **`Exploration(ref, model, outcome, passages, discarded, corrected, overflow, reused,
  reusedAt, failure)`**. `outcome` vaut :
  - `EXPLORED` : au moins un passage retenu ;
  - `NOTHING` : rien de pertinent, ou tous les passages écartés ;
  - `FAILED` : échec, avec son motif, par exemple modèle injoignable, délai dépassé ou réponse
    inutilisable. Le document est alors coupé comme avant (FR-010).
- **`Qualification(model, recall, fidelity, anchors, inventions, cases, missed, date,
  fingerprint, origin)`** :
  - `origin` vaut `SHIPPED` ou `LOCAL` ;
  - `verdict(currentFingerprint)` rend `QUALIFIED`, `NOT_RELIABLE` ou `STALE`.
- **`QualificationThresholds`** : rappel ≥ 0,95, fidélité = 1,0, inventions = 0.

## Application

- **`ExploreKnowledge`** : `apply(ProjectKnowledge, Demand)` rend `ProjectKnowledge`. Il prend les
  explorations du cache, sinon les lance en parallèle (R5), puis remplace les entrées.
- **`ExplorationModel`** : `resolve()` rend `Resolved(modelId, capacity, fallback, reason)`.
  - `reason` vaut `CHOSEN`, `NOT_SET`, `UNAVAILABLE` ou `NOT_QUALIFIED`.
- **`ManageExplorationModel`** : lit l'état des modèles disponibles, avec leur qualification et
  leur verdict, et enregistre le choix. Il refuse un modèle non qualifié (`NOT_QUALIFIED`, 422).
- **`QualifyModel`** : la qualification locale, une à la fois, avec sa progression publiée.

## Ports

- **`LlmClient.exploreDocument(ExplorationPrompt, String modelId)`** rend `RenderedPassages`.
- **`ExplorationCache`** : `find(key)` et `save(key, exploration)`.
- **`QualificationStore`** : les qualifications livrées et locales, avec `saveLocal`.

## Règles d'état

```text
Document sélectionné (SelectKnowledge) :
  tient dans sa part ─► transmis entier (inchangé)
  coupé ou sans place, opération qui rédige ─► ExplorationRequest
  coupé ou sans place, autre opération (questions, push) ─► coupé comme avant

ExplorationRequest (ExploreKnowledge) :
  clé dans le cache ─► EXPLORED réutilisée (reused = true)
  sinon exploration :
    passages vérifiés ≥ 1 ─► EXPLORED, gardée dans le cache
    aucun passage, ou tous écartés ─► NOTHING, gardée dans le cache
    échec ou délai ─► FAILED, non gardée ; le document est coupé comme avant

Modèle d'exploration :
  réglé, disponible, qualifié (empreinte en vigueur) ─► ce modèle
  sinon ─► modèle de la génération (NOT_SET | UNAVAILABLE | NOT_QUALIFIED)
```

## `KnowledgeSelection.explorations` (version)

| Champ | Type | Règle |
|---|---|---|
| `ref`, `title` | `String` | document |
| `model` | `String` | modèle utilisé |
| `fallback` | `String`, nul | motif du repli, si repli |
| `outcome` | `EXPLORED`, `NOTHING` ou `FAILED` | |
| `passages`, `discarded`, `overflow` | `int` | |
| `reused` | `boolean` | |
| `reusedAt` | `Instant`, nul | |
| `failure` | `String`, nul | motif en vocabulaire métier |
