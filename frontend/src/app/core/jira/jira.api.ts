import { HttpClient, HttpErrorResponse, HttpHeaders, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemStore } from '../http/problem.store';
import { isProblem } from '../http/problem';
import { LinkedTicket, SessionDetail, Specification } from '../sessions/sessions.model';
import {
  ConflictResolution,
  IssuePage,
  IssueSortField,
  JiraConflict,
  JiraIssueView,
  PushPreview,
  SortDirection,
  TicketChange,
} from './jira.model';

/** Issue d'un envoi vers Jira. */
export type PushOutcome =
  | { kind: 'pushed'; ticket: LinkedTicket }
  | { kind: 'integrated'; ticket: LinkedTicket }
  | { kind: 'conflict'; conflict: JiraConflict };

/** Tickets Jira, modification assistée et envoi (/api/jira, /api/sessions/{id}/ai-edits et /jira). */
@Injectable({ providedIn: 'root' })
export class JiraApi {
  private readonly http = inject(HttpClient);
  private readonly problems = inject(ProblemStore);

  issue(key: string): Promise<JiraIssueView> {
    return firstValueFrom(this.http.get<JiraIssueView>(`/api/jira/issues/${encodeURIComponent(key)}`));
  }

  /** Page de la vue Jira, lue dans l'index local (017) ; l'appelant traite lui-même une erreur. */
  /**
   * 024 : `labelled` garde les tickets qui portent le label du projet ; `done` ajoute les terminés ;
   * 027 : `unlinked` ne garde que les tickets qu'aucune story ne reprend (tickets arrivés de l'accueil).
   */
  issues(
    projectId: string,
    sort: IssueSortField,
    dir: SortDirection,
    startAt: number,
    size: number,
    filters: { labelled: boolean; done: boolean; unlinked?: boolean; sprint?: boolean } = { labelled: true, done: false },
  ): Promise<IssuePage> {
    return firstValueFrom(
      this.http.get<IssuePage>(`/api/projects/${encodeURIComponent(projectId)}/jira-issues`, {
        params: {
          sort,
          dir,
          startAt,
          size,
          labelled: filters.labelled,
          done: filters.done,
          ...(filters.unlinked ? { unlinked: true } : {}),
          ...(filters.sprint ? { sprint: true } : {}),
        },
        headers: new HttpHeaders({ 'X-Sw-Silent': '1' }),
      }),
    );
  }

  /** Crée une session liée au ticket ; Jira n'est pas modifié. */
  importIssue(key: string): Promise<SessionDetail> {
    return firstValueFrom(this.http.post<SessionDetail>(`/api/jira/issues/${encodeURIComponent(key)}/import`, {}));
  }

  acceptEdit(sessionId: string, proposalId: string): Promise<Specification> {
    return firstValueFrom(
      this.http.post<Specification>(`${session(sessionId)}/ai-edits/${encodeURIComponent(proposalId)}/accept`, {}),
    );
  }

  /** Sans session liée : aperçu de création pour le type indiqué, sinon le type par défaut. */
  preview(sessionId: string, versionNumber: number, issueTypeId?: string): Promise<PushPreview> {
    const body = { versionNumber, ...(issueTypeId ? { issueTypeId } : {}) };
    return firstValueFrom(this.http.post<PushPreview>(`${session(sessionId)}/jira/preview`, body));
  }

  /** Crée le ticket et lie la session (FR-036 à FR-038). */
  create(
    sessionId: string,
    versionNumber: number,
    issueTypeId: string,
    extraFields: Record<string, string>,
  ): Promise<LinkedTicket> {
    return firstValueFrom(
      this.http.post<LinkedTicket>(`${session(sessionId)}/jira`, { confirm: true, versionNumber, issueTypeId, extraFields }),
    );
  }

  /** Réessaie le lien « relates to » de la story créée vers le ticket fermé (FR-035 de 002). */
  retryRelation(sessionId: string): Promise<LinkedTicket> {
    return firstValueFrom(this.http.post<LinkedTicket>(`${session(sessionId)}/jira/relation/retry`, {}));
  }

  /** 035 : dernier état connu du ticket lié, sans appel à Jira. */
  ticketChange(sessionId: string): Promise<TicketChange> {
    return firstValueFrom(this.http.get<TicketChange>(`${session(sessionId)}/ticket-change`));
  }

  /** 035 : relit le ticket tout de suite ; une erreur (Jira injoignable) reste silencieuse. */
  checkTicketChange(sessionId: string): Promise<TicketChange> {
    return firstValueFrom(
      this.http.post<TicketChange>(`${session(sessionId)}/ticket-change/check`, {}, {
        headers: new HttpHeaders({ 'X-Sw-Silent': '1' }),
      }),
    );
  }

  /** 035 : « Je les intègre moi-même » : la référence avance, Jira n'est pas modifié. */
  integrateTicketChange(sessionId: string): Promise<TicketChange> {
    return firstValueFrom(this.http.post<TicketChange>(`${session(sessionId)}/ticket-change/integrate`, {}));
  }

  /** 035 : « Reprendre la version Jira » d'une story rédigée : nouvelle version. */
  takeTicketChange(sessionId: string): Promise<{ version: number; ticket: LinkedTicket }> {
    return firstValueFrom(
      this.http.post<{ version: number; ticket: LinkedTicket }>(`${session(sessionId)}/ticket-change/take`, {}),
    );
  }

  /** Le conflit (409) est un résultat attendu : lui seul ne passe pas par le bandeau d'erreur. */
  async push(sessionId: string, versionNumber: number, resolution?: ConflictResolution): Promise<PushOutcome> {
    const body = { confirm: true, versionNumber, ...(resolution ? { conflictResolution: resolution } : {}) };
    try {
      const response = await firstValueFrom(
        this.http.put<LinkedTicket>(`${session(sessionId)}/jira`, body, {
          observe: 'response',
          headers: new HttpHeaders({ 'X-Sw-Silent': '1' }),
        }),
      );
      return outcome(response, resolution);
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
}

function session(id: string): string {
  return `/api/sessions/${encodeURIComponent(id)}`;
}

function outcome(response: HttpResponse<LinkedTicket>, resolution?: ConflictResolution): PushOutcome {
  return resolution === 'INTEGRATE'
    ? { kind: 'integrated', ticket: response.body as LinkedTicket }
    : { kind: 'pushed', ticket: response.body as LinkedTicket };
}
