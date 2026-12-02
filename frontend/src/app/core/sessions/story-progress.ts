import { NextAction, SessionSummary, StoryStage } from './sessions.model';

/** Étape d'une story, en mots simples (027, data-model.md). */
export const STAGE_LABELS: Record<StoryStage, string> = {
  DAMAGED: 'Sauvegarde endommagée',
  DONE: 'Terminée',
  JIRA_LINK_LOST: 'Ticket supprimé dans Jira',
  TICKET_CHANGED: 'Ticket modifié dans Jira',
  QUESTIONING: 'En questionnaire',
  NOT_WRITTEN: 'Pas encore rédigée',
  READY_TO_GENERATE: 'Prête à générer',
  JIRA_CONFLICT: 'Écart avec Jira',
  CHANGES_TO_SEND: 'Modifications à envoyer',
  IN_PROGRESS: 'En cours d\'implémentation',
  READY_TO_IMPLEMENT: 'Prête à implémenter',
  WRITTEN: 'Rédigée',
};

/** Ce qu'il reste à faire ; `NONE` n'a pas de bouton. */
export const ACTION_LABELS: Record<NextAction, string> = {
  NONE: '',
  OPEN: 'Ouvrir',
  REFRESH_TICKET: 'Reprendre le texte du ticket',
  ANSWER: 'Répondre aux questions',
  WRITE: 'Rédiger la spécification',
  GENERATE: 'Générer la spécification',
  RESOLVE_CONFLICT: 'Résoudre l\'écart avec Jira',
  SEND_TO_JIRA: 'Envoyer vers Jira',
  FOLLOW_TASKS: 'Suivre les tâches',
  REVIEW: 'Relire la spécification',
};

export interface NextStep {
  label: string;
  link: (string | number)[];
}

/** L'action suivante et l'écran où elle se fait : la dernière version si elle existe, sinon la story. */
export function nextStep(s: SessionSummary): NextStep | null {
  if (!s.readable || !s.nextAction || s.nextAction === 'NONE') {
    return null;
  }
  const link = s.latestVersion ? ['/sessions', s.id, 'versions', s.latestVersion] : ['/sessions', s.id];
  return { label: ACTION_LABELS[s.nextAction], link };
}

/** Une story est en cours tant qu'elle n'est ni terminée ni illisible. */
export function inProgress(s: SessionSummary): boolean {
  return s.stage !== 'DONE' && s.stage !== 'DAMAGED';
}

export function stageLabel(s: SessionSummary): string {
  return s.stage ? STAGE_LABELS[s.stage] : '';
}
