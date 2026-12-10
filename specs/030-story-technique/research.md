# Research: Story fonctionnelle ou technique

## R1 — Amendement de la constitution (principe II)

**Decision**: amender le principe II (version 2.0.0 → 2.1.0, MINOR) par l'ajout d'une règle
propre aux stories techniques, sans retirer celles des stories fonctionnelles. Texte proposé, à la
place de la puce « Chaque scénario DOIT être rattaché à un use case identifié… » :

> - Pour une story fonctionnelle, chaque scénario DOIT être rattaché à un use case identifié, et
>   chaque use case DOIT être rattaché au besoin initial ou à une réponse précise du questionnaire.
> - Pour une story technique, les use cases et l'énoncé de story sont facultatifs. Un cas
>   d'acceptation peut être rattaché à la spécification elle-même ; il passe le même contrôle de
>   structure. Un use case présent reste rattaché à sa source. Les autres règles de ce principe
>   (rien d'inventé, hypothèses marquées, exigences fonctionnelles et techniques distinguées,
>   reproductibilité, export Markdown) valent pour les deux natures.

**Rationale**: la traçabilité protège contre l'invention de comportements. Pour une story
technique, l'obligation de use case produit justement des use cases inventés. Le contrôle de
structure et le marquage des hypothèses restent la garantie.

**Alternatives considered**: dérogation justifiée dans le plan seulement (rejetée : la règle
serait violée en permanence, pas ponctuellement) ; MAJOR (rejetée : aucune règle existante n'est
retirée ni redéfinie de façon incompatible pour les stories fonctionnelles).

**Approbation** : requise du mainteneur avant `/speckit-implement` (gouvernance).

## R2 — Nom et place de la nature

**Decision**: enum de domaine `StoryNature { FUNCTIONAL, TECHNICAL }` dans `domain/session`,
champ `nature` du record `Session` (11 constructions, factories `start`, `imported`,
`importedAsIs` avec un paramètre de plus ; `withNature(nature, now)`). Colonne `session.nature`
(V41), `NOT NULL DEFAULT 'FUNCTIONAL'` avec CHECK : l'existant devient fonctionnel (FR-001).

**Rationale**: la nature est une propriété de la story, lue par toutes les rédactions ; la porter
sur `Session` évite une lecture séparée à chaque cas d'usage (contrairement à
`implementation_status`, tenu hors du record parce qu'il change sous l'action des agents).
`StoryNature` évite la confusion avec `Requirement.Category` (FUNCTIONAL/TECHNICAL des exigences).

**Alternatives considered**: colonne lue à part comme `implementation_status` (rejetée : à
passer à cinq cas d'usage de rédaction) ; nature portée par la version (rejetée par la spec :
nature de la story, FR-010).

## R3 — Règles de validation selon la nature

**Decision**: `TraceabilityValidator.validate(content, …, nature)` et
`ScenarioStructureValidator.validate(content, nature)` :
- FUNCTIONAL : inchangé (au moins un use case, scénario NOMINAL par use case, scénario rattaché à
  un use case existant).
- TECHNICAL : zéro use case accepté ; un use case présent garde ses règles (source, NOMINAL) ; un
  scénario sans use case est un **cas d'acceptation de la spécification** : `useCaseCode` nul,
  code `SC-00-nn` (le motif `SC-\d{2}-\d{2}` est gardé, `00` = rattaché à la spécification),
  structure contrôlée (acteur, action, résultat). Un scénario dont le use case n'existe pas reste
  une erreur.

`IdentifierAssigner` : `useCaseIndex = -1` → `SC-00-nn`, `useCaseCode = null`, compteur propre ;
pour FUNCTIONAL, `-1` reste une violation (« le scénario n'est rattaché à aucun use case »).
`DraftValidation.produce` reçoit la nature (portée par la demande) et la passe aux validateurs.
Pour TECHNICAL, `Discussion.missing` ne redemande pas les use cases de la version courante absents
de la proposition : sinon la révision « retirer les use cases » brûle deux tentatives et pousse le
modèle à les remettre.

**Rationale**: un seul jeu de validateurs paramétré ; le modèle de scénario existant
(`AcceptanceScenario`) sert tel quel ; les ancres d'entretien `SCENARIO:i` fonctionnent déjà sur
des scénarios orphelins (`Walkthrough` :154-160).

**Alternatives considered**: nouveau type « cas d'acceptation » (rejeté : double l'affichage,
l'export, l'entretien et l'ancrage pour un contenu identique).

## R4 — Message d'une story fonctionnelle sans use case (FR-012)

**Decision**: quand la dernière tentative de `DraftValidation` échoue et que la violation « au
moins un use case » en fait partie, l'erreur est `ErrorCode.USE_CASE_REQUIRED` (422, action
`EDIT`) : « Une story fonctionnelle garde au moins un use case. Passez-la en story technique pour
une spécification sans use case. » Les autres échecs gardent `LLM_INVALID_OUTPUT`.

**Rationale**: c'est le cas constaté ; le message dit quoi faire au lieu de « Réessayez ».

## R5 — Journal des refus (FR-015)

**Decision**: à l'abandon, `DraftValidation` écrit en WARN l'opération, le nombre de tentatives
et les messages de violation. Les messages des validateurs ne contiennent que des codes
(`UC-01`, `SC-01-02`) et des libellés de règle ; vérifier en tâche qu'aucun ne cite le texte du
besoin ou de la spécification (sinon, ne journaliser que le libellé de règle).

## R6 — Consignes au modèle selon la nature

**Decision**:
- Le message utilisateur des cinq opérations de rédaction (`generate`, `edit`, `merge`,
  `structure`, `revise`) porte un bloc `<nature-story>FUNCTIONAL|TECHNICAL</nature-story>`
  (`UserMessages`), ajouté aux demandes (`GenerationRequest`, `EditRequest`, `MergeRequest`,
  `StructureImportRequest`, `ConversationLlm.ReviseRequest`).
- Une nouvelle compétence `prompts/skills/nature-story.md`, incluse par `[skill:nature-story]` dans
  les cinq consignes, décrit les deux natures. Pour TECHNICAL : descriptif (contexte, réalisé,
  reste à faire, contraintes) dans `summary` et `details`, exigences surtout TECHNICAL, **aucun
  use case ni scénario ajouté d'office**, cas d'acceptation possibles avec `useCaseIndex: -1`,
  énoncé de story laissé vide (trois parties vides). Les phrases des consignes qui imposent un use
  case ou un scénario NOMINAL par use case sont nuancées par « pour une story fonctionnelle ».
- `redaction-story.md` : la vérification « par ses scénarios » ne vaut que pour une story
  fonctionnelle.
- Schéma JSON inchangé : aucun `minItems`, `story` reste requis par le mode strict, une story
  entièrement vide vaut absence (correctif 45c1a53, PR #36, prérequis). La grammaire de révision,
  déjà proche de la limite de Copilot, ne grossit pas.

**Rationale**: une consigne par opération et par nature doublerait cinq consignes longues ; un
bloc de données plus une compétence partagée gardent une seule source. Le bloc sert aussi de clé
aux fixtures rejouées (`userContains: ["<nature-story>TECHNICAL"]`).

**Alternatives considered**: consignes système distinctes par nature (méthodes `generateTechnical`…,
rejetées : duplication) ; `minItems: 1` conditionnel (impossible en schéma strict unique).

## R7 — Empreinte de génération

**Decision**: `InputFingerprint.of(…)` inclut la nature seulement quand elle vaut TECHNICAL : les
empreintes existantes (fonctionnelles) ne changent pas, et repasser une story en technique
n'est pas dédoublonné avec une génération fonctionnelle.

## R8 — Affichage et export sans use case

**Decision**:
- `MarkdownRenderer` : « Use cases » et « Scénarios » ne sont émis que s'ils ont un contenu ; les
  scénarios sans use case sont rendus dans une rubrique « Cas d'acceptation » (« Acceptance
  criteria » en anglais) après les use cases ; `anchors()` suit.
- Page Spécification : mêmes règles (sections conditionnelles, rubrique « Cas d'acceptation »).
  `interview-document` gère déjà les orphelins (« Autres scénarios ») : libellé aligné.
- Jira : texte tiré du Markdown, rien d'autre à faire.

## R9 — Tâches d'une story technique sans use case

**Decision**: `TaskProposalRequest.basing()` : modules s'il y en a ; sinon use cases s'il y en a ;
sinon `REQUIREMENTS` (nouveau). En `REQUIREMENTS`, une tâche a la base `NONE` (déjà permise par
`spec_task.basis_kind`) ; `TaskProposal` et `TasksGuardrail` l'acceptent dans ce seul mode ;
schéma `TASKS` : enum `basisKind` + `NONE` ; `LlmOutputs.tasks` n'écarte plus `NONE` dans ce
mode ; `propose-tasks.txt` : sans modules ni use cases, découper d'après exigences et détails.

**Rationale**: sans cela, `TASKS_UNAVAILABLE` sur toute story technique sans modules (FR-013).

## R10 — Nature à l'import d'un ticket Jira (FR-004)

**Decision**:
- `JiraRestClient.ISSUE_FIELDS` ajoute `issuetype` ; `JiraIssue` gagne `issueType` (nullable).
  `ImportJiraIssue.asIs` et `run` renseignent enfin `linked_jira_ticket.issue_type`.
- Réglage par projet `project_technical_issue_type` (V41 : `project_id` PK, `issue_types` tableau
  JSON, `updated_at`), sur le modèle de `project_task_workflow` (V35) : port
  `TechnicalIssueTypes`, `ManageTechnicalIssueTypes`, `GET/PUT /api/projects/{id}/technical-issue-types`,
  rubrique « Stories techniques » dans les réglages du projet (types proposés depuis
  `IssueTracker.issueTypes`).
- À l'import : type du ticket dans la liste (comparaison sans casse) → TECHNICAL, sinon
  FUNCTIONAL. Liste vide par défaut.
- Correction : après l'import, en un clic sur la story (spec US2 scénario 2 précisé : « avant ou
  après » devient « juste après, depuis la story » — l'import reste un seul clic, sans question).

## R11 — Changer la nature

**Decision**: `PUT /api/sessions/{id}/nature {nature}` → `ChangeStoryNature` (session existante,
nature valide ; refusé pendant une rédaction en cours ? non : la rédaction en cours garde la
nature lue à son lancement, edge case de la spec). Création : `CreateRequest.nature` facultatif
(FUNCTIONAL par défaut) ; page Besoin : choix « Fonctionnelle / Technique » (boutons radio).
Avertissement FR-011 calculé par le front (dernière version sans use case et passage en
FUNCTIONAL) dans la confirmation.

## R12 — Agents

**Decision**: `nature` ajoutée aux vues REST (`SessionSummary`, `SessionDetail`), à
`GetFeature.FeatureContent` (MCP `get_feature`, `nature: "FUNCTIONAL"|"TECHNICAL"`), et au
contexte d'écran de l'agent de conversation (ligne « Story technique » dans le bloc de la story,
`ResolveScreenContext`).

## R13 — Évaluation

**Decision**:
- Golden case `08-migration-technique` (besoin de migration de CD, nature TECHNICAL) : métrique
  `technicalNoInventedUseCase` (aucun use case quand le besoin n'en décrit pas), structure des
  cas d'acceptation éventuels ; `StoryJudge` : ABSENT est conforme pour une story technique.
- Cas de discussion : révision « retirer use cases, scénarios et En tant que… » sur une story
  technique → version applicable (SC-001).
- Seuils fonctionnels de `baseline.json` inchangés (SC-003). Relance avec l'accord du mainteneur.
