import type { Reliability, SourceOrigin } from '../knowledge/provenance';

/** Projets, tels que renvoyés par /api/projects (contracts/openapi.yaml de 002). */
export interface ProjectInput {
  name: string;
  description?: string | null;
  jiraProjectKey?: string | null;
}

export interface Project {
  id: string;
  name: string;
  description: string | null;
  jiraProjectKey: string | null;
  /** Clé du projet, sinon le projet Jira par défaut de la configuration. */
  effectiveJiraProjectKey: string | null;
  /** Clé introuvable dans Jira (FR-007) : signalée, sans bloquer l'enregistrement. */
  jiraKeyWarning: string | null;
  sessionCount: number;
  /** Fiche générale, rédigée à la main, vide sans fiche (FR-008). */
  context: string;
  contextUpdatedAt: string | null;
  docSources: DocSource[];
  /** Workspace Structurizr du projet (chemin absolu) et propriété ownership des éléments propres (R21). */
  architectureWorkspace?: string | null;
  architectureOwnership?: string | null;
  knowledge?: KnowledgeStatus;
  /** Racines de sources du code (013), lues à chaque analyse de périmètre. */
  sourceRoots?: SourceRoot[];
}

/** Racine de sources du code (013) ; `state` est évalué à la lecture. */
export interface SourceRoot {
  id: string;
  location: string;
  label: string;
  exclusions: string[];
  createdAt: string;
  state: 'OK' | 'MISSING' | 'UNREADABLE';
}

export type ModuleKind = 'MAVEN' | 'NPM' | 'HELM' | 'ROOT';

/** Aperçu d'un dossier de sources : modules détectés (500 au plus) et décomptes. */
export interface SourceRootPreview {
  modules: { name: string; path: string; kind: ModuleKind }[];
  moduleCount: number;
  retainedFiles: number;
  excludedFiles: number;
  sensitiveFiles: number;
  ignoredByGit: number;
  limitReached: boolean;
}

export type DeletionMode = 'MOVE' | 'DELETE';

/**
 * Lien Antora, dossier Antora, dossier de documents (Word, Excel, PDF, HTML, 006), ou page Confluence
 * et toute sa descendance (016).
 */
export type DocSourceKind = 'URL' | 'FOLDER' | 'DOCUMENTS' | 'CONFLUENCE';
export type UnreadReason =
  | 'UNREACHABLE'
  | 'NOT_ANTORA'
  | 'HTTP_ERROR'
  | 'TOO_LARGE'
  | 'REDIRECT_OTHER_HOST'
  | 'LIMIT_REACHED'
  | 'FOLDER_NOT_FOUND'
  | 'NOT_A_FOLDER'
  | 'ACCESS_DENIED'
  | 'UNREADABLE'
  | 'NO_HTML'
  | 'ADOC_SOURCES'
  | 'PROTECTED'
  | 'NO_TEXT'
  | 'UNAVAILABLE';

/** Source de documentation Antora d'un projet (FR-013) et résultat de sa dernière lecture. */
export interface DocSource {
  id: string;
  kind: DocSourceKind;
  location: string;
  lastReadAt: string | null;
  pagesRead: number | null;
  pagesInError: number | null;
  /** Motifs d'exclusion d'un dossier de documents (006) ; vide sinon. */
  exclusions: string[];
  /** Racine Confluence (016) : titre de la page, identifiant, niveau propre (null : celui de Confluence). */
  title?: string | null;
  pageId?: string | null;
  reliability?: Reliability | null;
}

/** Motif du refus d'une racine Confluence (016, contracts/rest-api.md). */
export type ConfluenceProblem =
  | 'CONFLUENCE_NOT_CONFIGURED'
  | 'NOT_A_PAGE'
  | 'OTHER_HOST'
  | 'ACCESS_DENIED'
  | 'UNREACHABLE'
  | 'TOO_LARGE';

/** Aperçu d'une racine Confluence, sans rien indexer (016, FR-004). */
export interface ConfluencePreview {
  pages: number;
  title: string | null;
  pageId: string | null;
  problem: ConfluenceProblem | null;
}

/** Niveaux de fiabilité des sortes de source d'un projet, et leurs défauts (016). */
export interface ReliabilityLevels {
  levels: Partial<Record<SourceOrigin, Reliability>>;
  defaults: Partial<Record<SourceOrigin, Reliability>>;
}

/** Effet des motifs sur un dossier de documents, sans rien lire (006). */
export interface DocumentsPreview {
  retained: number;
  excluded: number;
  ignored: number;
  retainedExamples: string[];
  excludedExamples: string[];
  ignoredExamples: string[];
  limitReached: boolean;
}

export interface UnreadSource {
  location: string;
  reason: UnreadReason;
  httpStatus?: number | null;
}

export type ModelState = 'MISSING' | 'DOWNLOADING' | 'READY' | 'ERROR' | 'TERMS_ONLY';

/** État de la connaissance indexée d'un projet (FR-032, FR-043). */
export interface KnowledgeStatus {
  tickets: number;
  docSections: number;
  adrs: number;
  architectureElements: number;
  syncedAt: string | null;
  /** Indexation en cours, source en erreur ou modèle de recherche absent. */
  partial: boolean;
  model: ModelState;
  /** Sources proposées au choix d'une réindexation (005). */
  sources: IndexableSource[];
}

/** Source réindexable seule : Jira, une source de documentation, le modèle d'architecture (005). */
export interface IndexableSource {
  /** `JIRA`, `ARCHITECTURE` ou l'identifiant de la source de documentation. */
  id: string;
  kind: 'JIRA' | 'DOCUMENTATION' | 'SOURCES' | 'ARCHITECTURE';
  label: string;
}

export type AdrStatus = 'ACCEPTED' | 'PROPOSED' | 'SUPERSEDED' | 'DEPRECATED' | 'UNKNOWN';

/** Un ADR du projet, pour la page des ADR (004). */
export interface AdrSummary {
  number: number | null;
  title: string;
  status: AdrStatus;
  supersededBy: string | null;
  successorFound: boolean;
  /** Un autre ADR porte la même valeur de numéro. */
  duplicate: boolean;
  /** Faux si remplacé ou obsolète. */
  sentToAi: boolean;
  /** Page de l'ADR : adresse du site, ou fichier servi par l'outil ; null si introuvable. */
  url: string | null;
  /** 036 : documentation du projet, ou ADR versionné dans une racine de sources. */
  origin: 'DOCUMENTATION' | 'SOURCES';
  /** « racine/chemin » d'un ADR des sources ; null pour la documentation. */
  location: string | null;
  /** Emplacement du même ADR dans les sources du code, réuni à celui de la documentation. */
  alsoIn: string | null;
}

/** ADR du projet, triés par numéro, et leur nombre par statut (004). */
export interface AdrList {
  adrs: AdrSummary[];
  byStatus: Partial<Record<AdrStatus, number>>;
  indexing: boolean;
}

export type IndexationMode = 'FULL' | 'INCREMENTAL';
export type IndexationStatus = 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED';
export type IndexationStep = 'MODEL' | 'JIRA' | 'DOCUMENTATION' | 'SOURCES' | 'ARCHITECTURE' | 'EMBEDDING';

/** Erreur d'une indexation, sans contenu de page ni de ticket (FR-013g). */
export interface IndexationError {
  kind: 'PAGE' | 'SOURCE' | 'JIRA' | 'ARCHITECTURE' | 'MODEL' | 'FAILURE' | 'WARNING';
  location: string | null;
  reason: string;
  httpStatus: number | null;
  message: string | null;
}

/** Indexation en arrière-plan, suivie par interrogation (research.md R14, R20). */
export interface Indexation {
  status: IndexationStatus;
  mode: IndexationMode;
  step: IndexationStep | null;
  current: string | null;
  done: number;
  total: number;
  startedAt: string;
  stepStartedAt: string | null;
  finishedAt: string | null;
  errors: IndexationError[];
  /** Bilan de l'étape Jira ; nul si elle n'a pas tourné (003, FR-009). */
  tickets: IndexationTickets | null;
  /** Sources choisies ; nul pour toutes (005). */
  sources: string[] | null;
}

/** Tickets relus, fermés gardés sans relecture (0 en incrémental) et retirés. */
export interface IndexationTickets {
  read: number;
  keptClosed: number;
  removed: number;
}

export type KnowledgeKind = 'TICKET' | 'DOC_SECTION' | 'ADR' | 'ARCH_ELEMENT';

/** Élément retrouvé par la recherche d'essai, en extrait (FR-032). */
export interface KnowledgeHit {
  kind: KnowledgeKind;
  ref: string;
  title: string;
  status: string | null;
  scope: 'PROJECT' | 'COMMON' | null;
  excerpt: string;
  url: string | null;
  /** Source, date de mise à jour et niveau de fiabilité (016). */
  origin?: SourceOrigin | null;
  updatedAt?: string | null;
  level?: Reliability | null;
}

/** Sorte d'un document mentionnable avec @ (007). */
export type MentionKind = 'DOCUMENT' | 'PAGE' | 'ADR' | 'ATTACHMENT';

/** Champ où une mention est écrite (007). */
export type MentionField = 'NEED' | 'ANSWER' | 'INSTRUCTION' | 'ATTACHMENT';

/** Suggestion après @ : la mention à insérer garde le nom, ou le chemin s'il est partagé. */
export interface MentionSuggestion {
  kind: MentionKind;
  name: string;
  path: string;
  insert: string;
}

export type MentionStateName = 'TRANSMITTED' | 'PARTIAL' | 'NO_ROOM' | 'AMBIGUOUS' | 'NOT_FOUND' | 'SUPERSEDED' | 'DEPRECATED';

export interface MentionDocument {
  kind: MentionKind;
  title: string;
  path: string;
  /** Mention à insérer ; nulle pour un document joint (009), qui ne se mentionne pas. */
  insert: string | null;
}

/** État d'une mention avant la génération, estimé sur l'index (007, research.md R8). */
export interface MentionState {
  text: string;
  field: MentionField;
  state: MentionStateName;
  document: MentionDocument | null;
  candidates: MentionDocument[];
  transmittedShare: number;
  /** Modèle autorisé le moins coûteux qui transmettrait le document en entier (008), s'il y en a un. */
  betterModel?: BetterModel | null;
  /** 025 : coupé ou sans place, lu par extraction ciblée à la rédaction. */
  explored?: boolean;
}

export interface BetterModel {
  id: string;
  name: string;
  multiplier: number | null;
}

/** Délai de synchronisation automatique d'une source (017, FR-007). */
export type SyncInterval = 'OFF' | 'M15' | 'M30' | 'H1' | 'H4' | 'D1';

/** Délai et dernier bilan d'une source du projet (017, contracts/rest-api.md). */
export interface SourceSyncState {
  sourceKey: string;
  kind: 'JIRA' | 'DOCUMENTATION' | 'SOURCES' | 'ARCHITECTURE';
  label: string;
  interval: SyncInterval;
  last: {
    at: string;
    outcome: 'CHANGED' | 'UNCHANGED' | 'ERROR';
    change: { added: number; modified: number; removed: number };
    errorCode: string | null;
  } | null;
  lastSuccessAt: string | null;
  nextRunAt: string | null;
}
