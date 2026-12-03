import { Reliability } from '../knowledge/provenance';

/** Feature d'une story (029, contracts/rest-api.md). */
export type FeatureMode = 'AUTO' | 'CHOSEN' | 'EXCLUDED';
export type FeatureState = 'FOUND' | 'CHOSEN' | 'EXCLUDED' | 'AMBIGUOUS' | 'NONE' | 'UNREADABLE';
export type FeatureReason =
  | 'NO_TICKET'
  | 'NO_EPIC'
  | 'EPIC_UNREADABLE'
  | 'NO_PAGE'
  | 'OTHER_HOST'
  | 'PAGE_UNREADABLE'
  | 'CONFLUENCE_NOT_CONFIGURED'
  | 'JIRA_NOT_CONFIGURED';

export interface FeatureEpic {
  key: string;
  summary: string | null;
  url: string | null;
}

export interface FeaturePage {
  id: string;
  title: string;
  url: string | null;
  version: number | null;
  updatedAt: string | null;
  verified: boolean;
}

export interface FeatureCandidate {
  id: string;
  title: string;
  url: string | null;
}

export interface StoryFeatureView {
  mode: FeatureMode;
  state: FeatureState;
  reason: FeatureReason | null;
  epic: FeatureEpic | null;
  page: FeaturePage | null;
  candidates: FeatureCandidate[];
  level: Reliability;
  checkedAt: string;
  refreshing: boolean;
}

export type FeatureChange =
  | { mode: 'CHOSEN'; address: string }
  | { mode: 'CHOSEN'; pageId: string }
  | { mode: 'EXCLUDED' }
  | { mode: 'AUTO' };

/** Phrase de la raison d'une feature absente (contracts/ui.md). */
export function reasonText(view: StoryFeatureView): string {
  const epic = view.epic?.key ?? '';
  switch (view.reason) {
    case 'NO_TICKET':
      return 'La story n’est liée à aucun ticket Jira.';
    case 'NO_EPIC':
      return 'Le ticket n’est rattaché à aucun Epic.';
    case 'EPIC_UNREADABLE':
      return `L’Epic ${epic} ne peut pas être lu avec votre compte Jira.`;
    case 'NO_PAGE':
      return `L’Epic ${epic} ne pointe vers aucune page Confluence.`;
    case 'OTHER_HOST':
      return `L’Epic ${epic} pointe vers une page d’un autre serveur Confluence.`;
    case 'PAGE_UNREADABLE':
      return `La page ${view.page?.title ?? ''} n’est plus lisible (supprimée ou protégée). Rien n’est transmis.`;
    case 'CONFLUENCE_NOT_CONFIGURED':
      return 'Confluence n’est pas configuré.';
    case 'JIRA_NOT_CONFIGURED':
      return 'Jira n’est pas configuré.';
    default:
      return '';
  }
}
