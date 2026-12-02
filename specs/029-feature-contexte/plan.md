# Implementation Plan: La feature comme contexte

**Branch**: `feature/032-feature-contexte` | **Date**: 2026-12-02 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/029-feature-contexte/spec.md`

## Summary

- **Retrouver la feature (US1)** : à l'ouverture d'une story, en arrière-plan.
  - L'Epic est lu par le lien d'Epic du ticket (« Epic Link », champ retrouvé par `/field`), à
    défaut par le parent Epic, en remontant d'une sous-tâche (R1).
  - La page vient des liens distants de l'Epic, puis des adresses de sa description (R2).
  - Elle est lue hors des racines indexées et gardée en cache par version (R3).
  - Le résultat va dans `story_feature` (V40) (R4, R7).
- **Montrer, choisir, écarter (US1, US3)** : un composant `sw-story-feature` sur les pages de la
  story. Plusieurs pages : aucune n'est retenue, l'utilisateur choisit (Q2-C). Un choix ou un
  écart l'emporte sur l'automatique (R10, R12).
- **Transmettre (US2)** :
  - Rédaction : place réservée dans `SelectKnowledge`, avant les documents désignés,
    `source="feature"`. Une page coupée est explorée (025) (R6).
  - Conversation : la feature de la story de la question, après l'écran (R9).
  - Fiabilité : `SourceOrigin.FEATURE`, « Référence » par défaut, réglable par projet (Q3-C, R5).
- **Tenir à jour (US4)** : la version de la page est vérifiée avant usage, au plus une fois par
  minute. Hors ligne, le cache sert, marqué non vérifié. Supprimée ou protégée, la page n'est
  plus transmise (R8).
- **Périmètre** : `JiraScope`, l'index, `ticket_link` et la passerelle MCP ne bougent pas (Q4-A,
  R11).

## Technical Context

**Language/Version**: Java 25 (Quarkus 4.0.1), TypeScript (Angular 22)

**Primary Dependencies**: Quarkus REST et REST Client (Jira, Confluence), Hibernate ORM
(SQLite), Flyway, quarkus-langchain4j ; Angular signals, CDK (dialog, a11y)

**Storage**: SQLite, migration V40. Elle crée `story_feature` et `feature_page`, reconstruit
`project_source_reliability` et ajoute `conversation_message.context_withdrawn`.

**Testing**: JUnit 5 + AssertJ, `@QuarkusTest` + WireMock (Jira, Confluence), Vitest,
Playwright + rejeu LLM, évaluation LLM (`-Peval`)

**Target Platform**: outil local, navigateur

**Project Type**: application web locale (backend + frontend)

**Performance Goals**: la story s'affiche sans attendre la feature (SC-007). La résolution
complète fait au plus 5 requêtes Jira et 2 Confluence. La vérification avant usage tient en une
requête légère, au plus une fois par minute et par page.

**Constraints**:
- architecture hexagonale (ArchUnit) ;
- bundle initial ≤ 500 ko : rien n'est ajouté à la coquille ;
- RGAA / axe ;
- lecture seule de Jira et de Confluence ;
- aucune requête sur le projet des features en dehors de l'Epic lu.

**Scale/Scope** :
- backend : un domaine (`domain/feature`), quatre cas d'usage, deux ports étendus, deux dépôts,
  une ressource REST, et des modifications de `SelectKnowledge`, `Converse`,
  `ResolveScreenContext`, `ReliabilitySettings` et de la consigne de l'agent ;
- front : un composant, une boîte de dialogue, un service, et la ligne de contexte du panneau ;
- un nouvel E2E et un cas d'évaluation.

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | La feature est retrouvée sans action et montrée avec sa provenance. Chaque échec est expliqué en une phrase, avec l'action suivante. Clavier et lecteur d'écran sont couverts (contracts/ui.md). ✅ |
| II. Traçabilité | La feature part avec sa source, sa version et sa fiabilité. Elle est citée comme les autres sources. Aucune page n'est retenue d'office quand il y a un doute (Q2-C). ✅ |
| III. Test-First | Domaine (états, règles du mode), résolution (WireMock : lien d'Epic, parent, sous-tâche, liens distants, description, plusieurs pages, 403/404), cache et version, place réservée, conversation : tous testés avant le code. ✅ |
| IV. E2E et évaluation | Nouvel E2E us29. Cas d'évaluation « réponse seulement dans la feature » ; la consigne change, donc l'évaluation est relancée. ✅ |
| V. Sécurité | Lecture seule, avec les accès déjà configurés. Le texte de la page part vers Copilot sous le consentement existant. Les adresses sont validées sur l'hôte Confluence configuré, et l'URL d'un lien distant n'est jamais suivie hors de cet hôte. Le texte de la page est traité comme donnée, jamais comme consigne (balises d'injection existantes). ✅ |

Aucune violation : pas de tableau de complexité.

## Project Structure

### Documentation (this feature)

```text
specs/029-feature-contexte/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/rest-api.md
├── contracts/external.md
├── contracts/ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/resources/db/migration/V40__story_feature.sql
backend/src/main/resources/prompts/converse-agent.txt               # source « feature »
backend/src/main/java/fr/kawamind/
├── domain/feature/StoryFeature, FeatureMode, FeatureState, FeatureReason, FeaturePageRef, FeaturePage
├── domain/knowledge/SourceOrigin (FEATURE), ReliabilitySettings (défaut REFERENCE), KnowledgeBudget (feature())
├── domain/conversation/ContextTrace (withdrawn)
├── domain/port/IssueTracker (epicOf, confluenceLinks), StoryFeatureRepository, FeaturePageRepository
├── application/feature/ResolveStoryFeature, ChooseStoryFeature, ReadFeaturePage, StoryFeatures
├── application/knowledge/SelectKnowledge                           # place réservée
├── application/conversation/Converse, ResolveScreenContext          # sources, libellé, sans contexte
├── infrastructure/jira/JiraApi (field, remotelink), JiraRestClient   # R1, R2
├── infrastructure/persistence/feature/…                            # entités et dépôts
├── infrastructure/web/StoryFeatureResource                         # GET/PUT /api/sessions/{id}/feature
├── infrastructure/web/ConversationResource                         # withoutContext
└── infrastructure/config/UseCaseProducer

frontend/src/app/
├── core/story-feature/story-feature.api.ts, story-feature.model.ts
├── features/story-feature/story-feature.component.ts, choose-feature.dialog.ts
├── features/questionnaire/…, features/specification/specification.page.ts   # composant placé
├── features/agent/agent-panel.component.ts, core/agent/agent-context.ts      # withoutContext
└── (réglages de fiabilité : génériques, rien à ajouter si la liste vient du serveur)

e2e/tests/us29-feature-contexte.spec.ts, e2e/fixtures/llm/29-*.json, e2e/wiremock/… (Epic, remotelink, page)
backend/src/test/resources/eval/… (cas feature)
```

**Structure Decision** : structure existante. La feature est un nouveau sous-domaine
(`feature`), lu par la connaissance et la conversation à travers le port `StoryFeatures`.

## Risques

1. **Champ « Epic Link »** : son identifiant change selon l'instance, et certaines instances en
   ont deux (anciens plug-ins). Mitigation : priorité à `schema.custom` ; en cas de doute, le
   premier ; le choix est noté dans le journal. Le parent sert de repli.
2. **Exploration d'une page hors index** : l'outil d'exploration de l'agent (025) et
   `ExploringKnowledge` attendent peut-être une référence de l'index. À vérifier en tout premier
   (T de recherche). Sinon, le texte complet est passé dans la demande d'exploration, comme pour
   un document @-mentionné non indexé.
3. **Reconstruction de `project_source_reliability`** : Flyway et SQLite, avec clé étrangère vers
   `project`. Mitigation : `PRAGMA foreign_keys` géré comme dans les migrations précédentes qui
   reconstruisent une table ; test de migration sur une base remplie.
4. **Évaluation LLM** : la consigne change, donc l'évaluation est relancée avec le vrai Copilot,
   avec l'accord du mainteneur, avant le commit final.
5. **Débit Jira** : une résolution par ouverture de story au plus toutes les 5 minutes, par
   `JiraThrottle`. La liste des stories ne déclenche rien.
