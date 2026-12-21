import {
  ChangeDetectionStrategy,
  DestroyRef,
  Component,
  OnInit,
  afterNextRender,
  computed,
  effect,
  inject,
  Injector,
  input,
  signal,
  untracked,
  viewChild,
  viewChildren,
} from '@angular/core';
import { TicketTextComponent } from './ticket-text.component';
import { StoryNatureComponent } from '../../shared/ui/story-nature.component';
import { ImplementationStatusComponent } from '../../shared/ui/implementation-status.component';
import { SwDatePipe } from '../../shared/ui/sw-date.pipe';
import { TasksApi } from '../../core/tasks/tasks.api';
import { StoryFeatureComponent } from '../story-feature/story-feature.component';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { ConversationsApi } from '../../core/conversations/conversations.api';
import { SessionsApi } from '../../core/sessions/sessions.api';
import { Implementation, RelatedIssues, SessionDetail } from '../../core/sessions/sessions.model';
import { ProgressComponent } from './progress.component';
import { QuestionCardComponent } from './question-card.component';
import { RelatedChoice, RelatedIssuesComponent } from './related-issues.component';
import { count } from '../../shared/text';
import { AttachmentsComponent } from '../../shared/ui/attachments.component';
import { ElapsedComponent } from '../../shared/ui/elapsed.component';
import { ProjectFollower } from '../../core/projects/project-follower';
import { MarkdownComponent } from 'ngx-markdown';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { MatDialog } from '@angular/material/dialog';
import { firstValueFrom } from 'rxjs';
import { JiraApi } from '../../core/jira/jira.api';
import { TicketChange } from '../../core/jira/jira.model';
import { AppEventsService } from '../../core/events/app-events.service';
import {
  TicketChangeBannerComponent,
  TicketChangeChoice,
  TicketChangeConfirmComponent,
} from '../../shared/ui/ticket-change-banner.component';

/** Questionnaire : lots de questions, conclusion à tout moment, génération (US2). */
import { AgentContext } from '../../core/agent/agent-context';
import { AgentPanelStore } from '../../core/agent/agent-panel.store';
@Component({
  selector: 'sw-questionnaire-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    TicketTextComponent,
    TicketChangeBannerComponent,
    StoryNatureComponent,
    StoryFeatureComponent,
    ImplementationStatusComponent,
    SwDatePipe,
    ElapsedComponent,
    FormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    ProgressComponent,
    QuestionCardComponent,
    RelatedIssuesComponent,
    AttachmentsComponent,
    MarkdownComponent,
    RouterLink,
  ],
  template: `
    @if (session(); as s) {
      <h1>{{ s.name }}</h1>
      <!-- 030 : nature de la story, à dire avant la rédaction -->
      <sw-story-nature mode="menu" [sessionId]="s.id" [nature]="s.nature" />
      <!-- 029 : la feature de la story, donnée d'office à l'IA -->
      <sw-story-feature [sessionId]="s.id" />
      <!-- 032 : le statut d'implémentation se change aussi avant toute version -->
      <div class="implementation">
        <sw-implementation-status
          [sessionId]="s.id"
          [name]="s.name"
          [implementation]="s.implementation"
          [followsTasks]="followsTasks()"
          [written]="s.written !== false"
          (changed)="statusChanged($event)"
          (announce)="statusMessage.set($event)"
          (createTicket)="openVersion(s.latestVersion ?? 1)"
        />
        @if (locked()) {
          <p id="locked-reason" class="status warn">
            Implémentée le {{ s.implementation.implementedAt | swDate: 'd MMMM y' }} : cette
            spécification est implémentée. Ses réponses ne peuvent plus changer et elle ne se rédige
            plus. Rétablissez un statut antérieur pour la reprendre{{
              s.written ? ', ou créez une évolution depuis la spécification' : ''
            }}.
          </p>
        }
        <p class="status-announce" role="status" aria-live="polite">{{ statusMessage() }}</p>
      </div>
      @if (origin(); as o) {
        <p class="origin">
          Issue de la conversation <a [routerLink]="['/conversations', o.id]">{{ o.name }}</a>
        </p>
      }
      @if (ticketChange(); as change) {
        @if (change.pending) {
          <sw-ticket-change-banner
            [change]="change"
            [written]="!!s.written"
            [busy]="busy() || locked()"
            (take)="refreshTicket()"
            (integrate)="integrateTicket()"
          />
        }
      }
      @if (story()) {
        <section class="sheet story" aria-labelledby="story-title">
          <h2 id="story-title" tabindex="-1">Pas encore de spécification rédigée</h2>
          @if (s.linkedTicket; as t) {
            <p class="ticket">
              Story reprise telle quelle du ticket
              <a [href]="t.issueUrl" target="_blank" rel="noopener noreferrer"
                >{{ t.issueKey }}<span class="sw-visually-hidden"> (nouvel onglet)</span></a
              >.
            </p>
          }
          @for (w of s.warnings; track w) {
            <p class="status warn" role="alert">{{ w }}</p>
          }
          <div class="actions">
            <button
              mat-flat-button
              type="button"
              [disabled]="busy() || locked()"
              [attr.aria-describedby]="locked() ? 'locked-reason' : null"
              (click)="startWriting()"
            >
              Rédiger la spécification
            </button>
            <button mat-button type="button" (click)="discuss()">Discuter avec l'IA</button>
          </div>
          @if (busy()) {
            <p class="hint">
              <span role="status" aria-live="polite">{{ busyMessage() }}</span>
              <sw-elapsed [running]="busy()" />
            </p>
          }
          @if (s.linkedTicket) {
            <!-- 037 : le texte du ticket se retouche sans rédiger de spécification -->
            <sw-ticket-text
              [sessionId]="s.id"
              [locked]="locked()"
              (changed)="ticketTextChanged($event.text)"
              (reviewing)="ticketReviewing.set($event)"
            />
          } @else {
            <article class="document" aria-label="Texte du ticket">
              <markdown [data]="s.ticketText ?? s.need" />
            </article>
          }
        </section>
      } @else {
      <div class="sheet">
        <details class="need">
          <summary>Besoin initial</summary>
          <p>{{ s.need }}</p>
        </details>
        <sw-attachments [projectId]="s.projectId" [sessionId]="s.id" [disabled]="locked()" />
        <sw-progress
          [answered]="s.progress.answered"
          [skipped]="s.progress.skipped"
          [total]="s.progress.total"
        />

        @for (w of s.warnings; track w) {
          <p class="status warn" role="alert">{{ w }}</p>
        }

        @if (awaiting(); as r) {
          <sw-related-issues [sessionId]="s.id" [related]="r" (decided)="onDecided($event)" />
        } @else if (s.currentBatch.length) {
          @for (q of s.currentBatch; track q.id) {
            <sw-question-card
              [question]="q"
              [busy]="busy() || locked()"
              [projectId]="s.projectId"
              [sessionId]="s.id"
              (answered)="answer(q.id, $event)"
              (skipped)="skip(q.id)"
            />
          }
          <div class="conclude">
            <p class="hint">
              Vous pouvez terminer à tout moment : les questions restantes seront passées.
            </p>
            <button
              mat-stroked-button
              type="button"
              [disabled]="busy() || locked()"
              (click)="conclude()"
            >
              Terminer le questionnaire
            </button>
          </div>
        } @else {
          <section class="ready" aria-labelledby="ready-title">
            <h2 id="ready-title" tabindex="-1">
              {{ s.state === 'GENERATED' ? 'Spécification générée' : 'Questionnaire terminé' }}
            </h2>
            <p>
              {{ s.progress.answered }} réponse{{ s.progress.answered > 1 ? 's' : '' }} et
              {{ s.progress.skipped }} hypothèse{{ s.progress.skipped > 1 ? 's' : '' }} serviront à
              rédiger la spécification.
            </p>
            <button
              mat-flat-button
              type="button"
              [disabled]="busy() || locked()"
              (click)="generate()"
            >
              {{
                busy()
                  ? 'Rédaction en cours…'
                  : s.latestVersion
                    ? 'Générer à nouveau'
                    : 'Générer la spécification'
              }}
            </button>
            @if (s.latestVersion) {
              <button mat-button type="button" (click)="openVersion(s.latestVersion)">
                Voir la version {{ s.latestVersion }}
              </button>
            }
          </section>
        }
        @if (busy()) {
          <p class="hint">
            <span role="status" aria-live="polite">{{ busyMessage() }}</span>
            <sw-elapsed [running]="busy()" />
          </p>
        }

        <p class="announce" role="status" aria-live="polite">{{ revisionMessage() }}</p>

        @if (s.answeredQuestions.length) {
          <section class="answered" aria-labelledby="answered-title">
            <h2 id="answered-title">Réponses données</h2>
            <ul>
              @for (q of s.answeredQuestions; track q.id) {
                <li>
                  <p class="label">{{ q.label }}</p>
                  @if (editing() === q.id) {
                    <mat-form-field appearance="outline" class="edit">
                      <mat-label>Nouvelle réponse</mat-label>
                      <textarea
                        matInput
                        rows="3"
                        maxlength="5000"
                        [ngModel]="draft()"
                        (ngModelChange)="draft.set($event)"
                      ></textarea>
                    </mat-form-field>
                    <div class="edit-actions">
                      <button
                        mat-flat-button
                        type="button"
                        [disabled]="busy() || locked() || !draft().trim()"
                        (click)="revise(q.id)"
                      >
                        Enregistrer la modification
                      </button>
                      <button mat-button type="button" (click)="editing.set(null)">Annuler</button>
                    </div>
                  } @else {
                    <p class="value">
                      {{ q.answer }}
                      @if (q.state === 'SKIPPED') {
                        <span class="badge">Hypothèse</span>
                      }
                    </p>
                    <button
                      mat-button
                      type="button"
                      [disabled]="busy() || locked()"
                      (click)="startEdit(q.id, q.answer)"
                      [attr.aria-label]="'Modifier la réponse à : ' + q.label"
                    >
                      Modifier
                    </button>
                  }
                </li>
              }
            </ul>
          </section>
        }
      </div>
      }
    } @else {
      <p role="status" aria-live="polite">Chargement de la session…</p>
    }
  `,
  styles: `
    .origin {
      margin: -0.5rem 0 1rem;
      color: var(--sw-ink-soft);
    }
    h1 {
      margin: 0 0 1.5rem;
      font-family: var(--sw-font-doc);
      font-size: var(--sw-step-3);
      font-weight: 600;
    }
    .sheet {
      max-width: var(--sw-measure);
      padding: 1.5rem clamp(1rem, 3vw, 2rem);
      background: var(--sw-sheet);
      border: 1px solid var(--sw-rule);
      border-radius: var(--sw-radius-sheet);
    }
    .need {
      margin-bottom: 1.25rem;
    }
    .story h2 {
      margin: 0 0 0.5rem;
      font-size: var(--sw-step-1);
      outline: none;
    }
    .story .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
      margin: 1rem 0;
    }
    .document {
      padding-top: 1rem;
      border-top: 1px solid var(--sw-rule);
      font-family: var(--sw-font-doc);
      line-height: 1.65;
      overflow-wrap: anywhere;
    }
    .need summary,
    .answered summary {
      cursor: pointer;
      color: var(--sw-pencil);
    }
    .need p {
      font-family: var(--sw-font-doc);
      line-height: 1.65;
    }
    .status {
      margin: 1rem 0 0;
      padding: 0.5rem 0.75rem;
      border-left: 4px solid var(--sw-outcome);
      border-radius: var(--sw-radius-field);
    }
    .conclude,
    .ready {
      margin-top: 1.25rem;
      padding-top: 1.25rem;
      border-top: 1px solid var(--sw-rule);
    }
    .ready h2 {
      margin: 0 0 0.5rem;
      font-size: var(--sw-step-1);
      outline: none;
    }
    .hint {
      color: var(--sw-ink-soft);
    }
    .announce:empty,
    .status-announce:empty {
      display: none;
    }
    .answered {
      margin-top: 1.5rem;
      padding-top: 1.25rem;
      border-top: 1px solid var(--sw-rule);
    }
    .answered h2 {
      margin: 0 0 0.5rem;
      font-size: var(--sw-step-1);
    }
    .answered ul {
      list-style: none;
      margin: 0;
      padding: 0;
    }
    .answered li {
      margin-bottom: 0.75rem;
    }
    .label {
      margin: 0;
      font-weight: 650;
    }
    .value {
      margin: 0.25rem 0 0;
      font-family: var(--sw-font-doc);
    }
    .edit {
      width: 100%;
      margin-top: 0.5rem;
    }
    .edit-actions {
      display: flex;
      gap: 0.5rem;
    }
    .badge {
      margin-left: 0.5rem;
      padding: 0 0.5rem;
      border: 1px solid var(--sw-outcome);
      border-radius: 999px;
      color: var(--sw-outcome);
      font-size: var(--sw-step--1);
    }
  `,
})
export class QuestionnairePage implements OnInit {
  private readonly api = inject(SessionsApi);
  private readonly router = inject(Router);
  private readonly agent = inject(AgentPanelStore);
  private readonly agentContext = inject(AgentContext);
  /** 028 : la story affichée est le contexte de l'agent. */
  private readonly declared = effect((onCleanup) => {
    const ref = { kind: 'STORY' as const, sessionId: this.id() };
    this.agentContext.declare(ref);
    onCleanup(() => this.agentContext.clear(ref));
  });
  private readonly injector = inject(Injector);
  private readonly conversations = inject(ConversationsApi);
  private readonly follower = inject(ProjectFollower);
  private readonly consent = inject(ConsentGate);
  private readonly tasksApi = inject(TasksApi);
  private readonly jira = inject(JiraApi);
  private readonly dialog = inject(MatDialog);
  private readonly appEvents = inject(AppEventsService);
  /** 035 : ticket lié modifié dans Jira depuis le dernier échange. */
  protected readonly ticketChange = signal<TicketChange | null>(null);
  /** 035 : un changement du ticket de cette story, reçu sur le flux, met le bandeau à jour. */
  private readonly ticketEvents = effect(() => {
    const e = this.appEvents.ticketChanged();
    if (e && e.sessionId === this.id()) {
      void this.jira.ticketChange(e.sessionId).then(
        (change) => this.ticketChange.set(change),
        () => undefined,
      );
    }
  });

  /** Identifiant de session, lu dans l'URL. */
  readonly id = input.required<string>();
  /** 037 : `?discussion=1` ouvre la conversation de la story ; `tour` : rédaction lancée par une séance, à suivre. */
  readonly discussion = input<string | undefined>();
  readonly tour = input<string | undefined>();
  private readonly discussionOpened = effect(() => {
    if (this.discussion()) {
      untracked(() => this.agent.openStory(this.id()));
    }
  });

  protected readonly session = signal<SessionDetail | null>(null);
  /** Conversation dont vient la spécification (010, US2). */
  protected readonly origin = signal<{ id: string; name: string } | null>(null);
  /** Implémentée : verrouillée, aucune écriture possible (FR-026a de 002). */
  protected readonly locked = computed(
    () => this.session()?.implementation?.status === 'IMPLEMENTED',
  );
  protected readonly busy = signal(false);
  /** Des tâches sont suivies : « En cours » et « Implémentée » viennent d'elles (015, FR-020a). */
  protected readonly followsTasks = signal(false);
  /** Annonce du changement de statut (032, FR-005). */
  protected readonly statusMessage = signal('');
  protected readonly busyMessage = signal('');
  protected readonly editing = signal<string | null>(null);
  protected readonly draft = signal('');
  protected readonly revisionMessage = signal('');
  /** 026 : story reprise telle quelle, pas encore rédigée ni questionnée. */
  protected readonly story = computed(() => {
    const s = this.session();
    return (
      !!s &&
      s.origin === 'JIRA_IMPORT' &&
      s.written === false &&
      !s.currentBatch.length &&
      !s.answeredQuestions.length
    );
  });
  /** Tickets proches qui attendent un choix avant les questions (FR-034 de 002). */
  protected readonly awaiting = signal<RelatedIssues | null>(null);
  private readonly cards = viewChildren(QuestionCardComponent);
  /** 037 : texte du ticket affiché, relu après une reprise depuis Jira. */
  private readonly ticketText = viewChild(TicketTextComponent);
  /** 037 : une retouche proposée par l'IA attend sa relecture sur la fiche. */
  protected readonly ticketReviewing = signal(false);
  /** 037 : la story pas encore rédigée accueille la discussion, qui en retouche le texte du ticket. */
  private readonly hosting = effect(() => {
    const s = this.session();
    const host =
      s && this.story() && s.linkedTicket && !this.locked()
        ? {
            sessionId: s.id,
            projectId: s.projectId ?? null,
            displayedVersion: 0,
            internalLink: null,
            turn: this.tour() ?? null,
            reviewing: this.ticketReviewing(),
          }
        : null;
    untracked(() => {
      if (host) {
        this.agent.host.set(host);
      } else if (this.agent.host()?.sessionId === this.id()) {
        this.agent.host.set(null);
      }
    });
  });
  /** 037 : la retouche proposée dans le panneau se relit sur la fiche. */
  private readonly ticketProposals = effect(() => {
    const p = this.agent.ticketProposal();
    if (p && p.sessionId === untracked(() => this.id())) {
      untracked(() => {
        this.agent.ticketProposal.set(null);
        void this.ticketText()?.review(p.id);
      });
    }
  });
  private readonly released = inject(DestroyRef).onDestroy(() => {
    if (this.agent.host()?.sessionId === this.id()) {
      this.agent.host.set(null);
    }
  });
  private readonly firstPendingId = computed(() => this.session()?.currentBatch[0]?.id ?? null);

  async ngOnInit(): Promise<void> {
    void this.conversations.origin(this.id()).then(
      (o) => this.origin.set(o),
      () => undefined,
    );
    const detail = await this.api.get(this.id());
    // 032 : tâches illisibles = aucune tâche suivie, le statut reste modifiable
    void this.tasksApi.list(this.id()).then(
      (view) => this.followsTasks.set(view.progress.total > 0),
      () => undefined,
    );
    // 012 : un questionnaire d'un autre projet rend ce projet courant
    void this.follower.follow(detail.projectId).catch(() => undefined);
    void this.refreshStatus(detail.id, detail.jiraKey);
    if (detail.linkedTicket) {
      // 035 : le ticket lié est relu à l'ouverture ; Jira injoignable : le dernier état connu
      void this.jira
        .checkTicketChange(detail.id)
        .catch(() => this.jira.ticketChange(detail.id).catch(() => null))
        .then((change) => this.ticketChange.set(change));
    }
    if (
      detail.state === 'QUESTIONING' &&
      !detail.currentBatch.length &&
      !detail.answeredQuestions.length
    ) {
      // session créée sans questions : des tickets proches attendent peut-être un choix
      const related = await this.api.relatedIssues(this.id()).catch(() => null);
      if (related && related.decision === null && related.issues.length) {
        this.awaiting.set(related);
        this.session.set(detail);
        afterNextRender(() => document.getElementById('related-title')?.focus(), {
          injector: this.injector,
        });
        return;
      }
    }
    this.show(detail, true);
  }

  /** 037 : texte du ticket retouché ; la story reste non rédigée. */
  protected ticketTextChanged(text: string): void {
    const session = this.session();
    if (session) {
      this.session.set({ ...session, ticketText: text });
    }
  }

  /** 032 : le statut enregistré met à jour la session, donc le verrou de la page. */
  protected statusChanged(implementation: Implementation): void {
    const session = this.session();
    if (session) {
      this.session.set({ ...session, implementation });
    }
  }

  /** 033 : statut du ticket lié relu dans Jira, sans bloquer l'affichage. */
  private async refreshStatus(id: string, jiraKey: string | null | undefined): Promise<void> {
    // une story sans ticket n'a rien à relire dans Jira
    if (!jiraKey) {
      return;
    }
    const implementation = await this.api.refreshStatus(id).catch(() => null);
    const session = this.session();
    if (implementation && session?.id === id) {
      this.session.set({ ...session, implementation });
    }
  }

  /** « C'est la même » ouvre le ticket importé avec le besoin proposé ; sinon les questions commencent. */
  protected async onDecided(choice: RelatedChoice): Promise<void> {
    if (choice.decision === 'SAME') {
      const proposal = choice.outcome.proposal;
      // 026 : sans proposition, le ticket est une story pas encore rédigée : elle s'ouvre
      await this.router.navigate(
        proposal
          ? ['/sessions', choice.outcome.sessionId, 'versions', proposal.baseVersion]
          : ['/sessions', choice.outcome.sessionId],
        { state: proposal ? { proposal } : {} },
      );
      return;
    }
    this.awaiting.set(null);
    if (choice.outcome.relatesTo) {
      this.revisionMessage.set(
        `La story rédigée sera liée à ${choice.outcome.relatesTo} par « relates to » à la création du ticket.`,
      );
    }
    this.show(await this.api.get(this.id()), true);
  }

  protected answer(questionId: string, value: string): Promise<void> {
    return this.run(() => this.api.answer(this.id(), questionId, value), this.isLast());
  }

  protected skip(questionId: string): Promise<void> {
    return this.run(() => this.api.skip(this.id(), questionId), this.isLast());
  }

  protected startEdit(questionId: string, answer: string | null): void {
    this.draft.set(answer ?? '');
    this.editing.set(questionId);
    this.revisionMessage.set('');
  }

  /** Modification d'une réponse antérieure : résumé des questions retirées et ajoutées (US3-2). */
  protected async revise(questionId: string): Promise<void> {
    this.busy.set(true);
    this.busyMessage.set('GitHub Copilot réévalue les questions qui dépendent de cette réponse…');
    try {
      const updated = await this.api.answer(this.id(), questionId, this.draft().trim());
      this.editing.set(null);
      this.revisionMessage.set(summarize(updated.revision));
      this.show(updated, updated.currentBatch.length > 0);
    } catch {
      this.show(await this.api.get(this.id()), false);
    } finally {
      this.busy.set(false);
    }
  }

  /** 026 (US3) : la rédaction d'une story reprise commence par le questionnaire. */
  protected async startWriting(): Promise<void> {
    if (!(await this.confirmTicketChange()) || !(await this.consent.ensure('COPILOT'))) {
      return;
    }
    this.busy.set(true);
    this.busyMessage.set('GitHub Copilot prépare les questions à partir du texte du ticket…');
    try {
      this.show(await this.api.startQuestioning(this.id()), true);
    } catch {
      // le bandeau d'erreur dit quoi faire ; la story reste intacte
    } finally {
      this.busy.set(false);
    }
  }

  /** 026 (R7) : le texte actuel du ticket remplace celui de l'import ; 035 : la référence avance. */
  protected async refreshTicket(): Promise<void> {
    this.busy.set(true);
    this.busyMessage.set('Lecture du ticket dans Jira…');
    try {
      this.session.set(await this.api.refreshTicketText(this.id()));
      void this.ticketText()?.reload().catch(() => undefined);
      this.ticketChange.set(await this.jira.ticketChange(this.id()).catch(() => null));
      this.statusMessage.set('Texte du ticket repris.');
    } catch {
      // le bandeau d'erreur dit quoi faire
    } finally {
      this.busy.set(false);
    }
  }

  /** 035 (US2) : « Je les intègre moi-même » : le bandeau disparaît, Jira n'est pas modifié. */
  protected async integrateTicket(): Promise<void> {
    this.busy.set(true);
    this.busyMessage.set('');
    try {
      this.ticketChange.set(await this.jira.integrateTicketChange(this.id()));
      this.session.set(await this.api.get(this.id()));
      this.statusMessage.set('Changements du ticket notés comme vus : tenez-en compte dans vos réponses.');
    } catch {
      // le bandeau d'erreur dit quoi faire
    } finally {
      this.busy.set(false);
    }
  }

  /**
   * 035 (US2, FR-008) : tant qu'un changement du ticket n'est pas traité, rédiger demande
   * confirmation ; « Voir les changements » mène au bandeau.
   */
  private async confirmTicketChange(): Promise<boolean> {
    const change = this.ticketChange();
    if (!change?.pending) {
      return true;
    }
    const choice = await firstValueFrom(
      this.dialog
        .open<TicketChangeConfirmComponent, { issueKey: string }, TicketChangeChoice>(TicketChangeConfirmComponent, {
          data: { issueKey: change.issueKey },
        })
        .afterClosed(),
    );
    if (choice === 'view') {
      afterNextRender(() => document.getElementById('ticket-change-title')?.focus(), { injector: this.injector });
    }
    return choice === 'generate';
  }

  /** 026 (R6), puis 028 : le panneau de l'agent s'ouvre sur la conversation de la story. */
  protected discuss(): void {
    this.agent.openStory(this.id());
  }

  protected conclude(): Promise<void> {
    return this.run(() => this.api.conclude(this.id()), false);
  }

  protected async generate(): Promise<void> {
    if (!(await this.confirmTicketChange())) {
      return;
    }
    this.busy.set(true);
    this.busyMessage.set('GitHub Copilot rédige la spécification. Cela peut prendre une minute.');
    try {
      const spec = await this.api.generate(this.id());
      await this.openVersion(spec.number);
    } catch {
      // Le bandeau affiche la cause et propose de réessayer ; les réponses sont conservées.
    } finally {
      this.busy.set(false);
    }
  }

  protected openVersion(n: number): Promise<boolean> {
    return this.router.navigate(['/sessions', this.id(), 'versions', n]);
  }

  private isLast(): boolean {
    return (this.session()?.currentBatch.length ?? 0) <= 1;
  }

  private async run(
    action: () => Promise<SessionDetail>,
    waitsForNextBatch: boolean,
  ): Promise<void> {
    const before = this.firstPendingId();
    this.busy.set(true);
    this.busyMessage.set(
      waitsForNextBatch ? 'GitHub Copilot prépare les questions suivantes…' : 'Enregistrement…',
    );
    try {
      const updated = await action();
      this.show(updated, updated.currentBatch[0]?.id !== before);
    } catch {
      // Réponse déjà sauvegardée côté serveur ; le bandeau propose de réessayer (FR-023a).
      this.show(await this.api.get(this.id()), false);
    } finally {
      this.busy.set(false);
    }
  }

  /** Le focus se place sur la première question de chaque nouveau lot. */
  private show(detail: SessionDetail, moveFocus: boolean): void {
    this.session.set(detail);
    if (moveFocus) {
      afterNextRender(
        () => {
          const first = this.cards()[0];
          if (first) {
            first.focus();
          } else {
            document.getElementById('ready-title')?.focus();
          }
        },
        { injector: this.injector },
      );
    }
  }
}

/** Message lu par les lecteurs d'écran après une réponse modifiée. */
export function summarize(revision: { removed: string[]; added: string[] } | undefined): string {
  const removed = revision?.removed ?? [];
  const added = revision?.added ?? [];
  if (!removed.length && !added.length) {
    return 'Réponse modifiée. Les autres réponses restent valables.';
  }
  const parts: string[] = [];
  if (removed.length) {
    parts.push(
      `${count(removed.length, 'question retirée', 'questions retirées')} : ${removed.join(' ; ')}`,
    );
  }
  if (added.length) {
    parts.push(
      `${count(added.length, 'question ajoutée', 'questions ajoutées')} : ${added.join(' ; ')}`,
    );
  }
  return `Réponse modifiée. ${parts.join('. ')}.`;
}
