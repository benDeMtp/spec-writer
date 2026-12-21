# Implementation Plan: Relire et retoucher un ticket repris tel quel

**Branch**: `feature/040-ticket-tel-quel-retouche` | **Date**: 2026-12-21 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/037-retouche-ticket/spec.md`

## Summary

Le texte d'une story liée pas encore rédigée (`LinkedJiraTicket.importedText`) devient un document de
travail : retouché à la main (`EditTicketText`), par l'IA dans la discussion (`ProposeTicketText`,
nouvelle opération `revise-ticket-text`, proposition par diff acceptée par `AcceptTicketText`), ou
en séance de relecture (021) parcourue passage par passage ; chaque retouche est historisée
(`ticket_text_edit`, V46), passe le lien en `LOCAL_AHEAD` et s'envoie dans Jira par le chemin sans
version de `PushToJira` (conflit et diff de la 035). La story reste « pas encore rédigée » ; agents,
conversation et rédaction lisent déjà `importedText` (research R1).

## Technical Context

**Language/Version**: Java 25 (Mandrel), TypeScript (Angular 22)

**Primary Dependencies**: Quarkus 4, quarkus-langchain4j (AI Services), java-diff-utils (`TextDiff`),
Angular Material, ngx-markdown

**Storage**: SQLite + Flyway (V46 : `ticket_text_edit`, `interview_spec.ticket_text`)

**Testing**: JUnit 5 + AssertJ (unitaires domaine/application), `@QuarkusTest` IT avec WireMock,
ArchUnit, Vitest (front), Playwright E2E avec LLM rejoué

**Target Platform**: application locale (jar Quarkus + navigateur)

**Project Type**: web (backend + frontend)

**Performance Goals**: retouche manuelle et envoi en moins d'une minute de bout en bout (SC-002) ;
aucune lecture Jira supplémentaire hors envoi

**Constraints**: texte ≤ 100 000 caractères ; propositions en mémoire (TTL 30 min) ; aucun appel au
modèle pour la saisie, l'envoi et la reprise de la version Jira

**Scale/Scope**: une story à la fois ; ≤ 99 passages par texte en séance ; historique lu par 50

## Constitution Check

| Principe | Vérification |
|---|---|
| I. Expérience guidée | Retouche sans passer par le questionnaire ; diff avant toute application ; messages métier (`STALE_PROPOSAL`, verrou) ; WCAG AA vérifié par axe. ✅ |
| II. Scénarios structurés | Aucun scénario produit : le texte du ticket reste un texte libre, hors spécification (FR-003). Rien n'est appliqué sans être vu en diff et accepté. Une spécification rédigée plus tard passe toujours les contrôles. ✅ |
| III. Test-First | Tests d'abord : `LinkedJiraTicket.textEdited`, `TicketPassages`, `EditTicketText`, `ProposeTicketText` (LLM simulé), `AcceptTicketText` (base périmée), `PushToJira.runText`, séance (`PrepareInterview`, `RunInterview`, `InterviewReport`), `GetFeature`. Couverture domaine/application par unitaires. ✅ |
| IV. E2E et évaluation | E2E `us37` (discussion, saisie, envoi, conflit, séance, agent). Nouvelle consigne `revise-ticket-text` : entrées rejouées + cas d'évaluation ; exécution réelle soumise à l'accord du mainteneur (crédits). ✅ |
| V. Sécurité | Texte du ticket et messages en contenu utilisateur, séparés de la consigne ; test d'injection ; textes bornés (100 000) ; rien du texte n'est journalisé ; aucun nouveau service tiers (Copilot et Jira déjà consentis). ✅ |

Complexité ajoutée : une table (historique, FR-006) et une colonne (instantané de séance) ; un
magasin de propositions séparé plutôt que d'élargir `ProposalStore` (R3). Aucun amendement requis.

**Re-check après conception** : inchangé ✅.

## Project Structure

### Documentation (this feature)

```text
specs/037-retouche-ticket/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── rest-api.md
│   └── ui.md
└── tasks.md            # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/java/fr/kawamind/
├── domain/jira/LinkedJiraTicket.java            # textEdited
├── domain/jira/TicketTextEdit.java              # nouveau (+ port TicketTextEdits)
├── domain/interview/TicketPassages.java         # nouveau
├── domain/interview/Walkthrough.java            # arrêts PASSAGE
├── domain/interview/InterviewSpec.java          # ticketText
├── domain/interview/InterviewReport.java        # libellés hors SpecificationContent
├── application/jira/EditTicketText.java         # nouveau
├── application/jira/PushToJira.java             # runText
├── application/conversation/ProposeRevision.java      # aiguillage sans version
├── application/conversation/ProposeTicketText.java    # nouveau
├── application/specification/TicketTextProposals.java # nouveau
├── application/specification/AcceptTicketText.java    # nouveau
├── application/interview/{PrepareInterview,RunInterview,InterviewRevision}.java
├── application/agent/GetFeature.java            # localChanges
├── infrastructure/llm/ai/TicketTextAi.java      # nouveau
├── infrastructure/llm/LangChainConversationLlm.java
├── infrastructure/persistence/jira/…            # entité + dépôt ticket_text_edit
├── infrastructure/web/TicketTextResource.java   # nouveau
├── infrastructure/web/{InterviewResource,InterviewViews,StorySummaries,SessionViews}.java
└── infrastructure/config/UseCaseProducer.java
backend/src/main/resources/
├── prompts/revise-ticket-text.txt               # nouveau
└── db/migration/V46__ticket_text_edit.sql       # nouveau
frontend/src/app/
├── core/sessions/ticket-text.api.ts             # nouveau
├── features/questionnaire/questionnaire.page.ts # actions, proposition, historique
├── features/questionnaire/ticket-text-editor.component.ts   # nouveau
├── features/specification/discussion-panel.component.ts     # proposalKind
├── features/stories/stories-list.page.ts        # reviewable
├── features/interview/interview-ticket-text.component.ts    # nouveau
└── features/interview/{interview.page,interview-preparation.page}.ts
e2e/
├── tests/us37-retouche-ticket.spec.ts
└── fixtures/llm/NN-revise-ticket-text*.json
```

**Structure Decision**: projet web existant (backend hexagonal + frontend Angular) ; aucune nouvelle
couche ni dépendance.

## Complexity Tracking

| Ajout | Pourquoi | Alternative plus simple écartée |
|---|---|---|
| Table `ticket_text_edit` | Historique consultable (FR-006), retour en arrière | Garder seulement le dernier texte : perd la trace des retouches de l'IA |
| `TicketTextProposals` séparé | Propositions de texte libre sans `SpecificationContent` | Élargir `ProposalStore.Proposal` : champs nuls et risque de régression sur la 011 |
