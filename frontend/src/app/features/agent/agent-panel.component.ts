import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  effect,
  inject,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { Router } from '@angular/router';
import { AgentContext } from '../../core/agent/agent-context';
import { AgentPanelStore } from '../../core/agent/agent-panel.store';
import { ConversationsApi } from '../../core/conversations/conversations.api';
import {
  ConversationDetail,
  ConversationMessage,
  ConversationSummary,
  DiscussionView,
} from '../../core/conversations/conversations.model';
import { ProjectsStore } from '../../core/projects/projects.store';
import { ConversationListComponent } from '../conversation/conversation-list.component';
import { ConversationThreadComponent, reason } from '../conversation/conversation-thread.component';
import { DiscussionPanelComponent } from '../specification/discussion-panel.component';
import { AgentContextLineComponent } from './agent-context-line.component';

/**
 * Panneau de l'agent (028, US1 à US4), à côté de l'écran, d'une page à l'autre : la conversation
 * choisie par `AgentPanelStore`, ce que l'agent voit de l'écran, l'historique, la vue plein écran.
 * Sur une version de spécification, la conversation de la story y ajoute « Proposer une nouvelle
 * version » (discussion 011), la relecture restant à côté du document.
 */
@Component({
  selector: 'sw-agent-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    AgentContextLineComponent,
    ConversationListComponent,
    ConversationThreadComponent,
    DiscussionPanelComponent,
    MatButtonModule,
  ],
  host: { '(keydown.escape)': 'onEscape($event)' },
  template: `
    <header class="top">
      <h2 id="agent-panel-title" tabindex="-1">{{ title() }}</h2>
      <div class="tools">
        <button
          mat-button
          type="button"
          [attr.aria-expanded]="history()"
          aria-controls="agent-history"
          (click)="toggleHistory()"
        >
          Historique
        </button>
        <button mat-button type="button" [disabled]="running()" (click)="startFree()">Nouvelle conversation</button>
        <button mat-button type="button" (click)="expand()">Agrandir</button>
        <button
          mat-button
          type="button"
          [disabled]="store.drafting()"
          [attr.aria-describedby]="store.drafting() ? 'agent-drafting' : null"
          (click)="close()"
        >
          Fermer
        </button>
      </div>
    </header>
    @if (store.drafting()) {
      <p id="agent-drafting" class="hint">L’agent rédige une nouvelle version : le panneau se fermera ensuite.</p>
    }
    @if (history()) {
      <div id="agent-history" class="history">
        <sw-conversation-list
          [threads]="threads()"
          [currentId]="store.conversationId()"
          [inPanel]="true"
          (created)="startFree()"
          (opened)="open($event)"
          (changed)="onListChanged($event)"
        />
      </div>
    }
    @if (host(); as h) {
      <sw-discussion-panel
        #discussion
        [embedded]="true"
        [sessionId]="h.sessionId"
        [projectId]="h.projectId"
        [displayedVersion]="h.displayedVersion"
        [internalLink]="h.internalLink"
        [reviewing]="h.reviewing"
        [turn]="h.turn"
        [screen]="context.screen()"
        [withoutContext]="context.withdrawn()"
        (opened)="onDiscussionOpened($event)"
        (proposed)="store.proposal.set($event)"
        (ticketProposed)="store.ticketProposal.set({ sessionId: h.sessionId, id: $event })"
        (drafting)="store.drafting.set($event)"
      />
    } @else {
      @if (problem()) {
        <p class="problem" role="alert">{{ problem() }}</p>
      }
      <sw-conversation-thread
        #thread
        [conversationId]="store.conversationId()"
        [projectId]="projects.currentId()"
        [memoryUntil]="memoryUntil()"
        [prepare]="prepare"
        [screen]="context.screen()"
        [withoutContext]="context.withdrawn()"
        [(messages)]="messages"
        (finished)="onFinished($event)"
      >
        <div swComposerTop>
          <sw-agent-context-line />
        </div>
      </sw-conversation-thread>
    }
  `,
  styles: `
    :host {
      display: flex;
      flex-direction: column;
      gap: 0.5rem;
      min-height: 0;
      padding: 0.75rem 1rem 0;
    }
    .top {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      justify-content: space-between;
      gap: 0.25rem 0.5rem;
    }
    h2 {
      margin: 0;
      font-family: var(--sw-font-doc);
      font-size: var(--sw-step-1);
      overflow-wrap: anywhere;
    }
    .tools {
      display: flex;
      flex-wrap: wrap;
      gap: 0.125rem;
    }
    .history {
      max-height: 40vh;
      overflow-y: auto;
      border-bottom: 1px solid var(--sw-rule);
    }
    .hint {
      margin: 0;
      color: var(--sw-ink-soft);
    }
    .problem {
      margin: 0;
      padding: 0.5rem 0.75rem;
      border-left: 4px solid var(--mat-sys-error, #b3261e);
    }
  `,
})
export class AgentPanelComponent {
  protected readonly store = inject(AgentPanelStore);
  protected readonly context = inject(AgentContext);
  protected readonly projects = inject(ProjectsStore);
  private readonly api = inject(ConversationsApi);
  private readonly router = inject(Router);
  private readonly hostEl = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly thread = viewChild<ConversationThreadComponent>('thread');
  private readonly discussion = viewChild<DiscussionPanelComponent>('discussion');

  protected readonly messages = signal<ConversationMessage[]>([]);
  protected readonly memoryUntil = signal<number | null>(null);
  protected readonly name = signal<string | null>(null);
  protected readonly problem = signal('');
  protected readonly history = signal(false);
  protected readonly threads = signal<ConversationSummary[]>([]);
  protected readonly running = computed(() => this.messages().some((m) => m.state === 'RUNNING'));

  /** Discussion de la story affichée en version, sauf si une autre conversation a été choisie. */
  protected readonly host = computed(() => {
    const h = this.store.host();
    return h && this.store.story() === h.sessionId ? h : null;
  });

  protected readonly title = computed(() => {
    const pending = this.store.pending();
    if (this.host()) {
      return 'Conversation de la story';
    }
    if (pending) {
      return pending.kind === 'story' ? 'Nouvelle conversation de la story' : 'Nouvelle conversation';
    }
    return this.name() ?? 'Agent';
  });

  /** Conversation créée ici au premier envoi : le fil l'a déjà, il ne faut pas la relire. */
  private adopted: string | null = null;
  protected readonly prepare = async (): Promise<string | null> => {
    const created = this.store.conversationId() ? null : true;
    const id = await this.store.ensureConversation();
    if (created) {
      this.adopted = id;
    }
    return id;
  };

  constructor() {
    // conversation affichée : relue, et son tour en cours repris
    effect(() => {
      const id = this.store.conversationId();
      const discussing = !!this.host();
      untracked(() => void this.load(discussing ? null : id));
    });
    // question posée depuis l'accueil, envoyée dès que le fil est là
    effect(() => {
      const question = this.store.question();
      const thread = this.thread();
      if (question && thread) {
        untracked(() => {
          this.store.question.set(null);
          void thread.ask(question);
        });
      }
    });
    effect(() => {
      if (this.store.focusRequests()) {
        untracked(() => setTimeout(() => (this.discussion() ?? this.thread())?.focus()));
      }
    });
    effect(() => {
      if (this.store.refreshRequests()) {
        untracked(() => void this.discussion()?.refresh());
      }
    });
    // à l'ouverture, le focus va à la saisie
    setTimeout(() => (this.discussion() ?? this.thread())?.focus());
  }

  protected async toggleHistory(): Promise<void> {
    this.history.update((v) => !v);
    if (this.history()) {
      await this.refreshThreads();
    }
  }

  protected startFree(): void {
    this.history.set(false);
    this.store.startFree();
    setTimeout(() => this.thread()?.focus());
  }

  protected open(t: ConversationSummary): void {
    this.history.set(false);
    this.store.select(t.id, t.specification?.sessionId ?? null);
    setTimeout(() => (this.discussion() ?? this.thread())?.focus());
  }

  protected async onListChanged(change: { deleted?: string }): Promise<void> {
    if (change.deleted) {
      this.store.forget(change.deleted);
    }
    await this.refreshThreads();
    const current = this.threads().find((t) => t.id === this.store.conversationId());
    if (current) {
      this.name.set(current.name);
    }
  }

  protected onDiscussionOpened(view: DiscussionView): void {
    const story = this.store.host()?.sessionId ?? null;
    if (this.store.conversationId() !== view.conversationId) {
      this.store.select(view.conversationId, story);
    }
  }

  protected onFinished(detail: ConversationDetail): void {
    this.memoryUntil.set(detail.memoryUntil);
    this.name.set(detail.name);
  }

  /** Vue plein écran : la même conversation, avec l'historique à gauche. */
  protected async expand(): Promise<void> {
    const id = this.store.conversationId();
    await this.router.navigate(id ? ['/conversations', id] : ['/conversation']);
  }

  protected close(): void {
    this.store.hide();
    setTimeout(() => document.getElementById('agent-toggle')?.focus());
  }

  protected onEscape(event: Event): void {
    const target = event.target as HTMLElement | null;
    // Échap dans la saisie arrête d'abord une réponse en cours, comme sur la page Conversation
    if (event.defaultPrevented || (this.running() && target?.tagName === 'TEXTAREA')) {
      return;
    }
    // Échap referme d'abord ce qui est ouvert dans le panneau : choix des changements, liste des mentions @
    if (target?.closest('sw-change-picker, [aria-expanded="true"]')) {
      return;
    }
    if (this.hostEl.nativeElement.contains(target)) {
      event.preventDefault();
      this.close();
    }
  }

  private async refreshThreads(): Promise<void> {
    const projectId = this.projects.currentId();
    if (projectId) {
      this.threads.set(await this.api.list(projectId).catch(() => []));
    }
  }

  private async load(id: string | null): Promise<void> {
    if (id && id === this.adopted) {
      this.adopted = null;
      return;
    }
    this.thread()?.reset();
    this.problem.set('');
    if (!id) {
      this.messages.set([]);
      this.memoryUntil.set(null);
      this.name.set(null);
      return;
    }
    try {
      const detail = await this.api.get(id);
      if (this.store.conversationId() !== id) {
        return;
      }
      this.messages.set(detail.messages);
      this.memoryUntil.set(detail.memoryUntil);
      this.name.set(detail.name);
      const running = detail.messages.find((m) => m.state === 'RUNNING');
      if (running) {
        this.thread()?.resume(id, running.id);
      }
    } catch (e) {
      // conversation disparue : le panneau repart d'une conversation libre vide
      this.problem.set(reason(e, 'La conversation n’a pas pu être ouverte.'));
      this.store.startFree();
    }
  }
}
