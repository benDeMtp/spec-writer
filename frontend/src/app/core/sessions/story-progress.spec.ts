import { describe, expect, it } from 'vitest';
import { NextAction, SessionSummary, StoryStage } from './sessions.model';
import { ACTION_LABELS, STAGE_LABELS, inProgress, nextStep } from './story-progress';

const story = (over: Partial<SessionSummary>): SessionSummary => ({
  id: 's1',
  name: 'Conflits',
  state: 'READY_TO_GENERATE',
  updatedAt: '2026-11-30T09:00:00Z',
  latestVersion: null,
  jiraKey: 'AUR-7',
  readable: true,
  ...over,
});

describe('story-progress (027)', () => {
  it('chaque étape et chaque action ont un libellé', () => {
    const stages: StoryStage[] = ['DAMAGED', 'DONE', 'JIRA_LINK_LOST', 'TICKET_CHANGED', 'QUESTIONING', 'NOT_WRITTEN',
      'READY_TO_GENERATE', 'JIRA_CONFLICT', 'CHANGES_TO_SEND', 'IN_PROGRESS', 'READY_TO_IMPLEMENT', 'WRITTEN'];
    const actions: NextAction[] = ['NONE', 'OPEN', 'REFRESH_TICKET', 'ANSWER', 'WRITE', 'GENERATE', 'RESOLVE_CONFLICT',
      'SEND_TO_JIRA', 'FOLLOW_TASKS', 'REVIEW'];
    stages.forEach((s) => expect(STAGE_LABELS[s]).toBeTruthy());
    actions.forEach((a) => expect(ACTION_LABELS[a]).toBeDefined());
  });

  it('une story sans version mène à sa page', () => {
    expect(nextStep(story({ stage: 'NOT_WRITTEN', nextAction: 'WRITE' }))).toEqual({
      label: 'Rédiger la spécification',
      link: ['/sessions', 's1'],
    });
  });

  it('une story rédigée mène à sa dernière version', () => {
    expect(nextStep(story({ stage: 'CHANGES_TO_SEND', nextAction: 'SEND_TO_JIRA', latestVersion: 3 }))).toEqual({
      label: 'Envoyer vers Jira',
      link: ['/sessions', 's1', 'versions', 3],
    });
  });

  it('une story illisible n\'a pas d\'action', () => {
    expect(nextStep(story({ stage: 'DAMAGED', nextAction: 'NONE', readable: false }))).toBeNull();
  });

  it('en cours : ni terminée ni illisible', () => {
    expect(inProgress(story({ stage: 'WRITTEN' }))).toBe(true);
    expect(inProgress(story({ stage: 'DONE' }))).toBe(false);
    expect(inProgress(story({ stage: 'DAMAGED' }))).toBe(false);
  });
});
