import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { isProblem } from '../http/problem';
import { ProblemStore } from '../http/problem.store';
import { ConflictResolution, JiraConflict } from '../jira/jira.model';

/** Origine d'une retouche du texte d'un ticket (037). */
export type TicketTextOrigin = 'AI' | 'MANUAL' | 'INTERVIEW' | 'JIRA';

export interface TicketTextEdit {
  at: string;
  origin: TicketTextOrigin;
  unifiedDiff: string;
}

/** Texte de travail d'une story pas encore rédigée liée à un ticket (037, contracts/rest-api.md). */
export interface TicketText {
  text: string;
  hash: string;
  syncState: 'IN_SYNC' | 'LOCAL_AHEAD' | 'CONFLICT';
  editable: boolean;
  edits: TicketTextEdit[];
}

/** Proposition de l'IA sur le texte (US1), relue par diff avant d'être appliquée. */
export interface TicketTextProposal {
  id: string;
  text: string;
  unifiedDiff: string;
  summary: string | null;
  /** Le texte a changé depuis la proposition : elle ne s'applique plus. */
  stale: boolean;
  origin: 'DISCUSSION' | 'INTERVIEW';
}

/** Issue d'un envoi du texte vers Jira (US2). */
export type TicketTextPush = { kind: 'pushed'; view: TicketText } | { kind: 'conflict'; conflict: JiraConflict };

/** Accès à /api/sessions/{id}/ticket-text. */
@Injectable({ providedIn: 'root' })
export class TicketTextApi {
  private readonly http = inject(HttpClient);
  private readonly problems = inject(ProblemStore);

  get(sessionId: string): Promise<TicketText> {
    return firstValueFrom(this.http.get<TicketText>(this.url(sessionId)));
  }

  /** Saisie directe ; `baseHash` : empreinte du texte à l'ouverture de l'éditeur. */
  edit(sessionId: string, text: string, baseHash: string): Promise<TicketText> {
    return firstValueFrom(this.http.put<TicketText>(this.url(sessionId), { text, baseHash }));
  }

  proposal(sessionId: string, proposalId: string): Promise<TicketTextProposal> {
    return firstValueFrom(this.http.get<TicketTextProposal>(this.proposalUrl(sessionId, proposalId)));
  }

  accept(sessionId: string, proposalId: string): Promise<TicketText> {
    return firstValueFrom(this.http.post<TicketText>(`${this.proposalUrl(sessionId, proposalId)}/accept`, {}));
  }

  discard(sessionId: string, proposalId: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>(this.proposalUrl(sessionId, proposalId)));
  }

  /** Envoi du texte retouché ; un conflit est rendu, pas affiché en bandeau. */
  async push(sessionId: string, resolution?: Exclude<ConflictResolution, 'INTEGRATE'>): Promise<TicketTextPush> {
    const body = { confirm: true, ...(resolution ? { conflictResolution: resolution } : {}) };
    try {
      const view = await firstValueFrom(
        this.http.post<TicketText>(`${this.url(sessionId)}/push`, body, {
          headers: new HttpHeaders({ 'X-Sw-Silent': '1' }),
        }),
      );
      return { kind: 'pushed', view };
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 409 && error.error?.code === 'JIRA_CONFLICT') {
        return { kind: 'conflict', conflict: error.error as JiraConflict };
      }
      if (error instanceof HttpErrorResponse && isProblem(error.error)) {
        this.problems.show({ ...error.error, status: error.status });
      }
      throw error;
    }
  }

  private proposalUrl(sessionId: string, proposalId: string): string {
    return `${this.url(sessionId)}/proposals/${encodeURIComponent(proposalId)}`;
  }

  private url(sessionId: string): string {
    return `/api/sessions/${encodeURIComponent(sessionId)}/ticket-text`;
  }
}
