import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, InjectionToken, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { Proposal } from '../jira/jira.model';
import { SessionDetail } from '../sessions/sessions.model';
import {
  ChangeCandidate,
  ConversationDetail,
  ConversationSummary,
  DiscussionView,
  NeedDraft,
  ProposalStarted,
  ScreenLabel,
  ScreenRef,
  Started,
  TurnEvent,
} from './conversations.model';

const SILENT = new HttpHeaders({ 'X-Sw-Silent': '1' });

/** Flux d'un tour : fermé par l'écran, ou de lui-même après `done`, `error` ou `gone`. */
export interface TurnStream {
  close(): void;
}

/** Ouvre le flux SSE d'un tour ; remplaçable dans les tests (EventSource n'existe pas hors navigateur). */
export type TurnStreamOpener = (url: string, onEvent: (event: TurnEvent) => void) => TurnStream;

const NAMES = [
  'started',
  'stage',
  'reasoning',
  'step',
  'perimeter',
  'delta',
  'sources',
  'memory',
  'done',
  'error',
  'gone',
] as const;

export const TURN_STREAM = new InjectionToken<TurnStreamOpener>('TURN_STREAM', {
  factory: () => (url, onEvent) => {
    const source = new EventSource(url, { withCredentials: true });
    let ended = false;
    for (const name of NAMES) {
      source.addEventListener(name, (e) => {
        // une coupure arrive aussi sur « error », sans données : ce n'est pas l'erreur du serveur
        if (ended || !(e instanceof MessageEvent)) {
          return;
        }
        const data = JSON.parse((e as MessageEvent<string>).data || '{}');
        if (name === 'done' || name === 'error' || name === 'gone') {
          ended = true;
          source.close();
        }
        onEvent({ type: name, ...data } as TurnEvent);
      });
    }
    // coupure réseau : l'écran relit la conversation enregistrée. Un événement « error » du serveur
    // passe aussi par ici, après l'écouteur qui a fini le tour.
    source.onerror = () => {
      if (!ended && source.readyState === EventSource.CLOSED) {
        ended = true;
        onEvent({ type: 'gone' });
      }
    };
    return { close: () => source.close() };
  },
});

/** Accès aux conversations (010). Les refus d'envoi sont annoncés par l'écran, pas par le bandeau. */
@Injectable({ providedIn: 'root' })
export class ConversationsApi {
  private readonly http = inject(HttpClient);
  private readonly opener = inject(TURN_STREAM);

  list(projectId: string): Promise<ConversationSummary[]> {
    return firstValueFrom(
      this.http.get<ConversationSummary[]>(
        `/api/projects/${encodeURIComponent(projectId)}/conversations`,
      ),
    );
  }

  /** Exemples de questions tirés de la connaissance du projet ; vide s'il n'a rien d'indexé. */
  suggestions(projectId: string): Promise<string[]> {
    return firstValueFrom(
      this.http.get<string[]>(
        `/api/projects/${encodeURIComponent(projectId)}/conversations/suggestions`,
        {
          headers: SILENT,
        },
      ),
    );
  }

  create(projectId: string): Promise<ConversationSummary> {
    return firstValueFrom(
      this.http.post<ConversationSummary>(
        `/api/projects/${encodeURIComponent(projectId)}/conversations`,
        {},
      ),
    );
  }

  get(id: string): Promise<ConversationDetail> {
    return firstValueFrom(
      this.http.get<ConversationDetail>(`/api/conversations/${encodeURIComponent(id)}`),
    );
  }

  /** Ouvre sur le poste le document d'une source citée sans adresse web (site en dossier, OneDrive). */
  openSource(id: string, ref: string): Promise<{ opened: 'BROWSER' | 'APPLICATION' }> {
    return firstValueFrom(
      this.http.post<{ opened: 'BROWSER' | 'APPLICATION' }>(`/api/conversations/${encodeURIComponent(id)}/sources/open`, {
        ref,
      }),
    );
  }

  rename(id: string, name: string): Promise<ConversationSummary> {
    return firstValueFrom(
      this.http.patch<ConversationSummary>(
        `/api/conversations/${encodeURIComponent(id)}`,
        { name },
        { headers: SILENT },
      ),
    );
  }

  delete(id: string): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(`/api/conversations/${encodeURIComponent(id)}`, { headers: SILENT }),
    );
  }

  /** `context` (028) : ce que montre l'écran d'où part la question. */
  send(id: string, text: string, context: ScreenRef | null = null, withoutContext = false): Promise<Started> {
    // 029 : contexte retiré dans le panneau, ni l'écran ni la feature de la story ne partent
    const body = context ? { text, context } : withoutContext ? { text, withoutContext: true } : { text };
    return firstValueFrom(
      this.http.post<Started>(
        `/api/conversations/${encodeURIComponent(id)}/messages`,
        body,
        { headers: SILENT },
      ),
    );
  }

  /** Libellé de ce que l'agent recevra de l'écran (028, FR-007) ; lecture locale. */
  screenContext(projectId: string, ref: ScreenRef): Promise<ScreenLabel> {
    let params = new HttpParams().set('kind', ref.kind);
    if (ref.kind === 'JIRA_ISSUE') {
      params = params.set('key', ref.key);
    } else {
      params = params.set('sessionId', ref.sessionId);
      if (ref.kind === 'VERSION') {
        params = params.set('version', ref.version);
      }
    }
    return firstValueFrom(
      this.http.get<ScreenLabel>(`/api/projects/${encodeURIComponent(projectId)}/screen-context`, {
        params,
        headers: SILENT,
      }),
    );
  }

  retry(id: string, userMessageId: string): Promise<Started> {
    return firstValueFrom(
      this.http.post<Started>(
        `/api/conversations/${encodeURIComponent(id)}/messages/${encodeURIComponent(userMessageId)}/retry`,
        {},
        { headers: SILENT },
      ),
    );
  }

  stop(id: string, turnId: string): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(
        `/api/conversations/${encodeURIComponent(id)}/turns/${encodeURIComponent(turnId)}`,
        {
          headers: SILENT,
        },
      ),
    );
  }

  /** Besoin et points proposés par l'agent ; rien n'est enregistré. */
  needDraft(id: string): Promise<NeedDraft> {
    return firstValueFrom(
      this.http.post<NeedDraft>(
        `/api/conversations/${encodeURIComponent(id)}/need-draft`,
        {},
        { headers: SILENT },
      ),
    );
  }

  /** Démarre la spécification avec le brouillon relu ; elle reste liée à la conversation. */
  specify(id: string, draft: NeedDraft): Promise<SessionDetail> {
    return firstValueFrom(
      this.http.post<SessionDetail>(
        `/api/conversations/${encodeURIComponent(id)}/specifications`,
        draft,
        {
          headers: SILENT,
        },
      ),
    );
  }

  /** Conversation dont vient une spécification ; `null` si aucune. */
  origin(sessionId: string): Promise<{ id: string; name: string } | null> {
    return firstValueFrom(
      this.http.get<{ id: string; name: string } | null>(
        `/api/sessions/${encodeURIComponent(sessionId)}/conversation`,
      ),
    );
  }

  follow(id: string, turnId: string, onEvent: (event: TurnEvent) => void): TurnStream {
    return this.opener(
      `/api/conversations/${encodeURIComponent(id)}/turns/${encodeURIComponent(turnId)}/events`,
      onEvent,
    );
  }

  /** Changements que la discussion avance, à cocher avant la rédaction (011) ; rien n'est gardé. */
  changes(id: string): Promise<ChangeCandidate[]> {
    return firstValueFrom(
      this.http.post<{ changes: ChangeCandidate[] }>(
        `/api/conversations/${encodeURIComponent(id)}/proposals/candidates`,
        {},
        { headers: SILENT },
      ),
    ).then((r) => r.changes);
  }

  /**
   * « Proposer une nouvelle version » (011) : les changements retenus entrent dans la discussion
   * (`message`), puis la rédaction se suit par `follow`.
   */
  propose(id: string, changes: string[] = []): Promise<ProposalStarted> {
    return firstValueFrom(
      this.http.post<ProposalStarted>(
        `/api/conversations/${encodeURIComponent(id)}/proposals`,
        { changes },
        { headers: SILENT },
      ),
    );
  }

  /** Proposition en attente de relecture ; 404 si elle a expiré ou a été prise. */
  proposal(sessionId: string, proposalId: string): Promise<Proposal> {
    return firstValueFrom(
      this.http.get<Proposal>(
        `/api/sessions/${encodeURIComponent(sessionId)}/proposals/${encodeURIComponent(proposalId)}`,
        { headers: SILENT },
      ),
    );
  }

  /** Abandon : rien n'est créé. */
  discardProposal(sessionId: string, proposalId: string): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(
        `/api/sessions/${encodeURIComponent(sessionId)}/proposals/${encodeURIComponent(proposalId)}`,
        { headers: SILENT },
      ),
    );
  }

  /** Discussion suivie de la spécification (011) ; `null` s'il n'y en a pas encore. */
  discussion(sessionId: string): Promise<DiscussionView | null> {
    return firstValueFrom(
      this.http.get<DiscussionView | null>(
        `/api/sessions/${encodeURIComponent(sessionId)}/discussion`,
      ),
    );
  }

  /** Ouvre la discussion suivie (créée au besoin), ou en démarre une nouvelle avec `fresh`. */
  openDiscussion(sessionId: string, fresh = false): Promise<DiscussionView> {
    return firstValueFrom(
      this.http.post<DiscussionView>(
        `/api/sessions/${encodeURIComponent(sessionId)}/discussion`,
        { fresh },
        { headers: SILENT },
      ),
    );
  }
}
