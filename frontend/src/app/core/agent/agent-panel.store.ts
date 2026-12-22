import { Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter, map } from 'rxjs';
import { PresentationService } from '../interviews/presentation';
import { ConversationsApi } from '../conversations/conversations.api';
import { screenStory } from '../conversations/conversations.model';
import { Proposal } from '../jira/jira.model';
import { ProjectsStore } from '../projects/projects.store';
import { AgentContext } from './agent-context';

const OPEN_KEY = 'sw.agentPanelOpen';
const WIDTH_KEY = 'sw.agentPanelWidth';
export const AGENT_PANEL_MIN = 320;
export const AGENT_PANEL_DEFAULT = 420;

/**
 * Version de spécification affichée qui accueille la discussion de sa story (011, 028 R8) : le
 * panneau y ajoute « Proposer une nouvelle version », la relecture reste à côté du document.
 */
export interface DiscussionHost {
  sessionId: string;
  projectId: string | null;
  displayedVersion: number;
  internalLink: ((href: string) => boolean) | null;
  /** Rédaction lancée par la révision d'une séance (021), à suivre à l'ouverture. */
  turn: string | null;
  reviewing: boolean;
}

/** Conversation vide, créée au premier envoi : celle d'une story, ou une conversation libre. */
export type PendingConversation = { kind: 'story'; sessionId: string } | { kind: 'free' };

function stored(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function store(key: string, value: string): void {
  try {
    localStorage.setItem(key, value);
  } catch {
    // stockage indisponible : l'état vaut pour la session
  }
}

/**
 * État du panneau de l'agent (028, R7) : ouvert ou fermé, largeur, conversation affichée.
 * - Sur l'écran d'une story ou d'une de ses versions : la conversation de la story, ou une
 *   conversation vide qui lui sera rattachée au premier envoi.
 * - Ailleurs : la conversation affichée reste ; à défaut, la dernière conversation libre, ou une
 *   conversation libre vide.
 * - « Nouvelle conversation » : libre, gardée jusqu'au prochain écran d'une autre story.
 * - Changement de projet : on repart de zéro, jamais une conversation d'un autre projet.
 */
@Injectable({ providedIn: 'root' })
export class AgentPanelStore {
  private readonly api = inject(ConversationsApi);
  private readonly projects = inject(ProjectsStore);
  private readonly context = inject(AgentContext);
  private readonly router = inject(Router);
  private readonly presentation = inject(PresentationService);
  private readonly url = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      map(() => this.router.url),
    ),
    { initialValue: this.router.url },
  );

  /**
   * L'agent est proposé partout dans le projet, sauf au premier lancement, en présentation de
   * séance (021) et sur la vue plein écran de la conversation, qui le montre déjà.
   */
  readonly available = computed(() => {
    const path = this.url().split(/[?#]/)[0];
    return (
      !this.presentation.active() &&
      !path.startsWith('/premiers-pas') &&
      path !== '/conversation' &&
      !path.startsWith('/conversations/')
    );
  });
  /** Panneau affiché : ouvert, et l'écran l'accepte. */
  readonly visible = computed(() => this.open() && this.available());

  readonly open = signal(stored(OPEN_KEY) === '1');
  readonly width = signal(Math.max(AGENT_PANEL_MIN, Number(stored(WIDTH_KEY)) || AGENT_PANEL_DEFAULT));
  readonly conversationId = signal<string | null>(null);
  readonly pending = signal<PendingConversation | null>(null);
  /** Story dont la conversation est affichée ; nulle pour une conversation libre. */
  readonly story = signal<string | null>(null);
  /** Question posée ailleurs (accueil), à envoyer dès que le panneau est prêt. */
  readonly question = signal<string | null>(null);
  /** Nouvelle version proposée par la conversation de la story, relue à côté du document (R8). */
  readonly proposal = signal<Proposal | null>(null);
  /** 037 : retouche du texte du ticket proposée par la discussion, relue sur la fiche de la story. */
  readonly ticketProposal = signal<{ sessionId: string; id: string } | null>(null);
  /** Écran de version qui accueille la discussion ; nul ailleurs, ou sur une story implémentée. */
  readonly host = signal<DiscussionHost | null>(null);
  /** L'agent rédige une nouvelle version : le panneau reste ouvert. */
  readonly drafting = signal(false);
  /** Demandes de l'écran : rendre le focus à la saisie, relire la discussion après une version. */
  readonly focusRequests = signal(0);
  readonly refreshRequests = signal(0);

  /** Story de l'écran précédent : on ne change de conversation qu'en changeant de story. */
  private lastScreenStory: string | null = null;
  private projectId: string | null = null;
  private keepNext = false;
  private loading = 0;

  constructor() {
    effect(() => {
      const open = this.open();
      this.context.active.set(open && this.available());
      store(OPEN_KEY, open ? '1' : '0');
    });
    effect(() => {
      const projectId = this.projects.currentId();
      const story = screenStory(this.context.ref());
      const open = this.open() && this.available();
      untracked(() => void this.follow(projectId, story, open));
    });
  }

  toggle(): void {
    this.open.update((v) => !v);
  }

  show(): void {
    this.open.set(true);
  }

  hide(): void {
    if (!this.drafting()) {
      this.open.set(false);
    }
  }

  focus(): void {
    this.show();
    this.focusRequests.update((n) => n + 1);
  }

  setWidth(px: number): void {
    this.width.set(Math.max(AGENT_PANEL_MIN, Math.round(px)));
    store(WIDTH_KEY, String(this.width()));
  }

  /** Conversation libre vide, même sur une story (FR-011b). */
  startFree(): void {
    this.loading++;
    this.conversationId.set(null);
    this.story.set(null);
    this.pending.set({ kind: 'free' });
  }

  /**
   * Conversation choisie dans l'historique ; `story` : celle à laquelle elle est rattachée. `keep` :
   * elle reste affichée sur l'écran suivant, même s'il montre une autre story (retour de la vue plein écran).
   */
  select(conversationId: string, story: string | null = null, keep = false): void {
    this.loading++;
    this.keepNext = keep;
    this.pending.set(null);
    this.story.set(story);
    this.conversationId.set(conversationId);
  }

  /**
   * « Discuter avec l'IA » sur une story : le panneau s'ouvre sur sa conversation, même si une autre
   * était affichée ; sur une version, la discussion l'ouvre (ou la crée) elle-même.
   */
  openStory(sessionId: string): void {
    this.show();
    if (this.story() === sessionId && (this.conversationId() || this.pending())) {
      return;
    }
    this.loading++;
    this.lastScreenStory = sessionId;
    this.story.set(sessionId);
    this.conversationId.set(null);
    this.pending.set({ kind: 'story', sessionId });
    const ticket = this.loading;
    void this.api
      .discussion(sessionId)
      .catch(() => null)
      .then((view) => {
        if (view && ticket === this.loading && !this.conversationId()) {
          this.pending.set(null);
          this.conversationId.set(view.conversationId);
        }
      });
  }

  /** Question posée ailleurs : le panneau s'ouvre sur une conversation libre et l'envoie. */
  ask(text: string): void {
    this.startFree();
    this.question.set(text);
    this.show();
  }

  /** Nouvelle conversation de la story affichée : la précédente reste dans l'historique. */
  async freshStory(): Promise<void> {
    const story = this.story() ?? screenStory(this.context.ref());
    if (!story) {
      return;
    }
    const view = await this.api.openDiscussion(story, true);
    this.select(view.conversationId, story);
  }

  /** Crée au premier envoi la conversation vide affichée ; renvoie son identifiant. */
  async ensureConversation(): Promise<string | null> {
    const id = this.conversationId();
    if (id) {
      return id;
    }
    const pending = this.pending();
    const projectId = this.projects.currentId();
    if (!pending || !projectId) {
      return null;
    }
    const created =
      pending.kind === 'story'
        ? (await this.api.openDiscussion(pending.sessionId)).conversationId
        : (await this.api.create(projectId)).id;
    this.pending.set(null);
    this.conversationId.set(created);
    return created;
  }

  /** Conversation supprimée depuis l'historique : si c'était l'affichée, on repart d'une libre vide. */
  forget(conversationId: string): void {
    if (this.conversationId() === conversationId) {
      this.startFree();
    }
  }

  private async follow(projectId: string | null, story: string | null, open: boolean): Promise<void> {
    if (projectId !== this.projectId) {
      // premier projet connu : ce qui a été choisi avant reste ; un vrai changement l'efface
      const changed = this.projectId !== null;
      this.projectId = projectId;
      this.lastScreenStory = null;
      if (changed) {
        this.conversationId.set(null);
        this.pending.set(null);
        this.story.set(null);
      }
    }
    if (!projectId || !open) {
      return;
    }
    if (this.keepNext && this.conversationId()) {
      this.keepNext = false;
      this.lastScreenStory = story;
      return;
    }
    const ticket = ++this.loading;
    if (story && story !== this.lastScreenStory) {
      this.lastScreenStory = story;
      const view = await this.api.discussion(story).catch(() => null);
      if (ticket !== this.loading) {
        return;
      }
      this.story.set(story);
      if (view) {
        this.pending.set(null);
        this.conversationId.set(view.conversationId);
      } else {
        this.conversationId.set(null);
        this.pending.set({ kind: 'story', sessionId: story });
      }
      return;
    }
    if (!story) {
      this.lastScreenStory = null;
    }
    if (this.conversationId() || this.pending()) {
      return;
    }
    const list = await this.api.list(projectId).catch(() => []);
    if (ticket !== this.loading || this.conversationId() || this.pending()) {
      return;
    }
    const free = list
      .filter((c) => !c.specification)
      .sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))[0];
    this.story.set(null);
    if (free) {
      this.conversationId.set(free.id);
    } else {
      this.pending.set({ kind: 'free' });
    }
  }
}
