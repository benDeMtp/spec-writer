# Implementation Plan: Détection complète des ADR du projet

**Branch**: `feature/039-detection-adr` | **Date**: 2026-12-19 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/036-detection-adr/spec.md` (issue GitHub #46)

## Summary

Un ADR de la documentation est aussi reconnu à sa forme : une rubrique Décision et des marqueurs
(Contexte, Conséquences, Statut), un seul suffisant sous un menu Antora d'ADR. Le menu parent est lu
dans le HTML Antora déjà téléchargé. Les ADR versionnés dans les racines de sources (013) sont lus
par une nouvelle étape de l'indexation, « Sources du code », avec les filtres de la 013 (fichiers
sensibles, `.gitignore`, motifs d'exclusion). Un même ADR trouvé dans la documentation et dans les
sources est réuni en une entrée, dans la page des ADR, les compteurs et la sélection de la rédaction.

- Reconnaissance par la forme : R1.
- Menu Antora : R2.
- Lecture des ADR des sources : R3, R4.
- Étape d'indexation et réindexation ciblée : R5.
- Provenance et fiabilité : R6.
- Doublons : R7.
- Page des ADR : R8.

## Technical Context

**Language/Version** : Java 25 (Quarkus 4), TypeScript (Angular 22)

**Primary Dependencies** : existantes (Jsoup, `Sections`, `AdrParser`, `LocalSourceTree.Walk`,
`SourceExclusions`, `KnowledgeIndex`)

**Storage** : SQLite, aucune migration. Les ADR des sources sont des `knowledge_item` de kind `ADR`
à ref `src:<rootId>/<chemin>`, sans `source_id` ; l'état de la source « Sources du code » est une
ligne `source_sync` de clé `SOURCES`.

**Testing** : JUnit 5 et AssertJ, `@QuarkusTest` sous Maven, ArchUnit, Vitest, Playwright (`us36`)

**Target Platform** : outil local, navigateur

**Project Type** : application web locale

**Performance Goals** : la lecture des ADR des sources ne lit que les fichiers des dossiers d'ADR et
reste dans les limites de la 013 (`SourceTree.Limits.DEFAULT`).

**Constraints** :
- architecture hexagonale (nouveau port dans `domain/port`) ;
- FR-007 : mêmes filtres que l'analyse de périmètre, liens symboliques non suivis ;
- aucune consigne LLM modifiée ;
- RGAA et axe sur la page des ADR.

**Scale/Scope** :
- backend : `AdrParser` (forme, `.md`/`.adoc`, index et modèles), `Sections` (titres de rubriques
  AsciiDoc et Markdown), `AntoraReader` (menu), nouveau port `SourceAdrReader` et son adaptateur
  `LocalSourceAdrs`, étape `SOURCES` de `SynchronizeKnowledge`, `IndexationScope`, `IndexableSource`,
  `ProvenanceResolver`, domaine `AdrTwins`, `ListAdrs`, `KnowledgeQueries`, `SelectKnowledge` ;
- front : page des ADR (origine, emplacement, autre emplacement) ; choix « Sources du code » de la
  réindexation ;
- E2E `us36-detection-adr`.

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | La page des ADR dit d'où vient chaque ADR et réunit les doublons ; aucun nouveau réglage. ✅ |
| II. Scénarios structurés | La rédaction reçoit plus d'ADR, dans les mêmes conditions (004). ✅ |
| III. Test-First | Tests de `AdrParser`, `AntoraReader`, `LocalSourceAdrs`, `AdrTwins`, `SynchronizeKnowledge`, `ListAdrs`, `SelectKnowledge` d'abord. ✅ |
| IV. E2E et évaluation | E2E `us36`. Aucune consigne ni code de `infrastructure/llm` modifié : pas d'évaluation. ✅ |
| V. Sécurité | Lecture locale seulement, mêmes filtres que la 013 (fichiers sensibles jamais lus, liens non suivis, taille et nombre bornés) ; contenu gardé dans l'index local et transmis au modèle comme les autres ADR. La javadoc de `SourceRoot` (« jamais indexé ») est mise à jour : seuls les ADR le sont. ✅ |

Aucun amendement requis.

## Project Structure

### Documentation (this feature)

```text
specs/036-detection-adr/
├── plan.md, research.md, data-model.md, quickstart.md
├── contracts/rest-api.md, contracts/ui.md
└── tasks.md
```

### Source Code (repository root)

```text
backend/src/main/java/fr/kawamind/
├── domain/knowledge/AdrTwins.java (nouveau), AdrNumber.java
├── domain/port/SourceAdrReader.java (nouveau)
├── domain/sources/SourceRoot.java (javadoc)
├── application/knowledge/SynchronizeKnowledge.java, IndexationScope.java, IndexableSource.java,
│   IndexationProgress.java, ProvenanceResolver.java, ListAdrs.java, AdrList.java,
│   KnowledgeQueries.java, SelectKnowledge.java
├── infrastructure/docs/AdrParser.java, Sections.java, AntoraReader.java
├── infrastructure/sources/LocalSourceAdrs.java (nouveau), LocalSourceTree.java
└── infrastructure/config/UseCaseProducer.java
frontend/src/app/
├── features/project-knowledge/adrs.page.ts (+ spec)
└── core/projects/projects.model.ts
e2e/tests/us36-detection-adr.spec.ts ; e2e/fixtures/jira/__files/antora-adr/… ;
e2e/fixtures/sources/adr-demo/…
```

**Structure Decision** : les ADR des sources passent par le même découpage (`Sections.ofText`) que
les documents ; seule la lecture des fichiers est propre à la 013. Le dédoublonnage est une règle du
domaine, appliquée par les trois lecteurs de l'index (page, compteurs, sélection).

## Risques

1. **Faux positifs de la forme** : le seuil (Décision + deux marqueurs) est fixé par des tests sur
   des pages ordinaires qui contiennent « Décision », une FAQ et un compte rendu de réunion.
2. **Changement d'E2E existants** : le jeu `antora-knowledge` de `us8` ne contient aucune page qui
   devient un ADR ; `us36` a ses propres fixtures.
3. **Racine volumineuse** : seuls les dossiers d'ADR sont lus ; les autres dossiers sont parcourus
   sans lecture, dans les limites de la 013.
4. **Doublons mal réunis** : la clé exige le numéro et le titre normalisé quand le numéro existe ;
   deux séries de numérotation restent séparées.

## Complexity Tracking

Aucune violation.
