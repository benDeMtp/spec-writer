# Implementation Plan: L'agent disponible sur tous les écrans

**Branch**: `feature/031-agent-partout` | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/028-agent-partout/spec.md`

## Summary

- **Panneau de l'agent dans la coquille (US1)** : `sw-agent-panel` dans `app.ts`, colonne de
  droite réglable, chargée à la demande (`@defer`), état et largeur gardés sur le poste. Il est
  par-dessus l'écran sous 1 100 px, et masqué en présentation de séance, au premier lancement et
  sur la vue plein écran (R1).
- **Contexte d'écran (US2)** : les pages story, version et ticket Jira déclarent ce qu'elles
  montrent (`AgentContext`). Le panneau affiche le libellé (`GET /api/screen-context`) et
  l'envoie comme référence avec la question. Le serveur résout le contenu (`ResolveScreenContext`),
  le met en tête des sources et garde la trace sur le message (V39). L'agent est prévenu par
  `AgentRequest.about` (R2–R5).
- **Une conversation par story (US3, Q1-A)** : la discussion 011 devient la conversation de la
  story, ouverte aussi sans version. Le store du panneau choisit la conversation affichée selon
  l'écran (R6, R7). L'historique est dans le panneau.
- **Discussion d'une spécification dans le panneau (US4)** : la colonne de discussion de la page
  de spécification disparaît. « Proposer une nouvelle version » passe dans le panneau, et la
  relecture par différences reste à côté du document (R8).
- **Vue plein écran (Q2-A)** : `/conversation` reste, quitte le menu, et se rejoint par
  « Agrandir » (R9).
- **Accueil (US5)** : la question part dans le panneau (R10).

## Technical Context

**Language/Version**: Java 25 (Quarkus 4.0.1), TypeScript (Angular 22)

**Primary Dependencies**: Quarkus REST, Hibernate ORM (SQLite natif), Flyway,
quarkus-langchain4j ; Angular (signals, `@defer`), CDK a11y (`cdkTrapFocus`)

**Storage**: SQLite, migration V39 (trois colonnes de `conversation_message`)

**Testing**: JUnit 5 + AssertJ, `@QuarkusTest`, Vitest, Playwright + rejeu LLM, évaluation LLM
(`-Peval`, vrai Copilot)

**Target Platform**: outil local (macOS, Windows, Linux), navigateur

**Project Type**: application web locale (backend + frontend)

**Performance Goals**: libellé du contexte < 200 ms (lecture locale) ; ouverture du panneau sans
délai perceptible après le premier chargement de son morceau

**Constraints**:
- bundle initial ≤ 500 ko (il est à 499,75 ko) : tout le panneau doit être chargé à la demande ;
- architecture hexagonale vérifiée par ArchUnit ;
- RGAA / axe sans violation ;
- aucun contenu d'objet accepté depuis le navigateur.

**Scale/Scope**: côté backend, un cas d'usage (contexte), deux modifiés (Converse, DiscussSpecification),
une migration et une route. Côté front, un composant de coquille, deux services, la page de
spécification allégée, la vue plein écran, l'accueil, le menu et la visite. Il faut aussi des E2E
et un cas d'évaluation.

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | L'agent est là où l'on travaille, sait ce qu'on regarde, et le dit avant l'envoi. Clavier et lecteur d'écran sont prévus (R11). ✅ |
| II. Scénarios structurés et traçables | Chaque question garde le contexte avec lequel elle est partie. La proposition de version reste relue par différences. ✅ |
| III. Test-First | `ScreenRef`, `ResolveScreenContext`, `Converse` avec contexte et `DiscussSpecification` sans version sont testés avant le code ; le store du panneau aussi (Vitest). ✅ |
| IV. Tests de bout en bout et évaluation | Un nouvel E2E us28 et des E2E adaptés ; la consigne de l'agent change, donc l'évaluation est relancée, avec un cas « cette version » (R5). ✅ |
| Sécurité, confidentialité | Le contexte part vers Copilot comme les autres sources, sous le consentement existant. Il est résolu côté serveur, limité au projet et au périmètre Jira (024). ✅ |

Aucune violation : pas de tableau de complexité.

## Project Structure

### Documentation (this feature)

```text
specs/028-agent-partout/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/rest-api.md
├── contracts/ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/resources/db/migration/V39__conversation_message_context.sql
backend/src/main/resources/prompts/converse-agent*            # phrase « ce que l'utilisateur regarde »
backend/src/main/java/fr/kawamind/
├── domain/conversation/ScreenRef.java, ScreenKind.java, ContextTrace.java   # nouveaux
├── domain/conversation/ConversationMessage.java               # + context
├── application/conversation/ResolveScreenContext.java          # nouveau (R5)
├── application/conversation/DiscussionSources.java             # version donnée
├── application/conversation/Converse.java                      # send(..., ScreenRef), sources, trace, plus de verrou à l'envoi
├── application/conversation/DiscussSpecification.java          # sans version, « Story : »
├── application/conversation/ManageConversations.java           # MessageView.context
├── domain/port/ConversationLlm.java                            # About
├── infrastructure/llm/ai/…                                     # about → consigne
├── infrastructure/persistence/…ConversationMessage…             # colonnes V39
├── infrastructure/web/ConversationResource.java                # MessageInput.context
├── infrastructure/web/ScreenContextResource.java               # nouveau
├── infrastructure/web/SpecificationDiscussionResource.java     # sans version
└── infrastructure/config/UseCaseProducer.java

backend/src/test/resources/eval/…                               # cas « cette version »

frontend/src/app/
├── core/agent/agent-context.ts, agent-panel.store.ts           # nouveaux
├── features/agent/agent-panel.component.ts                     # nouveau (fil, contexte, historique, barre de discussion)
├── app.ts                                                      # bouton, colonne, @defer
├── features/specification/specification.page.ts                # colonne retirée, proposition par le store
├── features/specification/discussion-panel.component.ts        # fondu dans le panneau
├── features/session/…, features/jira-issues/item-detail…       # déclarent leur contexte
├── features/conversation/conversation.page.ts                  # « Réduire », hors menu
├── features/conversation/conversation-thread.component.ts      # contexte des questions, envoi avec contexte
├── features/home/home.page.ts                                  # ask → panneau
├── features/shell/nav.ts, main-nav                             # menu Accueil / Stories
└── core/tour/tour-stops.ts                                     # arrêt « agent »

e2e/tests/us28-agent-partout.spec.ts, e2e/fixtures/llm/28-*.json
```

**Structure Decision**: structure existante. Le panneau est une feature front (`features/agent`)
chargée par la coquille ; son état est dans `core/agent`.

## Risques

1. **Page de spécification** (R8) : la colonne de discussion est branchée par des sorties de
   composant dans une page de 1 800 lignes. Mitigation : le store remplace les sorties une à une ;
   les E2E us14 doivent rester verts avant toute autre étape.
2. **Bundle initial** : la moindre importation statique du fil dans la coquille dépasse le seuil.
   Mitigation : `@defer`, et la taille est vérifiée à chaque build du front.
3. **Évaluation LLM** : la consigne change, donc l'évaluation doit être relancée avec le vrai
   Copilot, ce qui consomme des crédits. Elle est faite avec l'accord du mainteneur, avant le
   commit final.
4. **Story implémentée** : autoriser les questions change une règle de la 011. Les tests et le
   contrat de la 011 qui attendent `SPECIFICATION_LOCKED` à l'envoi sont ajustés, et la
   proposition reste refusée.
