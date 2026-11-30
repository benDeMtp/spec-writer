# Contrat LLM : opération `explore-document` et outil `explore_document` (025)

## Opération `explore-document`

- Consigne : `backend/src/main/resources/prompts/explore-document.txt`, qui commence par
  `[operation:explore-document]`.
- Délai : `drafting` (600 s).
- Modèle : celui que rend `ExplorationModel.resolve()`, passé dans
  `ChatRequestParameters.modelName`.

### Message utilisateur

```xml
<demande>
  besoin, puis réponses du questionnaire (ou la question de l'agent)
</demande>
<document ref="docs:src-1/Regles.docx" titre="Règles de gestion" morceau="1/1">
  <section n="1" titre="Règles de gestion — Objet">…</section>
  <section n="2" titre="Règles de gestion — Conflits d'agenda">…</section>
</document>
```

Le contenu de la demande et du document est échappé selon le XML. Les sections suivent l'ordinal
de `Sections.ofText`, à partir de 0, en sautant les sections vides (`DocumentSections`). Les
bornes de longueur et de nombre sont vérifiées par `LlmOutputs.exploration`, pas dans le schéma
strict, déjà à sa limite.

### Sortie structurée (schéma strict)

```json
{
  "type": "object",
  "additionalProperties": false,
  "required": ["passages", "rienDePertinent"],
  "properties": {
    "passages": {
      "type": "array", "maxItems": 40,
      "items": {
        "type": "object", "additionalProperties": false,
        "required": ["section", "texte"],
        "properties": {
          "section": { "type": "integer", "minimum": 0 },
          "texte": { "type": "string", "minLength": 20, "maxLength": 3000 }
        }
      }
    },
    "rienDePertinent": { "type": "boolean" }
  }
}
```

### Rendu chez le hub

Une entrée explorée remplace le texte du document dans `<connaissance-projet>` :

```xml
<document ref="docs:src-1/Regles.docx" titre="Règles de gestion" designated lecture="extraction-ciblee">
  <provenance source="…" maj="2026-11-20" fiabilite="reference"/>
  <passage section="docs:src-1/Regles.docx#2" titre="Règles de gestion — Conflits d'agenda">texte pris dans la source</passage>
</document>
```

La consigne de génération gagne une phrase : un document en `lecture="extraction-ciblee"` n'est
connu que par ses passages. Ce qui n'y figure pas n'est pas « tronqué » : c'est un point ouvert.

## Outil `explore_document` (agent 010)

- `@Tool(name = "explore_document")`, paramètres :
  - `ref` : la référence d'un document ou d'une section (`docs:…`, `docs:…#n`, `joint:…`) ;
  - `question` : de 3 à 500 caractères.
- Garde-fou : `SearchCap`. Un appel compte une étape (`SearchStep.MAX_STEPS`).
- Réponse : des sources numérotées, à la suite des recherches du tour.

  ```xml
  <source n="7" sorte="DOC_SECTION" ref="docs:…#2" titre="…">passage</source>
  ```

  Les passages reprennent le format des sources d'une recherche, sans attribut de plus.
- Documents acceptés : ceux d'un dossier synchronisé et les pages recomposées. Un document joint à
  la conversation n'est pas exploré par l'outil (refus « document introuvable »).

- Refus : `<exploration-refusee>document introuvable</exploration-refusee>`, ou bien
  `illisible`, `étapes épuisées`, `exploration impossible : <motif>`.

## Rejeu

- Les fixtures `e2e/fixtures/llm/*.json` utilisent `"operation": "explore-document"` et
  `userContains`, avec un fragment de la demande et un fragment du document.
