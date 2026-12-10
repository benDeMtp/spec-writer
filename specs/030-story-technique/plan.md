# Implementation Plan: Story fonctionnelle ou technique

**Branch**: `feature/033-story-technique` | **Date**: 2026-12-08 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/030-story-technique/spec.md`

## Summary

- **Nature (US2)** : `StoryNature { FUNCTIONAL, TECHNICAL }` sur le record `Session`, colonne
  `session.nature` (V41, défaut FUNCTIONAL). Elle est choisie sur la page Besoin, proposée à
  l'import Jira d'après une liste de types techniques réglable par projet, et changée en un clic
  depuis la story (`PUT /api/sessions/{id}/nature`) (R2, R10, R11).
- **Validation selon la nature (US1, US3)** :
  - `TraceabilityValidator`, `ScenarioStructureValidator` et `IdentifierAssigner` sont
    paramétrés par la nature.
  - En TECHNICAL : zéro use case accepté. Les scénarios sans use case deviennent des cas
    d'acceptation de la spécification (`SC-00-nn`, `useCaseCode` nul). `Discussion.missing` ne
    redemande plus les use cases retirés (R3).
  - Une story fonctionnelle sans use case est refusée avec `USE_CASE_REQUIRED`, qui suggère de la
    passer en technique (R4).
  - Les raisons du refus sont écrites au journal (R5).
- **Rédaction selon la nature (US1)** :
  - Le bloc `<nature-story>` est ajouté aux cinq opérations de rédaction, avec la compétence
    partagée `nature-story` (R6).
  - Le schéma ne change pas : une story vide vaut absence, grâce au prérequis de la PR #36.
  - L'empreinte de génération tient compte de la nature technique (R7).
- **Suite de l'outil (US4)** :
  - Le rendu Markdown et la page Spécification n'affichent plus de rubrique vide, et montrent les
    « Cas d'acceptation » (R8).
  - Une story sans use case ni module obtient des tâches de base `NONE` (R9).
  - La nature est donnée aux vues, à la passerelle MCP et à l'agent (R12).
- **Constitution** : amendement MINOR du principe II, version 2.1.0 (R1), approuvé par le
  mainteneur avant l'implémentation.

## Technical Context

**Language/Version**: Java 25 (Quarkus 4.0.1), TypeScript (Angular 22)

**Primary Dependencies**: Quarkus REST, Hibernate ORM (SQLite), Flyway, quarkus-langchain4j,
REST Client Jira ; Angular signals, CDK, Angular Material

**Storage**: SQLite, migration V41 :
- `session.nature` ;
- `project_technical_issue_type` ;
- le contenu des versions reste en JSON, sans migration de données.

**Testing**: JUnit 5 + AssertJ, `@QuarkusTest` (+ WireMock Jira), Vitest, Playwright + rejeu
LLM, golden set rejoué (`GoldenSetIT`), évaluation LLM (`-Peval`)

**Target Platform**: outil local, navigateur

**Project Type**: application web locale (backend + frontend)

**Performance Goals**: rien de nouveau. La nature est lue avec la session, sans requête de plus.
`issuetype` s'ajoute à la lecture du ticket déjà faite à l'import.

**Constraints**:
- architecture hexagonale (ArchUnit) ;
- bundle initial ≤ 500 ko ;
- RGAA / axe ;
- grammaire de révision de Copilot déjà proche de sa limite : schéma inchangé ;
- empreintes fonctionnelles inchangées.

**Scale/Scope**:
- Backend :
  - une enum, un réglage par projet (port, cas d'usage, ressource) et un cas d'usage
    `ChangeStoryNature` ;
  - trois validateurs et `DraftValidation` ;
  - cinq demandes LLM et `UserMessages`, cinq consignes, deux compétences ;
  - le schéma `TASKS` ;
  - `MarkdownRenderer`, `ProposeTasks`, `TaskProposal`, `GetFeature` et `ResolveScreenContext`.
- Front :
  - badge, filtre, menu de nature, choix sur la page Besoin, rubrique de réglages ;
  - rendu de la page Spécification ;
  - bouton « Passer en story technique » du panneau de discussion.
- Tests et évaluation : un E2E (us30), un golden case et un cas d'évaluation de discussion.

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | La nature a un défaut sûr (fonctionnelle) et se dit en un clic. L'échec d'une story fonctionnelle sans use case dit quoi faire et offre l'action. Le passage en fonctionnelle prévient de ses effets. ✅ |
| II. Scénarios structurés et traçables | ⚠️ Pour une story technique, des scénarios ne sont pas rattachés à un use case et zéro use case est permis. Cela demande un **amendement MINOR (R1)** à faire approuver par le mainteneur. Contrôle de structure, sources, hypothèses marquées, distinction des exigences et export Markdown sont gardés pour les deux natures. ✅ après approbation |
| III. Test-First | Validateurs par nature, assignation `SC-00-nn`, `DraftValidation` (journal, `USE_CASE_REQUIRED`, `missing`), rendu Markdown, tâches `REQUIREMENTS`, réglage et import : tous testés avant le code. Le golden set gagne un cas technique. ✅ |
| IV. E2E et évaluation | Nouvel E2E us30. Les consignes changent, donc l'évaluation est relancée (accord du mainteneur). Les seuils fonctionnels ne changent pas (SC-003). ✅ |
| V. Sécurité | Aucun accès nouveau. `issuetype` est un champ de plus sur la lecture existante. La nature est une donnée produite par le code, jamais par le texte de l'utilisateur. Le journal ne contient que des codes et des libellés de règle (R5). ✅ |

**Amendement requis** : principe II, texte proposé en R1. Il sera appliqué à
`.specify/memory/constitution.md` (version 2.1.0, rapport d'impact en tête) dans la première
tâche, une fois approuvé.

## Project Structure

### Documentation (this feature)

```text
specs/030-story-technique/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/rest-api.md
├── contracts/llm-output.md
├── contracts/ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
.specify/memory/constitution.md                                      # amendement II (2.1.0)
backend/src/main/resources/db/migration/V41__story_nature.sql
backend/src/main/resources/prompts/{generate-specification,edit-specification,merge-conflict,
    structure-imported-text,revise-specification,propose-tasks}.txt
backend/src/main/resources/prompts/skills/{nature-story.md (nouveau), redaction-story.md}
backend/src/main/java/fr/kawamind/
├── domain/session/StoryNature, Session (nature, withNature)
├── domain/specification/TraceabilityValidator, IdentifierAssigner, MarkdownRenderer, InputFingerprint
├── domain/scenario/ScenarioStructureValidator
├── domain/llm/GenerationRequest, EditRequest, MergeRequest, StructureImportRequest; domain/port/ConversationLlm (ReviseRequest)
├── domain/task/TaskProposalRequest (REQUIREMENTS), TaskProposal
├── domain/jira/JiraIssue (issueType); domain/port/TechnicalIssueTypes
├── domain/error/ErrorCode (USE_CASE_REQUIRED)
├── application/specification/DraftValidation, GenerateSpecification, ProposeAiEdit
├── application/jira/ImportJiraIssue, PushToJira; application/conversation/ProposeRevision, ResolveScreenContext
├── application/session/StartSession, ChangeStoryNature (nouveau)
├── application/project/ManageTechnicalIssueTypes (nouveau); application/task/ProposeTasks; application/agent/GetFeature
├── infrastructure/llm/UserMessages, LlmSchemas (TASKS), ai/LlmOutputs (tasks), ai/guardrails/TasksGuardrail
├── infrastructure/jira/JiraRestClient (issuetype)
├── infrastructure/persistence/session/SessionEntity, SessionJpaRepository; persistence/project/SqliteTechnicalIssueTypes
├── infrastructure/web/SessionResource (nature, PUT nature), SessionViews, TechnicalIssueTypesResource (nouveau)
└── infrastructure/config/UseCaseProducer

frontend/src/app/
├── core/sessions/sessions.model.ts, sessions.api.ts (nature, setNature)
├── core/projects/technical-issue-types.api.ts (nouveau)
├── shared/ui/story-nature.component.ts (badge et menu, nouveau)
├── features/need/need.page.ts, features/home/home.page.ts, features/stories/stories-list.page.ts
├── features/specification/specification.page.ts, discussion-panel.component.ts
├── features/interview/interview-document.component.ts (libellé « Cas d'acceptation »)
└── features/project-settings/technical-issue-types.component.ts (nouveau), project-settings.page.ts

backend/src/test/resources/golden/08-migration-technique/, backend/src/test/resources/eval/discussion/…
e2e/tests/us30-story-technique.spec.ts, e2e/fixtures/llm/30-*.json
```

**Structure Decision**: structure existante. La nature appartient au sous-domaine `session`. Les
règles par nature restent dans les validateurs du domaine `specification`, sans nouveau
sous-domaine.

## Risques

1. **Prérequis PR #36** : sans le correctif « story vide = absente », toute rédaction technique
   échoue. Mitigation : fusionner la PR #36 avant l'implémentation, ou rebaser cette branche
   dessus.
2. **Le modèle ajoute quand même des use cases** sur une story technique, par habitude des
   consignes. Mitigation : compétence explicite, golden case et métrique
   `technicalNoInventedUseCase` dans l'évaluation.
3. **`useCaseIndex: -1` mal compris** par le modèle pour une story fonctionnelle. Mitigation : la
   violation est redemandée avec une correction explicite. L'évaluation fonctionnelle
   (`scenarioStructure`) détecte un recul.
4. **Ordre des fixtures rejouées** : le premier fichier qui correspond l'emporte. Mitigation :
   fixtures `30-*` clées sur `<nature-story>TECHNICAL` plus un fragment de besoin propre.
5. **Évaluation LLM** : cinq consignes changent, d'où une relance complète avec le vrai Copilot
   (environ 50 min, crédits), avec l'accord du mainteneur.
6. **Constitution** : sans approbation de l'amendement, le chantier s'arrête après le plan.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| Principe II : scénario sans use case, zéro use case (stories techniques) | Les stories techniques n'ont pas de cas d'usage. L'obligation fait inventer des use cases et bloque la révision demandée. | Une dérogation ponctuelle ne couvre pas une règle violée à chaque story technique. D'où un amendement (R1). |
