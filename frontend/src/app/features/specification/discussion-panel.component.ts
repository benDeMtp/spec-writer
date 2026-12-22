import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnDestroy,
  OnInit,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { ConversationsApi, TurnStream } from '../../core/conversations/conversations.api';
import {
  ChangeCandidate,
  ConversationDetail,
  ConversationMessage,
  DiscussionView,
  ScreenRef,
  TurnEvent,
} from '../../core/conversations/conversations.model';
import { Proposal } from '../../core/jira/jira.model';
import { SessionsApi } from '../../core/sessions/sessions.api';
import { StoryNatureStore } from '../../core/sessions/story-nature.store';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { ElapsedComponent } from '../../shared/ui/elapsed.component';
import { ChangePickerComponent } from './change-picker.component';
import { ConversationThreadComponent, reason } from '../conversation/conversation-thread.component';
import { RouterLink } from '@angular/router';

import { AgentContextLineComponent } from '../agent/agent-context-line.component';
/**
 * Discussion d'une spécification avec l'agent (011, US1, US3), à côté du document : contexte
 * (spécification et version discutées), fil de la conversation, nouvelle discussion. La discussion
 * porte toujours sur la dernière version ; le panneau le dit quand une version plus ancienne est
 * affichée. « Proposer une nouvelle version » fait réécrire la spécification d'après la discussion,
 * sans saisie (FR-008a) : la rédaction se suit ici, la relecture se fait à côté du document.
 */
@Component({
  selector: 'sw-discussion-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    AgentContextLineComponent,
    ChangePickerComponent,
    ConversationThreadComponent,
    ElapsedComponent,
    MatButtonModule,
    RouterLink,
  ],
  template: `
    <section class="discussion" aria-labelledby="discussion-title">
      <header class="top">
        <h2 id="discussion-title" [class.sw-visually-hidden]="embedded()">Discussion avec l’IA</h2>
        <div class="tools">
          <button mat-button type="button" [disabled]="busy() || running()" (click)="fresh()">
            {{ embedded() ? 'Nouvelle conversation de la story' : 'Nouvelle discussion' }}
          </button>
          @if (!embedded()) {
            <button
              mat-button
              type="button"
              [disabled]="proposing()"
              [attr.aria-describedby]="proposing() ? 'drafting-hint' : null"
              (click)="closed.emit()"
            >
              Fermer
            </button>
          }
        </div>
      </header>
      @if (proposing()) {
        <p id="drafting-hint" class="hint">
          {{ onTicket() ? 'L’agent retouche le texte du ticket' : 'L’agent rédige une nouvelle version' }} : le
          panneau pourra se fermer quand elle sera prête.
        </p>
      }
      @if (view(); as d) {
        @if (onTicket()) {
          @if (!embedded()) {
            <p class="context">Contexte : texte du ticket de {{ d.specificationName }}</p>
          }
        } @else if (embedded()) {
          @if (displayedVersion() !== d.version) {
            <p class="older" role="note">
              Vos questions portent sur la version {{ displayedVersion() }} affichée. Une nouvelle version
              proposée part de la version {{ d.version }}, la plus récente.
            </p>
          }
        } @else {
          <p class="context">Contexte : {{ d.specificationName }}, version {{ d.version }}</p>
          @if (displayedVersion() !== d.version) {
            <p class="older" role="note">
              Vous consultez la version {{ displayedVersion() }}. La discussion porte sur la version
              {{ d.version }}, la plus récente.
            </p>
          }
        }
      } @else if (!problem()) {
        <p class="hint" role="status">Ouverture de la discussion…</p>
      }
      @if (problem() && !view()) {
        <p class="problem" role="alert">{{ problem() }}</p>
      }
      <sw-conversation-thread
        #thread
        [conversationId]="view()?.conversationId ?? null"
        [projectId]="projectId()"
        [memoryUntil]="memoryUntil()"
        [internalLink]="internalLink()"
        [(messages)]="messages"
        [screen]="screen()"
        [withoutContext]="withoutContext()"
        placeholder="Votre question sur la spécification…"
        (finished)="onFinished($event)"
      >
        <div swComposerTop>
          @if (embedded()) {
            <sw-agent-context-line />
          }
          <!-- l'échec s'affiche là où l'action a été lancée, au-dessus de la saisie -->
          @if (problem() && view()) {
            <div class="problem" role="alert" data-testid="discussion-problem">
              <p>{{ problem() }}</p>
              @if (useCaseRequired()) {
                <!-- 030 (R4) : une story fonctionnelle garde un use case ; la passer en technique -->
                <button mat-stroked-button type="button" (click)="makeTechnical()">Passer en story technique</button>
              }
              @if (retryable() && canPropose()) {
                <button mat-stroked-button type="button" (click)="retry()">Réessayer</button>
              }
              @if (internal()) {
                <p>Le détail technique est dans le <a routerLink="/journal">journal</a>.</p>
              }
            </div>
          }
          @if (candidates(); as found) {
            <sw-change-picker
              [candidates]="found"
              [action]="onTicket() ? 'Rédiger la retouche' : 'Rédiger la version'"
              (confirmed)="propose($event)"
              (cancelled)="cancelPick()"
            />
          }
          @if (listing()) {
            <p class="hint" role="status">
              L’agent relève les changements avancés par la discussion…
            </p>
          }
          @if (proposing()) {
            <details class="thinking live">
              <summary>
                <span class="activity">{{ activity() }}</span>
                <sw-elapsed [since]="proposingSince()" />
              </summary>
              <div class="reasoning">
                @if (proposingReasoning()) {
                  <p>{{ proposingReasoning() }}</p>
                } @else {
                  <p class="hint">Le modèle n’a pas encore partagé sa réflexion.</p>
                }
                <p class="hint">Résumé de sa réflexion rédigé par le modèle, souvent en anglais.</p>
              </div>
            </details>
          }
          @if (unchanged(); as why) {
            <p class="unchanged" role="note">
              Aucun changement établi par la discussion : {{ sentence(why) }} Précisez ce qui doit
              changer dans un message, puis proposez à nouveau.
            </p>
          }
          @if (proposeHint(); as hint) {
            <p id="propose-hint" class="hint propose-hint">{{ hint }}</p>
          }
        </div>
        <button
          #proposeButton
          swComposerAction
          mat-stroked-button
          type="button"
          [disabled]="!canPropose()"
          [attr.aria-describedby]="proposeHint() ? 'propose-hint' : null"
          [attr.aria-expanded]="candidates() !== null"
          (click)="pick()"
        >
          {{ onTicket() ? 'Proposer une retouche du texte' : 'Proposer une nouvelle version' }}
        </button>
      </sw-conversation-thread>
    </section>
  `,
  styles: `
    .discussion {
      padding: 1rem 1.25rem 0;
      background: var(--sw-sheet);
      border: 1px solid var(--sw-rule);
      border-left: 3px solid var(--sw-pencil);
      border-radius: var(--sw-radius-sheet);
    }
    .top {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      justify-content: space-between;
      gap: 0.25rem 1rem;
    }
    h2 {
      margin: 0;
      font-family: var(--sw-font-doc);
      font-size: var(--sw-step-1);
    }
    .tools {
      display: flex;
      gap: 0.25rem;
    }
    .context {
      margin: 0.25rem 0 0.5rem;
      font-weight: 600;
      overflow-wrap: anywhere;
    }
    .older {
      margin: 0 0 0.5rem;
      padding-left: 0.6rem;
      border-left: 3px solid var(--sw-outcome);
    }
    .hint {
      color: var(--sw-ink-soft);
    }
    .propose-hint {
      margin: 0 0 0.5rem;
      font-size: var(--sw-step--1, 0.875rem);
    }
    .thinking {
      margin: 0 0 0.75rem;
      padding: 0.5rem 0.75rem;
      border-left: 3px solid var(--sw-pencil);
      background: var(--sw-paper, transparent);
    }
    .thinking summary {
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
      cursor: pointer;
      font-weight: 600;
    }
    .reasoning {
      max-height: 10rem;
      overflow-y: auto;
    }
    .reasoning p {
      margin: 0.5rem 0 0;
      white-space: pre-wrap;
    }
    .unchanged {
      margin: 0 0 0.75rem;
      padding-left: 0.6rem;
      border-left: 3px solid var(--sw-outcome);
    }
    .problem {
      margin: 0 0 0.5rem;
      padding: 0.5rem 0.75rem;
      border-left: 4px solid var(--mat-sys-error, #b3261e);
    }
  `,
})
export class DiscussionPanelComponent implements OnInit, OnDestroy {
  readonly sessionId = input.required<string>();
  readonly projectId = input.required<string | null>();
  /** Version affichée à côté du panneau. */
  readonly displayedVersion = input.required<number>();
  /** Lien de citation vers l'outil : vrai si l'écran l'a traité (section du document affiché). */
  readonly internalLink = input<((href: string) => boolean) | null>(null);
  readonly closed = output<void>();
  /** Nouvelle version proposée d'après la discussion, à relire à côté du document. */
  readonly proposed = output<Proposal>();
  /** 037 : retouche du texte du ticket proposée (story pas encore rédigée), relue sur la fiche. */
  readonly ticketProposed = output<string>();
  /** Rédaction en cours : la page ne ferme pas le panneau et prévient avant de quitter. */
  readonly drafting = output<boolean>();
  /** Rédaction lancée ailleurs, par la révision d'une séance (021) : le panneau la suit à l'ouverture. */
  readonly turn = input<string | null>(null);
  /** 028 : dans le panneau de l'agent, qui porte son propre en-tête et le bouton de fermeture. */
  readonly embedded = input(false);
  /** 028 : ce que montre l'écran, envoyé avec chaque question. */
  readonly screen = input<{ ref: ScreenRef; label: string } | null>(null);
  /** 029 : contexte retiré dans le panneau de l'agent. */
  readonly withoutContext = input(false);
  /** Conversation de la story ouverte (ou recommencée). */
  readonly opened = output<DiscussionView>();

  private readonly api = inject(ConversationsApi);
  private readonly sessions = inject(SessionsApi);
  private readonly natures = inject(StoryNatureStore);
  private readonly consent = inject(ConsentGate);
  private stream: TurnStream | null = null;
  private readonly thread = viewChild.required<ConversationThreadComponent>('thread');
  private readonly proposeButton = viewChild('proposeButton', {
    read: ElementRef<HTMLButtonElement>,
  });

  protected readonly view = signal<DiscussionView | null>(null);
  protected readonly messages = signal<ConversationMessage[]>([]);
  protected readonly memoryUntil = signal<number | null>(null);
  protected readonly problem = signal('');
  /** Le dernier échec est une erreur inattendue de l'outil : son détail est au journal. */
  protected readonly internal = signal(false);
  /** L'échec porte sur la rédaction : « Réessayer » la relance. */
  protected readonly retryable = signal(false);
  /** 030 : la rédaction d'une story fonctionnelle a échoué faute de use case. */
  protected readonly useCaseRequired = signal(false);
  /** Changements de la dernière rédaction demandée ici ; nuls pour celle lancée par une séance. */
  private lastChanges: string[] | null = null;
  protected readonly busy = signal(false);
  protected readonly proposing = signal(false);
  protected readonly proposingSince = signal<number | null>(null);
  protected readonly proposingReasoning = signal('');
  protected readonly unchanged = signal<string | null>(null);
  /** Changements relevés, à cocher ; nul hors de ce choix. */
  protected readonly candidates = signal<ChangeCandidate[] | null>(null);
  protected readonly listing = signal(false);
  /** Une proposition attend sa relecture : la page la signale par `reviewing`. */
  readonly reviewing = input(false);

  /** 037 : story pas encore rédigée, la discussion retouche le texte de son ticket. */
  protected onTicket(): boolean {
    return this.displayedVersion() === 0;
  }

  protected activity(): string {
    return this.onTicket() ? 'L’agent retouche le texte du ticket' : 'L’agent rédige une nouvelle version';
  }

  protected running(): boolean {
    return this.messages().some((m) => m.state === 'RUNNING');
  }

  protected canPropose(): boolean {
    return (
      !this.proposeHint() &&
      !this.busy() &&
      !this.proposing() &&
      !this.listing() &&
      this.candidates() === null &&
      !!this.view()
    );
  }

  /** Pourquoi « Proposer une nouvelle version » est indisponible ; vide sinon. */
  protected proposeHint(): string {
    if (this.reviewing()) {
      return this.onTicket()
        ? 'Une proposition attend votre relecture sur la fiche de la story.'
        : 'Une proposition attend votre relecture à côté du document.';
    }
    if (this.running()) {
      return 'Disponible quand l’agent aura fini de répondre.';
    }
    if (!this.messages().some((m) => m.role === 'USER')) {
      return 'Discutez d’abord de ce qui doit changer : la proposition se fonde sur la discussion.';
    }
    return '';
  }

  /** Rend le focus à la saisie de la discussion. */
  focus(): void {
    this.thread().focus();
  }

  /** Après l'application d'une version : la discussion passe à cette version (FR-011). */
  async refresh(): Promise<void> {
    const current = await this.api.discussion(this.sessionId()).catch(() => null);
    if (current && current.conversationId === this.view()?.conversationId) {
      this.view.set(current);
      this.thread().say(`La discussion porte maintenant sur la version ${current.version}.`);
    }
  }

  /** L'agent relève les changements avancés par la discussion ; la personne coche ceux à retenir. */
  protected async pick(): Promise<void> {
    const view = this.view();
    if (!view || !this.canPropose() || !(await this.consent.ensure('COPILOT'))) {
      return;
    }
    this.problem.set('');
    this.retryable.set(false);
    this.internal.set(false);
    this.unchanged.set(null);
    this.listing.set(true);
    try {
      const found = await this.api.changes(view.conversationId);
      this.candidates.set(found);
      this.thread().say(
        found.length
          ? `${found.length === 1 ? 'Un changement relevé' : `${found.length} changements relevés`} : cochez ceux à intégrer.`
          : 'Aucun changement relevé : décrivez ce qui doit changer.',
      );
    } catch (e) {
      this.problem.set(reason(e, 'Les changements n’ont pas pu être relevés. Réessayez.'));
    } finally {
      this.listing.set(false);
    }
  }

  /** 030 (R4) : la story passe en technique ; la rédaction peut être relancée aussitôt. */
  protected async makeTechnical(): Promise<void> {
    try {
      const detail = await this.sessions.setNature(this.sessionId(), 'TECHNICAL');
      this.useCaseRequired.set(false);
      this.problem.set('La story est maintenant technique. Réessayez la rédaction.');
      this.natures.announce(this.sessionId(), detail.nature ?? 'TECHNICAL');
      this.thread().say(this.problem());
    } catch (e) {
      this.problem.set(reason(e, 'La nature de la story n’a pas pu changer. Réessayez.'));
    }
  }

  /** Relance la dernière rédaction : mêmes changements, ou nouveau relevé après une séance. */
  protected async retry(): Promise<void> {
    this.retryable.set(false);
    this.useCaseRequired.set(false);
    if (this.lastChanges) {
      await this.propose(this.lastChanges);
    } else {
      await this.pick();
    }
  }

  protected cancelPick(): void {
    this.candidates.set(null);
    setTimeout(() => this.proposeButton()?.nativeElement.focus());
  }

  /** Les changements retenus entrent dans la discussion, puis l'agent rédige la version. */
  protected async propose(changes: string[]): Promise<void> {
    const view = this.view();
    if (!view || this.proposing()) {
      return;
    }
    this.candidates.set(null);
    setTimeout(() => this.thread().focus());
    this.lastChanges = changes;
    this.problem.set('');
    this.retryable.set(false);
    this.unchanged.set(null);
    this.proposingReasoning.set('');
    this.proposingSince.set(Date.now());
    this.proposing.set(true);
    this.drafting.emit(true);
    this.thread().say(`${this.activity()}.`);
    try {
      const { turnId, message } = await this.api.propose(view.conversationId, changes);
      if (message) {
        this.messages.update((all) => [
          ...all,
          { ...message, steps: message.steps ?? [], sources: message.sources ?? [] },
        ]);
        this.thread().scrollToEnd();
      }
      this.follow(view.conversationId, turnId);
    } catch (e) {
      this.endProposal();
      this.problem.set(reason(e, 'La proposition n’a pas pu démarrer. Réessayez.'));
    }
  }

  private follow(conversationId: string, turnId: string): void {
    this.stream = this.api.follow(conversationId, turnId, (e) => void this.onProposal(e));
  }

  /** Suit la rédaction lancée par la révision d'une séance, comme une proposition faite ici. */
  private followStarted(conversationId: string, turnId: string): void {
    this.lastChanges = null;
    this.problem.set('');
    this.retryable.set(false);
    this.unchanged.set(null);
    this.proposingReasoning.set('');
    this.proposingSince.set(Date.now());
    this.proposing.set(true);
    this.drafting.emit(true);
    this.thread().say('L’agent rédige la nouvelle version d’après la séance.');
    this.follow(conversationId, turnId);
  }

  private async onProposal(event: TurnEvent): Promise<void> {
    switch (event.type) {
      case 'started':
        this.proposingSince.set(Date.parse(event.at));
        return;
      case 'reasoning':
        this.proposingReasoning.update((t) => t + event.text);
        return;
      case 'done':
        this.endProposal();
        if (event.proposalId && event.proposalKind === 'TICKET_TEXT') {
          this.ticketProposed.emit(event.proposalId);
          this.thread().say('Retouche du texte du ticket proposée : relisez les différences.');
        } else if (event.proposalId) {
          try {
            this.proposed.emit(await this.api.proposal(this.sessionId(), event.proposalId));
            this.thread().say('Nouvelle version proposée : relisez les différences.');
          } catch (e) {
            this.problem.set(reason(e, 'La proposition n’a pas pu être lue. Réessayez.'));
          }
        } else if (event.unchanged) {
          this.unchanged.set(event.reason ?? '');
          this.thread().say('Aucun changement établi par la discussion.');
        }
        return;
      case 'error':
        this.endProposal();
        this.internal.set(event.code === 'INTERNAL_ERROR');
        this.useCaseRequired.set(event.code === 'USE_CASE_REQUIRED');
        this.problem.set(
          `${this.onTicket() ? 'La retouche du texte n’a pas pu être rédigée.' : 'La nouvelle version n’a pas pu être rédigée.'} ${event.userMessage}`,
        );
        this.retryable.set(true);
        this.thread().say(this.problem());
        return;
      case 'gone':
        this.endProposal();
        // l'issue d'un tour n'est gardée que quelques minutes : l'écran n'en sait plus rien
        this.problem.set('Le suivi de la rédaction a été perdu : son résultat n’est pas connu.');
        this.retryable.set(true);
        return;
      default:
        return;
    }
  }

  /** La raison du modèle, terminée par un point, avant la phrase qui suit. */
  protected sentence(text: string): string {
    const t = text.trim();
    return !t || /[.!?…]$/.test(t) ? t : `${t}.`;
  }

  private endProposal(): void {
    if (this.proposing()) {
      this.drafting.emit(false);
    }
    this.proposing.set(false);
    this.stream?.close();
    this.stream = null;
  }

  async ngOnInit(): Promise<void> {
    // lue avant l'ouverture : la page retire le paramètre de l'adresse dès que la rédaction est suivie
    const turn = this.turn();
    await this.open(false);
    const view = this.view();
    if (turn && view) {
      this.followStarted(view.conversationId, turn);
    }
  }

  ngOnDestroy(): void {
    this.stream?.close();
  }

  protected async fresh(): Promise<void> {
    await this.open(true);
  }

  /** Après chaque réponse : la discussion peut porter sur une version plus récente. */
  protected async onFinished(detail: ConversationDetail): Promise<void> {
    this.memoryUntil.set(detail.memoryUntil);
    const current = await this.api.discussion(this.sessionId()).catch(() => null);
    if (current && current.conversationId === this.view()?.conversationId) {
      this.view.set(current);
    }
  }

  private async open(fresh: boolean): Promise<void> {
    this.busy.set(true);
    this.candidates.set(null);
    this.problem.set('');
    this.thread().reset();
    try {
      const view = await this.api.openDiscussion(this.sessionId(), fresh);
      const detail = await this.api.get(view.conversationId);
      this.view.set(view);
      this.opened.emit(view);
      this.messages.set(detail.messages);
      this.memoryUntil.set(detail.memoryUntil);
      const running = detail.messages.find((m) => m.state === 'RUNNING');
      if (running) {
        this.thread().resume(view.conversationId, running.id);
      }
      this.thread().say(
        fresh
          ? 'Nouvelle discussion ouverte.'
          : `Discussion de la version ${view.version} ouverte.`,
      );
      setTimeout(() => this.thread().focus());
    } catch (e) {
      this.problem.set(reason(e, 'La discussion n’a pas pu être ouverte. Réessayez.'));
    } finally {
      this.busy.set(false);
    }
  }
}
