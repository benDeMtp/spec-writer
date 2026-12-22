import type { Reliability, SourceOrigin } from '../knowledge/provenance';
/** Agent conversationnel (010, contracts/api.md). */
export type SourceKind =
  'TICKET' | 'DOC_SECTION' | 'ADR' | 'ARCH_ELEMENT' | 'SPECIFICATION' | 'ATTACHMENT' | 'DISCUSSION' | 'MODULE';
export type MessageRole = 'USER' | 'AGENT';
export type MessageState = 'COMPLETE' | 'INCOMPLETE' | 'RUNNING';

/** Spécification discutée (011) ; `sessionId` nul : la spécification a été supprimée. */
export interface SpecificationRef {
  sessionId: string | null;
  name: string;
}

export interface ConversationSummary {
  id: string;
  projectId: string;
  name: string;
  createdAt: string;
  updatedAt: string;
  /** Présente pour la discussion d'une spécification (011). */
  specification?: SpecificationRef | null;
}

/** Conversation suivie d'une story (011, 028) ; `version` nulle tant que la story n'est pas rédigée. */
export interface DiscussionView {
  conversationId: string;
  specificationName: string;
  version: number | null;
}

/** Ce que montre l'écran d'où part une question (028). */
export type ScreenKind = 'STORY' | 'VERSION' | 'JIRA_ISSUE';

/** Référence de l'objet affiché : l'objet lui-même est relu par le serveur. */
export type ScreenRef =
  | { kind: 'STORY'; sessionId: string }
  | { kind: 'VERSION'; sessionId: string; version: number }
  | { kind: 'JIRA_ISSUE'; key: string };

/** Libellé de ce que l'agent recevra, affiché avant l'envoi (FR-007). */
export interface ScreenLabel {
  kind: ScreenKind;
  ref: string;
  label: string;
  outOfScope: boolean;
}

/** Contexte avec lequel une question est partie (FR-010). */
export interface ContextTrace {
  /** Nuls pour une question partie sans contexte (029). */
  kind: ScreenKind | null;
  ref: string | null;
  label: string;
  /** 029 : contexte retiré dans le panneau, ni écran ni feature transmis. */
  withdrawn?: boolean;
}

/** Même objet : même type et mêmes identifiants. */
export function sameScreen(a: ScreenRef | null, b: ScreenRef | null): boolean {
  return !!a && !!b && a.kind === b.kind && screenKey(a) === screenKey(b);
}

/** Forme gardée avec le message côté serveur : `<story>`, `<story>@v<n>`, `<clé>`. */
export function screenKey(r: ScreenRef): string {
  switch (r.kind) {
    case 'STORY':
      return r.sessionId;
    case 'VERSION':
      return `${r.sessionId}@v${r.version}`;
    case 'JIRA_ISSUE':
      return r.key;
  }
}

/** Story montrée par l'écran (story ou une de ses versions), sinon nulle. */
export function screenStory(r: ScreenRef | null): string | null {
  return r && r.kind !== 'JIRA_ISSUE' ? r.sessionId : null;
}

/** Recherche lancée par l'agent pendant une réponse (5 au plus). */
export interface SearchStep {
  ordinal: number;
  query: string;
  kinds: SourceKind[];
  hits: number;
}

/**
 * Source citée sous son numéro ; `url` : où l'ouvrir (Jira, page, version d'une spécification).
 * Provenance (016) : nulle ou absente pour une réponse antérieure.
 */
export interface CitedSource {
  n: number;
  kind: SourceKind;
  ref: string;
  title: string;
  url: string | null;
  /** Sans adresse web : document d'un dossier déclaré, ouvert sur le poste par l'outil. */
  local?: boolean;
  origin?: SourceOrigin | null;
  updatedAt?: string | null;
  level?: Reliability | null;
}

/** Ce que fait l'agent : résumer sa mémoire, choisir une recherche, rédiger la réponse. */
export type ThinkingStage = 'MEMORY' | 'PLAN' | 'ANSWER' | 'REVISE';

/** Réflexion résumée par le modèle pour une étape du tour. */
export interface ThinkingPart {
  stage: ThinkingStage;
  text: string;
}

/** Réflexion de l'agent et durée du tour, gardées avec la réponse. */
export interface Thinking {
  parts: ThinkingPart[];
  durationMs: number;
}

export type Qualification = 'IMPACTED' | 'TO_CHECK' | 'NOT_IMPACTED' | 'UNQUALIFIED';

/** Raison de la présence d'un module dans le périmètre (013) ; seuls les champs de son type sont remplis. */
export interface PerimeterReason {
  type: 'TERM' | 'DEPENDENCY' | 'AGGREGATOR' | 'ARCHITECTURE';
  term: string | null;
  count: number | null;
  chain: { id: string; name: string }[] | null;
  of: { id: string; name: string } | null;
  element: string | null;
  related: string | null;
  description: string | null;
  technology: string | null;
}

export interface PerimeterOccurrence {
  path: string;
  line: number;
  term: string;
  excerpt: string;
}

export interface PerimeterModule {
  id: string;
  rootLabel: string;
  path: string;
  name: string;
  kind: 'MAVEN' | 'NPM' | 'HELM' | 'ROOT';
  occurrences: number;
  isNew: boolean;
  qualification: Qualification;
  justification: string | null;
  reasons: PerimeterReason[];
  /** Élément du modèle d'architecture correspondant ; nul si absent ou non applicable. */
  architecture: string | null;
  archStatus: 'MATCHED' | 'ABSENT' | null;
  samples: PerimeterOccurrence[];
}

/** Analyse de périmètre dans les sources du code (013, contracts/api.md). */
export interface PerimeterView {
  ordinal: number;
  terms: string[];
  rejectedTerms: { term: string; reason: 'TOO_SHORT' | 'TOO_LONG' | 'DUPLICATE' | 'OVER_LIMIT' }[];
  roots: { rootId: string; label: string; state: 'SCANNED' | 'MISSING' | 'UNREADABLE' }[];
  state: 'COMPLETE' | 'INCOMPLETE';
  incompleteReason: 'MAX_FILES' | 'MAX_DURATION' | 'ROOT_MISSING' | 'MAX_MODULES' | 'CANCELLED' | null;
  filesScanned: number;
  filesSkipped: number;
  skippedExamples: string[];
  durationMs: number;
  qualified: boolean;
  summary: { impacted: number; toCheck: number; notImpacted: number; unqualified: number };
  modules: PerimeterModule[];
  architectureOnly: { element: string; related: string; description: string | null; technology: string | null }[];
  unavailable: 'NO_ROOTS' | null;
}

/** Changement de la spécification relevé dans la discussion (011) : dit par la personne ou proposé par l'agent. */
export interface ChangeCandidate {
  text: string;
  origin: 'USER' | 'AGENT';
}

/** Rédaction lancée ; `message` : les changements retenus, ajoutés à la discussion. */
export interface ProposalStarted {
  turnId: string;
  message: ConversationMessage | null;
}

export interface ConversationMessage {
  id: string;
  /** Numéro d'ordre dans la conversation (1, 2…). */
  ordinal: number;
  role: MessageRole;
  text: string;
  state: MessageState;
  historyTruncated: boolean;
  createdAt: string;
  steps: SearchStep[];
  sources: CitedSource[];
  /** Absente pour une réponse antérieure à la réflexion, ou pas encore finie. */
  thinking?: Thinking | null;
  /** Version de la spécification discutée transmise pour ce tour (011). */
  specificationVersion?: number | null;
  /** Analyses de périmètre du tour (013). */
  perimeters?: PerimeterView[];
  /** Écran d'où est partie une question (028) ; nul pour une réponse ou sans contexte. */
  context?: ContextTrace | null;
}

export interface ConversationDetail extends ConversationSummary {
  messages: ConversationMessage[];
  sessions: { sessionId: string; name: string }[];
  /** Les messages jusqu'à ce numéro d'ordre sont transmis à l'agent sous forme de résumé. */
  memoryUntil: number | null;
}

/** Compactage de la mémoire pendant un tour. */
export type MemoryPhase = 'STARTED' | 'DONE' | 'FAILED';

export interface Started {
  userMessageId: string;
  turnId: string;
}

/** Événements du flux d'un tour (SSE). */
export type TurnEvent =
  | { type: 'started'; at: string }
  | { type: 'stage'; stage: ThinkingStage }
  | { type: 'reasoning'; text: string }
  | { type: 'step'; step: SearchStep }
  | { type: 'perimeter'; analysis: PerimeterView }
  | { type: 'delta'; text: string }
  | { type: 'sources'; sources: Omit<CitedSource, 'url'>[] }
  | { type: 'memory'; phase: MemoryPhase }
  | {
      type: 'done';
      state: MessageState;
      historyTruncated: boolean;
      durationMs: number;
      /** Proposition d'une nouvelle version (011) : sa référence, ou aucun changement et sa raison. */
      proposalId?: string | null;
      /** 037 : la proposition porte sur la spécification, ou sur le texte du ticket. */
      proposalKind?: 'SPECIFICATION' | 'TICKET_TEXT' | null;
      unchanged?: boolean;
      reason?: string | null;
    }
  | { type: 'error'; code: string; userMessage: string }
  | { type: 'gone' };

/** Point établi par la conversation, relu avant de démarrer la spécification (US2). */
export interface EstablishedPoint {
  theme: string;
  question: string;
  answer: string;
  basis: 'USER' | 'SOURCE';
  sourceRef: string | null;
}

export interface NeedDraft {
  need: string;
  points: EstablishedPoint[];
  /** Dernière analyse de périmètre de la conversation, que la spécification reprendra (013). */
  perimeter?: { moduleCount: number; ordinal: number } | null;
}
