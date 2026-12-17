import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { AgentPanelStore } from '../../core/agent/agent-panel.store';
import { JiraApi } from '../../core/jira/jira.api';
import { ProjectIssue } from '../../core/jira/jira.model';
import { ProjectsStore } from '../../core/projects/projects.store';
import { SessionsApi } from '../../core/sessions/sessions.api';
import { SessionSummary } from '../../core/sessions/sessions.model';
import { inProgress, nextStep, NextStep, STAGE_LABELS, stageLabel } from '../../core/sessions/story-progress';
import { SprintApi } from '../../core/sprint/sprint.api';
import { CurrentSprintView, SprintItem, SprintOutcome } from '../../core/sprint/sprint.model';
import { SettingsStore } from '../../core/settings/settings.store';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { ProjectHeadingComponent } from '../../shared/ui/project-heading.component';
import { SwDatePipe } from '../../shared/ui/sw-date.pipe';
import { StoryNatureComponent } from '../../shared/ui/story-nature.component';

/** 031 (contracts/ui.md) : la rubrique du sprint quand il n'y a rien à lister. */
const SPRINT_MESSAGES: Partial<Record<SprintOutcome, string>> = {
  AVAILABLE: "Aucun sprint n'est en cours pour ce projet.",
  NO_BOARD: "Le projet n'a pas de tableau Scrum dans Jira.",
  NO_AGILE: 'Votre Jira ne gère pas les sprints.',
  NOT_READ: 'Les sprints seront lus à la prochaine synchronisation.',
};

/** Au plus 10 stories en cours et 10 tickets arrivés (027, FR-005, FR-006). */
export const HOME_LIMIT = 10;

/**
 * Accueil « où j'en suis » (027, US1, US2) : une question à l'agent, les stories en cours avec
 * l'action qui reste à faire, puis les tickets Jira du périmètre qu'aucune story ne reprend.
 * Rien n'est demandé au modèle ni à Jira à l'affichage : la liste et l'index local suffisent.
 */
@Component({
  selector: 'sw-home-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    ProjectHeadingComponent,
    RouterLink,
    StoryNatureComponent,
    SwDatePipe,
  ],
  template: `
    <sw-project-heading label="Accueil" />

    <form class="ask" role="search" aria-label="Demander à l'agent" (ngSubmit)="ask()" novalidate>
      <mat-form-field appearance="outline" subscriptSizing="dynamic">
        <mat-label>Demander à l'agent…</mat-label>
        <input matInput name="question" [(ngModel)]="question" autocomplete="off" />
      </mat-form-field>
      <button mat-flat-button type="submit" [disabled]="!question().trim()">Envoyer</button>
    </form>

    @if (jiraReady()) {
      <section aria-labelledby="sprint-title">
        <h2 id="sprint-title">Sprint en cours</h2>
        @if (sprint(); as view) {
          @if (view.sprints.length) {
            @for (g of view.sprints; track g.id) {
              <div class="sprint">
                <h3>
                  {{ g.name }}
                  @if (g.endAt) {
                    <span class="meta">· fin le {{ g.endAt | swDate: 'd MMMM' }}</span>
                  }
                </h3>
                @if (g.items.length) {
                  <ul class="items">
                    @for (t of g.items; track t.key) {
                      <li [attr.data-rank]="t.rank">
                        <div class="what">
                          <span class="name">
                            <a class="key" [routerLink]="['/jira', t.key]">{{ t.key }}</a> · {{ t.title }}
                          </span>
                          <span class="meta">
                            {{ t.status }}
                            @if (sprintStage(t); as label) {
                              · <span class="stage">{{ label }}</span>
                            }
                          </span>
                        </div>
                        @if (t.rank !== 'DONE') {
                          @if (t.nextAction === 'IMPORT') {
                            <button
                              mat-stroked-button
                              type="button"
                              [disabled]="importing() !== null"
                              [attr.aria-label]="'Importer ' + t.key"
                              (click)="importIssue(t.key)"
                            >
                              Importer
                            </button>
                          } @else if (sprintStep(t); as n) {
                            <a mat-stroked-button [routerLink]="n.link" [attr.aria-label]="n.label + ' : ' + t.key">{{
                              n.label
                            }}</a>
                          }
                        }
                      </li>
                    }
                  </ul>
                } @else {
                  <p>Aucun ticket du projet dans ce sprint.</p>
                }
              </div>
            }
          } @else {
            <div class="empty">
              <p>{{ sprintMessage(view.outcome) }}</p>
              @if (view.outcome === 'NOT_READ') {
                <a mat-stroked-button routerLink="/projet/connaissance">Synchroniser le projet</a>
              }
            </div>
          }
          @if (view.readAt) {
            <p class="meta read">Lu le {{ view.readAt | swDate: 'd MMMM, HH:mm' }}</p>
          }
        } @else {
          <p role="status">Chargement du sprint…</p>
        }
      </section>
    }

    <section aria-labelledby="stories-title" data-tour="home-stories">
      <div class="title">
        <h2 id="stories-title">Stories en cours</h2>
        @if (more()) {
          <a mat-button routerLink="/stories">Toutes les stories ({{ progress().length }})</a>
        }
      </div>
      @if (stories() === null) {
        <p role="status">Chargement des stories…</p>
      } @else if (shown().length) {
        <ul class="items">
          @for (s of shown(); track s.id) {
            <li>
              <div class="what">
                <span class="name">{{ s.name }}</span>
                <span class="meta">
                  @if (s.jiraKey) {
                    <span class="key">{{ s.jiraKey }}</span> ·
                  }
                  <span class="stage" [attr.data-stage]="s.stage">{{ stage(s) }}</span>
                  @if (s.nature === 'TECHNICAL') {
                    · <sw-story-nature [sessionId]="s.id" [nature]="s.nature" />
                  }
                  @if (s.lastActivityAt) {
                    · {{ s.lastActivityAt | swDate: 'd MMMM, HH:mm' }}
                  }
                </span>
              </div>
              @if (step(s); as n) {
                <a mat-stroked-button [routerLink]="n.link" [attr.aria-label]="n.label + ' : ' + s.name">{{ n.label }}</a>
              }
            </li>
          }
        </ul>
      } @else {
        <div class="empty">
          <p>Aucune story en cours.</p>
          <a mat-flat-button routerLink="/nouveau">Commencer une story</a>
        </div>
      }
    </section>

    <section aria-labelledby="tickets-title">
      <div class="title">
        <h2 id="tickets-title">Tickets arrivés</h2>
        @if (ticketsTotal() > 0) {
          <a mat-button routerLink="/stories/tickets">{{ ticketsCount() }}</a>
        }
      </div>
      <p role="status" aria-live="polite" class="announce">{{ status() }}</p>
      @if (!jiraReady()) {
        <div class="empty">
          <p>Jira n'est pas configuré pour ce projet.</p>
          <a mat-stroked-button routerLink="/projet/reglages" fragment="jira">Configurer Jira</a>
        </div>
      } @else if (tickets() === null) {
        <p role="status">Chargement des tickets…</p>
      } @else if (tickets()!.length) {
        <ul class="items">
          @for (t of tickets(); track t.key) {
            <li>
              <div class="what">
                <a class="name" [routerLink]="['/jira', t.key]">{{ t.key }} · {{ t.title }}</a>
                <span class="meta">
                  {{ t.status }}
                  @if (t.updatedAt) {
                    · mis à jour le {{ t.updatedAt | swDate: 'd MMMM, HH:mm' }}
                  }
                </span>
              </div>
              <button
                mat-stroked-button
                type="button"
                [disabled]="importing() !== null"
                [attr.aria-label]="'Importer ' + t.key"
                (click)="importIssue(t.key)"
              >
                Importer
              </button>
            </li>
          }
        </ul>
      } @else {
        <p>Aucun ticket à reprendre.</p>
      }
    </section>
  `,
  styles: `
    :host {
      display: grid;
      gap: 2rem;
    }
    .ask {
      display: flex;
      gap: 0.75rem;
      align-items: center;
    }
    .ask mat-form-field {
      flex: 1;
    }
    .title {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      justify-content: space-between;
      gap: 0.5rem 1rem;
    }
    h2 {
      margin: 0 0 0.75rem;
    }
    .items {
      list-style: none;
      margin: 0;
      padding: 0;
      display: grid;
      gap: 0.5rem;
    }
    .items li {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 0.5rem 1rem;
      padding: 0.75rem 1rem;
      border: 1px solid var(--sw-line, #d0d4dc);
      border-radius: 8px;
    }
    .what {
      display: grid;
      gap: 0.25rem;
      min-width: 0;
    }
    .name {
      font-weight: 600;
      overflow-wrap: anywhere;
    }
    .meta {
      color: var(--sw-ink-soft);
    }
    .empty {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.75rem;
    }
    .empty p {
      margin: 0;
    }
    .announce:empty {
      display: none;
    }
    h3 {
      margin: 0 0 0.5rem;
      font-size: 1rem;
    }
    h3 .meta {
      font-weight: 400;
    }
    .sprint + .sprint {
      margin-top: 1rem;
    }
    .read {
      margin: 0.5rem 0 0;
    }
  `,
})
export class HomePage {
  private readonly sessions = inject(SessionsApi);
  private readonly jira = inject(JiraApi);
  private readonly projects = inject(ProjectsStore);
  private readonly settings = inject(SettingsStore);
  private readonly consent = inject(ConsentGate);
  private readonly router = inject(Router);
  private readonly agent = inject(AgentPanelStore);
  private readonly sprintApi = inject(SprintApi);

  protected readonly question = signal('');
  protected readonly stories = signal<SessionSummary[] | null>(null);
  protected readonly tickets = signal<ProjectIssue[] | null>(null);
  /** 031 : sprint en cours du projet ; nul tant qu'il n'est pas lu. */
  protected readonly sprint = signal<CurrentSprintView | null>(null);
  protected readonly ticketsTotal = signal(0);
  protected readonly importing = signal<string | null>(null);
  protected readonly status = signal('');

  /** La liste arrive triée par dernière activité : les premières en cours suffisent. */
  protected readonly progress = computed(() => (this.stories() ?? []).filter(inProgress));
  protected readonly shown = computed(() => this.progress().slice(0, HOME_LIMIT));
  protected readonly more = computed(() => this.progress().length > HOME_LIMIT);
  protected readonly jiraReady = computed(
    () => !!this.settings.jira()?.enabled && !!this.projects.current()?.effectiveJiraProjectKey,
  );
  protected readonly ticketsCount = computed(() => {
    const n = this.ticketsTotal();
    return `${n} ${n > 1 ? 'tickets' : 'ticket'} à reprendre`;
  });

  constructor() {
    void this.settings.ensureLoaded().catch(() => undefined);
    effect(() => {
      const id = this.projects.currentId();
      if (id) {
        untracked(() => void this.loadStories());
      }
    });
    effect(() => {
      const id = this.projects.currentId();
      if (id && this.jiraReady()) {
        untracked(() => {
          void this.loadTickets(id);
          void this.loadSprint(id);
        });
      }
    });
  }

  protected stage(s: SessionSummary): string {
    return stageLabel(s);
  }

  protected step(s: SessionSummary): NextStep | null {
    return nextStep(s);
  }

  /** 028 : la question part dans le panneau de l'agent, ouvert sur place, dans une nouvelle conversation. */
  protected ask(): void {
    const text = this.question().trim();
    if (!text) {
      return;
    }
    this.agent.ask(text);
    this.question.set('');
  }

  /** 031 : l'étape d'une story du sprint, d'après la liste des stories (même libellé qu'ailleurs). */
  protected sprintStage(t: SprintItem): string {
    const s = this.storyOf(t);
    return s ? stageLabel(s) : t.step ? STAGE_LABELS[t.step] : '';
  }

  protected sprintStep(t: SprintItem): NextStep | null {
    const s = this.storyOf(t);
    return s ? nextStep(s) : null;
  }

  protected sprintMessage(outcome: SprintOutcome): string {
    return SPRINT_MESSAGES[outcome] ?? '';
  }

  private storyOf(t: SprintItem): SessionSummary | undefined {
    return t.sessionId ? (this.stories() ?? []).find((s) => s.id === t.sessionId) : undefined;
  }

  /** Import tel quel (026) : consentement Jira seul, puis la story s'ouvre. */
  protected async importIssue(key: string): Promise<void> {
    if (!(await this.consent.ensure('JIRA'))) {
      return;
    }
    this.importing.set(key);
    this.status.set(`Import de ${key}…`);
    try {
      const story = await this.jira.importIssue(key);
      await this.router.navigate(['/sessions', story.id], { state: { warnings: story.warnings } });
    } catch {
      this.status.set('');
    } finally {
      this.importing.set(null);
    }
  }

  private async loadStories(): Promise<void> {
    try {
      this.stories.set(await this.sessions.list());
    } catch {
      this.stories.set([]);
    }
  }

  private async loadSprint(projectId: string): Promise<void> {
    try {
      this.sprint.set(await this.sprintApi.current(projectId));
    } catch {
      this.sprint.set({ outcome: 'NOT_READ', readAt: null, sprints: [] });
    }
  }

  private async loadTickets(projectId: string): Promise<void> {
    try {
      const page = await this.jira.issues(projectId, 'updated', 'desc', 0, HOME_LIMIT, {
        labelled: true,
        done: false,
        unlinked: true,
      });
      this.tickets.set(page.issues);
      this.ticketsTotal.set(page.total);
    } catch {
      this.tickets.set([]);
      this.ticketsTotal.set(0);
    }
  }
}
