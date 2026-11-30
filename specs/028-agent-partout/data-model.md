# Data Model: L'agent disponible sur tous les écrans (028)

## Migration V39 — contexte d'un message

```sql
-- Contexte d'écran avec lequel un message de l'utilisateur est parti (028, FR-010).
-- NULL : aucun contexte (accueil, liste, contexte retiré). Une réponse de l'agent n'en a jamais.
ALTER TABLE conversation_message ADD COLUMN context_kind  TEXT NULL
    CHECK (context_kind IN ('STORY', 'VERSION', 'JIRA_ISSUE'));
ALTER TABLE conversation_message ADD COLUMN context_ref   TEXT NULL;
ALTER TABLE conversation_message ADD COLUMN context_label TEXT NULL
    CHECK (context_label IS NULL OR length(context_label) BETWEEN 1 AND 200);
```

`context_ref` : `<sessionId>` (STORY), `<sessionId>@v<n>` (VERSION), `<clé Jira>` (JIRA_ISSUE).

Aucune autre table ne change. `specification_discussion` (V22) rattache déjà une conversation à
une story (`session_id`), avec au plus une suivie par story.

## Domaine

### `ScreenRef` (domain/conversation, nouveau)

Référence envoyée par l'écran.
- `kind` : `STORY | VERSION | JIRA_ISSUE` (`ScreenKind`) ;
- `sessionId` (STORY, VERSION), `version` ≥ 1 (VERSION), `key` (JIRA_ISSUE, forme `[A-Z][A-Z0-9_]+-\d+`) ;
- `ref()` : forme stockée ci-dessus ; `parse(kind, ref)` : l'inverse ;
- invalide (champ manquant, version < 1, clé mal formée) : `VALIDATION_FAILED`.

### `ScreenContext` (application/conversation, nouveau)

Contexte résolu par `ResolveScreenContext.resolve(projectId, ScreenRef, KnowledgeBudget)` :
- `ref` (ScreenRef), `label` (≤ 200, ex. « Conflits, v3 »), `about` (phrase transmise à l'agent) ;
- `sources` : `List<Found>` en tête des sources du tour (R5), vide si hors périmètre ;
- `outOfScope` (ticket hors périmètre Jira).

Erreurs :
- objet absent : `NOT_FOUND` ;
- objet d'un autre projet que celui de la conversation : `NOT_FOUND` (on ne dit pas qu'il existe).

### `ConversationMessage` (modifié)

Gagne `ContextTrace context` (nullable) : `kind`, `ref`, `label`. Il est posé par `user(...)` et
toujours nul pour une réponse de l'agent.

### `DiscussSpecification` (modifié, R6)

- `open(sessionId)` / `fresh(sessionId)` sans exigence de version ; préfixe « Story : » ;
- `current(sessionId)` rend la vue même sans version (`version` nul) ;
- `of(conversationId)` rend un contexte STORY sans version (texte du ticket importé ou besoin) ;
- `requireEditable` n'est plus appelé à l'envoi d'un message, seulement par `ProposeRevision`.

`View(conversationId, name, Integer version)` : `version` nul pour une story non rédigée.

### `ConversationLlm.AgentRequest` (modifié)

`Discussed about` → `About about(label)` : ce que l'utilisateur regarde, ou nul.

## Front

### `AgentContext` (core/agent, nouveau)

- `screen: Signal<ScreenRef & { label: string } | null>` ;
- `declare(ref)`, `clear(ref)` : `clear` n'efface que si la référence est toujours celle déclarée
  (une page qui se détruit après que la suivante a déclaré la sienne n'efface pas celle-ci) ;
- `withdrawn: Signal<boolean>` : contexte retiré, remis à faux à chaque nouvelle déclaration
  (FR-008).

### `AgentPanelStore` (core/agent, nouveau)

- `open: Signal<boolean>` (persisté `sw.agentPanelOpen`), `width` (`sw.agentPanelWidth`) ;
- `conversationId: Signal<string | null>`, `pending: { kind: 'story', sessionId, name } | { kind: 'free' } | null`
  (conversation vide pas encore créée) ;
- `toggle()`, `show()`, `hide()`, `ask(text)`, `startFree()`, `select(cid)` ;
- `proposal: WritableSignal<Proposal | null>` (R8) ;
- règles R7 sur les changements de `AgentContext.screen` et de projet courant.

### `MessageView` / `ConversationMessage` (front, modifié)

`context?: { kind: 'STORY' | 'VERSION' | 'JIRA_ISSUE'; ref: string; label: string } | null`.

### `DiscussionView` (front, modifié)

`version: number | null`.
