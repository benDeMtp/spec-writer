import type { NextAction, StoryStage } from '../sessions/sessions.model';

/** 031 (contracts/rest-api.md) : ce que l'accueil peut montrer du sprint en cours. */
export type SprintOutcome = 'AVAILABLE' | 'NO_AGILE' | 'NO_BOARD' | 'NOT_READ' | 'NO_JIRA';

/** Rang d'un ticket dans la rubrique, dans l'ordre d'affichage (research R6). */
export type SprintRank = 'TO_IMPORT' | 'TO_WRITE' | 'ACTION' | 'FOLLOW' | 'DONE';

/** Sprint actif d'un ticket ou d'une story. */
export interface SprintRef {
  id: number;
  name: string;
}

export interface SprintItem {
  key: string;
  title: string;
  status: string | null;
  statusCategory: string | null;
  /** Story qui reprend le ticket ; nulle s'il est à importer. */
  sessionId: string | null;
  rank: SprintRank;
  step: StoryStage | null;
  /** `IMPORT` pour un ticket sans story. */
  nextAction: NextAction | 'IMPORT' | null;
}

export interface ActiveSprint {
  id: number;
  name: string;
  startAt: string | null;
  endAt: string | null;
  items: SprintItem[];
}

export interface CurrentSprintView {
  outcome: SprintOutcome;
  /** Dernière lecture réussie des sprints ; nulle s'ils n'ont jamais été lus. */
  readAt: string | null;
  sprints: ActiveSprint[];
}
