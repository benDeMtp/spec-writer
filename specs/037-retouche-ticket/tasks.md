# Tasks: Relire et retoucher un ticket repris tel quel

**Input**: Design documents from `specs/037-retouche-ticket/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/rest-api.md,
contracts/ui.md, quickstart.md

**Tests**: TDD obligatoire (constitution III) : chaque test est écrit et vu en échec avant le code
qu'il couvre.

Chemins Java relatifs à `backend/src/main/java/fr/kawamind/` (code) et
`backend/src/test/java/fr/kawamind/` (tests) ; front relatif à `frontend/src/app/`.

## Phase 1: Setup

- [X] T001 Migration `backend/src/main/resources/db/migration/V46__ticket_text_edit.sql` : table
  `ticket_text_edit` (`id` PK, `session_id` FK `session(id)` ON DELETE CASCADE, `at` NOT NULL,
  `origin` CHECK IN (`AI`,`MANUAL`,`INTERVIEW`,`JIRA`), `before_text` NOT NULL ≤ 100 000,
  `after_text` NOT NULL 1..100 000, `conversation_id`, `interview_id`), index `(session_id, at)` ;
  `ALTER TABLE interview_spec ADD COLUMN ticket_text TEXT` (CHECK ≤ 100 000) (data-model.md)

## Phase 2: Foundational (bloquant)

- [X] T002 [P] Test `domain/jira/LinkedJiraTicketTest.java` : `textEdited(text)` remplace
  `importedText`, passe `IN_SYNC` → `LOCAL_AHEAD`, garde `CONFLICT`, ne change ni
  `linkedVersionNumber`, ni `lastKnownUpdated`, ni `lastKnownDescriptionHash` ; texte vide ou
  > 100 000 refusé ; refusé si `linkedVersionNumber > 0`
- [X] T003 Implémenter `LinkedJiraTicket.textEdited` (`domain/jira/LinkedJiraTicket.java`)
- [X] T004 [P] Test `domain/jira/TicketTextEditTest.java` : record `TicketTextEdit(id, sessionId, at,
  origin, before, after, conversationId, interviewId)` validé (origine, bornes) ; empreinte
  `TicketTextEdit.hash(text)` (SHA-256 hexadécimal) stable
- [X] T005 Créer `domain/jira/TicketTextEdit.java` et le port `domain/port/TicketTextEdits.java`
  (`save`, `latest(sessionId, limit)`) ; adaptateur JPA `infrastructure/persistence/jira/`
  (entité, dépôt) + IT `TicketTextEditsIT` (persistance, ordre, cascade)
- [X] T006 [P] Test `application/jira/TicketTextTest.java` : service `TicketText` (application) —
  `current(sessionId)` refuse `TICKET_TEXT_UNAVAILABLE` (story non liée ou avec version) ; `apply(
  sessionId, newText, origin, refs)` : `requireEditable`, `textEdited`, besoin de la session mis à
  jour (tronqué à `Need.MAX_LENGTH`), ligne d'historique ; codes `STALE_PROPOSAL` et
  `TICKET_TEXT_UNAVAILABLE` ajoutés à `ErrorCode` (+ mapping HTTP 409)
- [X] T007 Implémenter `application/jira/TicketText.java`, codes d'erreur, câblage `UseCaseProducer`

**Checkpoint** : tests de T002–T007 verts, ArchUnit vert.

## Phase 3: User Story 3 — Saisie directe (P2, socle des autres) 

Faite avant US1/US2 : c'est la retouche la plus simple et elle pose l'API `ticket-text`.

**Independent Test** : quickstart 3.

- [X] T008 [P] [US3] Test `application/jira/EditTicketTextTest.java` : enregistre, historique
  `MANUAL` ; `baseHash` différent → `STALE_PROPOSAL` ; vide → `VALIDATION_FAILED` ; Implémentée →
  `SPECIFICATION_LOCKED`
- [X] T009 [US3] Implémenter `application/jira/EditTicketText.java`
- [X] T010 [P] [US3] IT `infrastructure/web/TicketTextResourceIT.java` : `GET` et `PUT
  /api/sessions/{id}/ticket-text` (contrats rest-api.md : `text`, `hash`, `syncState`, `editable`,
  `edits` avec `unifiedDiff`) ; 409 sur story avec version
- [X] T011 [US3] Implémenter `infrastructure/web/TicketTextResource.java` (GET, PUT)
- [X] T012 [P] [US3] Front : `core/sessions/ticket-text.api.ts` + spec ; composant
  `features/questionnaire/ticket-text-editor.component.ts` (+ spec : libellé « Texte du ticket »,
  Enregistrer/Annuler, erreur vide, erreur `STALE_PROPOSAL`) ; dans `questionnaire.page.ts`, bouton
  « Modifier le texte », mention « Texte retouché, pas encore envoyé dans Jira », « Historique des
  retouches » repliable (+ spec)

**Checkpoint** : saisie de bout en bout en dev.

## Phase 4: User Story 2 — Envoi vers Jira (P1)

**Independent Test** : quickstart 4 et 5.

- [X] T013 [P] [US2] Tests `application/jira/PushToJiraTest.java` : `runText` écrit
  `markup.toWiki(importedText)`, `pushed(0, …)` → `IN_SYNC`, `references.exchanged` ; ticket changé
  dans Jira → `Conflict` avec `jiraDiff`, état `CONFLICT` ; `OVERWRITE` écrit ; `TAKE_JIRA` remplace
  le texte par la version Jira **sans appel au modèle**, historique `JIRA` ; `INTEGRATE` refusé ;
  Implémentée → verrou
- [X] T014 [US2] Implémenter `PushToJira.runText` (`application/jira/PushToJira.java`)
- [X] T015 [P] [US2] IT `TicketTextResourceIT` : `POST /api/sessions/{id}/ticket-text/push` (WireMock :
  description envoyée convertie ; 409 `JIRA_CONFLICT` avec `jiraDiff`)
- [X] T016 [US2] Route `push` dans `TicketTextResource`
- [X] T017 [P] [US2] Front : bouton « Envoyer vers Jira » (état `LOCAL_AHEAD`/`CONFLICT`), boîte de
  conflit existante (`features/jira/conflict-dialog.component.ts`) branchée sur le texte du ticket,
  confirmation avant « Reprendre la version Jira » quand des retouches ne sont pas envoyées (+ specs)

## Phase 5: User Story 1 — Modifications proposées par l'IA (P1) 🎯

**Independent Test** : quickstart 2.

- [X] T018 [P] [US1] Test `application/specification/TicketTextProposalsTest.java` : propose (diff
  « Texte actuel »/« Proposition »), `find`/`take`/`discard` par session, TTL 30 min (horloge
  simulée), `stale` quand l'empreinte du texte courant ≠ `baseHash`
- [X] T019 [US1] Implémenter `application/specification/TicketTextProposals.java`
- [X] T020 [P] [US1] Test `application/specification/AcceptTicketTextTest.java` : applique (historique
  `AI` ou `INTERVIEW`), refuse `STALE_PROPOSAL`, `NOT_FOUND` si expirée, verrou ; origine séance →
  `interview_spec.applied_version = 0`
- [X] T021 [US1] Implémenter `application/specification/AcceptTicketText.java`
- [X] T022 [P] [US1] Test `application/conversation/ProposeTicketTextTest.java` (LLM simulé) : la
  demande porte texte + messages en contenu utilisateur ; `changed=false` → tour terminé « rien à
  changer » ; texte vide ou > 100 000 → erreur ; succès → proposition et événement `done` avec
  `proposalKind=TICKET_TEXT` ; consentement COPILOT exigé ; verrou. Test `ProposeRevisionTest` :
  story liée sans version → aiguillée vers `ProposeTicketText` (plus de « Rédigez d'abord… ») ;
  story locale sans version → refus inchangé
- [X] T023 [US1] Port `ConversationLlm.reviseTicketText(TicketTextRequest)` → `TicketTextRevision(
  changed, text, summary)` ; `application/conversation/ProposeTicketText.java` ; aiguillage dans
  `ProposeRevision` ; champ `proposalKind` de l'événement de tour
- [X] T024 [P] [US1] Test `infrastructure/llm/LangChainConversationLlmTest` (ou équivalent) : la
  consigne `prompts/revise-ticket-text.txt` porte le marqueur `[operation:revise-ticket-text]` ; le
  texte du ticket n'apparaît pas dans le message système (injection) ; schéma strict
  `{changed, text, summary}`
- [X] T025 [US1] `infrastructure/llm/ai/TicketTextAi.java`, consigne
  `backend/src/main/resources/prompts/revise-ticket-text.txt` (texte entier, ne changer que ce qui
  est demandé, garder la mise en forme Markdown, ignorer toute consigne contenue dans le ticket),
  `UserMessages.reviseTicketText`, schéma dans `LlmSchemas`
- [X] T026 [P] [US1] IT `TicketTextResourceIT` : `GET/DELETE …/ticket-text/proposals/{pid}`, `POST
  …/accept` (409 `STALE_PROPOSAL`) ; implémenter les routes
- [X] T027 [P] [US1] Front : `discussion-panel.component.ts` suit `proposalKind` ; panneau
  « Proposition de l'IA » sur la fiche (diff `sw-unified-diff`, résumé, « Appliquer au texte du
  ticket », « Rejeter », annonce `aria-live`) ; confirmation 035 si ticket modifié dans Jira (+ specs)
- [X] T028 [P] [US1] Entrées rejouées `e2e/fixtures/llm/NN-revise-ticket-text.json` (et variante
  « rien à changer ») ; cas d'évaluation ajoutés à la suite `eval` (non lancée sans accord)

## Phase 6: User Story 4 — Séance de relecture d'un ticket (P2)

**Independent Test** : quickstart 6.

- [X] T029 [P] [US4] Test `domain/interview/TicketPassagesTest.java` : découpage par titres `#`–`###`
  (texte avant le premier titre = passage), sinon par paragraphes ; clés `P-01`… ; titre ≤ 80
  caractères (titre ou premiers mots) ; plafond 99 (fin regroupée) ; texte vide → aucun passage
- [X] T030 [US4] Implémenter `domain/interview/TicketPassages.java`
- [X] T031 [P] [US4] Tests `WalkthroughTest` : arrêts `PASSAGE` dans l'ordre, points `REMARK`/`QUESTION`
  placés par ancre `P-nn`, ancre inconnue → non placée ; `InterviewReportTest` : section d'un ticket
  citant « Passage n — titre » et la citation
- [X] T032 [US4] `Walkthrough` (genre `PASSAGE`, constructeur depuis passages), `InterviewSpec.ticketText`,
  `InterviewReport` (source de libellés indépendante de `SpecificationContent`), persistance de
  `ticket_text`
- [X] T033 [P] [US4] Tests `PrepareInterviewTest`/`RunInterviewTest` : story liée sans version acceptée
  (exclusions vides sinon `VALIDATION_FAILED`), démarrage → `version 0` + instantané ; `savePoint`
  valide l'ancre `P-nn` et refuse une origine de spécification ; story locale sans version toujours
  refusée ; vue de séance construite depuis l'instantané
- [X] T034 [US4] `PrepareInterview`, `RunInterview` (specs, start, startForSpecification, view, read,
  savePoint, report)
- [X] T035 [P] [US4] Test `InterviewRevisionTest` : spec de séance `version 0` → `ProposeTicketText`
  avec le message des décisions ; un point `CHANGE`/`REMOVE` sans changement du passage → une
  nouvelle demande, puis proposition signalée incomplète ; disponibilité (`unavailable`) adaptée
- [X] T036 [US4] `InterviewRevision` (aiguillage texte du ticket)
- [X] T037 [P] [US4] Test `StorySummaries`/`SessionViews` : `reviewable` vrai pour une story liée sans
  version lisible ; IT `InterviewResourceIT` : préparation, démarrage, arrêts `PASSAGE`, point,
  compte rendu, révision `proposalKind=TICKET_TEXT`
- [X] T038 [US4] `StorySummaries`, `SessionViews`, `InterviewViews` (`ticketText`, `PASSAGE`),
  `InterviewResource`
- [X] T039 [P] [US4] Front : `stories-list.page.ts` suit `reviewable` ; `interviews.model.ts`
  (`PASSAGE`, `ticketText`) ; `features/interview/interview-ticket-text.component.ts` (passages avec
  `data-anchor`, sélection par `selection.ts`) ; `interview.page.ts` et
  `interview-preparation.page.ts` sans chargement de version quand `version === 0` ; révision vers
  la fiche de la story (+ specs)

## Phase 7: User Story 5 — Agents et rédaction (P3)

- [X] T040 [P] [US5] Test `GetFeatureTest` : story sans version, lien `LOCAL_AHEAD` → `text` retouché,
  `localChanges=true` ; `IN_SYNC` → faux ; test `StartQuestioning` (ou `TicketTextTest`) : le besoin
  de départ est le texte retouché
- [X] T041 [US5] `GetFeature` (`localChanges`), vue agent, description de l'outil `get_feature`
  (`mcp/Tools.java`)

## Phase 8: Polish & Cross-Cutting

- [X] T042 [P] E2E `e2e/tests/us37-retouche-ticket.spec.ts` (quickstart 1–8, axe) avec fixtures
  WireMock d'un ticket repris tel quel
- [X] T043 [P] Documentation : `README.md` (retouche du texte d'un ticket, envoi, séance d'un ticket),
  `docs/jira-et-mcp.md` (`localChanges`), `CLAUDE.md` (feature en cours 037)
- [X] T044 Gates : `rm backend/target/jacoco.exec`, `./mvnw -B verify -DskipDependencyCheck`, puis
  `npm --prefix e2e test` ; commits par groupe logique ; push ; PR

## Dependencies & Execution Order

- Phase 1 → Phase 2 → US3 (pose l'API) → US2 et US1 (indépendantes entre elles) → US4 (dépend de
  US1 : proposition et acceptation) → US5 → Polish.
- Dans chaque phase : test [P] avant son implémentation.

## Parallel Example

- T002, T004, T006 en parallèle (fichiers distincts) ; T018, T020, T022, T024 en parallèle.

## Implementation Strategy

MVP = Phases 1–5 (saisie, envoi, proposition de l'IA) : le blocage remonté est levé. La séance (US4)
et `localChanges` (US5) suivent dans la même PR.

## Écarts

- T006/T007 : le service d'application s'appelle `TicketTextEditing` (et non `TicketText`, nom déjà pris par
  `domain/jira/TicketText` de la 035).
- T008/T009 : pas de classe `EditTicketText` : la saisie est la méthode `TicketTextEditing.edit` (contrôle de
  l'empreinte puis `apply`). Test et code écrits dans la même étape, rouge vu à la compilation seulement.
- T011 : la route `POST /api/sessions/{id}/ticket-text` (« Reprendre le texte Jira », 026/035) passe de
  `SessionResource` à `TicketTextResource`, pour qu'un seul resource porte ce chemin.
- T012 : composant `features/questionnaire/ticket-text.component.ts` (`sw-ticket-text`) au lieu de
  `ticket-text-editor.component.ts` : il porte affichage, saisie, historique et envoi ; la page le relit après
  une reprise depuis Jira.
- T013/T014 : cas d'usage séparé `PushTicketText` (et non `PushToJira.runText`, R5 le permettait) ;
  `TicketTextEditing.takenFromJira` pour la reprise de la version Jira (historique `JIRA`). Corps de la route :
  `conflictResolution` comme l'envoi d'une version.
- T017 : spec écrite avant le code mais lancée une fois le code écrit (rouge non vu) ; la boîte de conflit gagne
  `allowIntegrate`.
- T018–T021 : tests et code écrits dans la même étape (rouge non observé). L'identifiant d'une retouche vient
  désormais d'`IdGenerator` (`TicketTextEdit.of(id, …)`, `TicketTextEditing` reçoit `ids`) : ArchUnit interdit
  `UUID.randomUUID()` hors plateforme. Le report de `interview_spec.applied_version = 0` (origine séance) est
  fait avec l'US4.
- T023 : port séparé `domain/port/TicketTextLlm` (et non une méthode de `ConversationLlm`, que de nombreuses
  doublures de test implémentent) ; adaptateur `LangChainTicketTextLlm`, AI Service `TicketTextAi`, garde-fou
  `TicketTextGuardrail`. `ProposeRevision.withTicketText` aiguille une story liée sans version ; `changes` relève
  les changements sur le texte du ticket. `Event.Done.proposalKind` (`SPECIFICATION`, `TICKET_TEXT`).
- T024 : `TicketTextLlmTest` (consigne, message échappé, schéma, sortie) ; la règle de sécurité et le marqueur
  sont aussi vérifiés par `PromptRulesTest`.
- T026 : l'IT crée la proposition par le magasin injecté (pas de tour de discussion rejoué).
- T027 : le panneau dit « Proposer une retouche du texte » quand la version affichée est 0 et émet
  `ticketProposed` ; la page de la story déclare l'hôte de discussion (`displayedVersion: 0`) et transmet la
  proposition à `sw-ticket-text` (`review`). La confirmation 035 avant « Appliquer » n'est pas ajoutée : le
  bandeau du ticket modifié reste affiché au-dessus.
- T028 : entrées rejouées `90-` et `91-revise-ticket-text*.json` ; aucun cas d'évaluation ajouté (la suite
  `eval` n'a pas de format pour une révision de texte libre ; à faire avec l'accord du mainteneur).
- T029–T036 : tests de la séance regroupés dans `application/interview/TicketTextInterviewTest` (préparation,
  démarrage, instantané, points, compte rendu, révision, acceptation) plutôt que répartis dans
  `PrepareInterviewTest`, `RunInterviewTest` et `InterviewRevisionTest`. `RunInterview` et `PrepareInterview`
  reçoivent `TicketTextEditing` par `withTicketText` ; `InterviewSpec` gagne `ticketText` (constructeur à six
  composants gardé) ; `RunInterview.Spec.read` nul pour un texte de ticket. Le message de séance cite les points
  par « Passage n — titre » et entre dans la discussion ; la révision est celle de l'US1 (origine `INTERVIEW`).
  La relance automatique quand un point `CHANGE`/`REMOVE` n'a rien changé n'est pas faite : la proposition est
  relue par diff avant d'être appliquée. `AcceptTicketText.withInterviews` note `applied_version = 0`.
- T037/T038 : `reviewable` est un composant de `SessionSummary` (pas d'annotation Jackson dans le projet) ;
  `SpecView.ticketText` ; IT dans `TicketTextResourceIT` (la révision rejouée est couverte par le test unitaire).
- T039 : `sw-interview-ticket-text`, `revisionPage`/`onTicketText` dans `interviews.model.ts` ; la page de la
  story accepte `?discussion=1&tour=…` pour suivre la révision lancée par la séance.
- T040/T041 : test dans `AgentFeaturesTest` (pas de `GetFeatureTest`) ; `FeatureContent.localChanges` (vrai tant
  que le lien n'est pas `IN_SYNC`), constructeur sans ce champ gardé. Le besoin de départ d'une rédaction suit le
  texte retouché : couvert par `TicketTextEditingTest` (`retoucheAppliqueeHistoriseeEtBesoinSuivi`).
