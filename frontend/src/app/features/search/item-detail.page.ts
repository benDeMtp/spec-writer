import { SwDatePipe } from '../../shared/ui/sw-date.pipe';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { Router, RouterLink } from '@angular/router';
import { MarkdownComponent } from 'ngx-markdown';
import { JiraApi } from '../../core/jira/jira.api';
import { JiraIssueView } from '../../core/jira/jira.model';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { ElapsedComponent } from '../../shared/ui/elapsed.component';
import { ProjectsStore } from '../../core/projects/projects.store';
import { AgentContext } from '../../core/agent/agent-context';

/**
 * Ticket Jira (FR-043) : sa description complète, et une seule action. « Importer » reprend le
 * ticket tel quel en story liée (026), sans appel au modèle ni écriture dans Jira hors du label
 * 024, puis ouvre la story ; un ticket déjà lié ouvre sa story.
 */
@Component({
  selector: 'sw-item-detail-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ElapsedComponent, SwDatePipe, MarkdownComponent, MatButtonModule, RouterLink],
  template: `
    @if (issue(); as i) {
      <header class="head">
        <p class="key">{{ i.key }}</p>
        <h1>{{ i.summary }}</h1>
        <p class="meta">
          Modifié dans Jira le
          <time [attr.datetime]="i.updated">{{ i.updated | swDate: 'd MMMM y, HH:mm' }}</time
          >.
          <a [href]="i.url" target="_blank" rel="noopener noreferrer"
            >Ouvrir dans Jira<span class="sw-visually-hidden"> (nouvel onglet)</span></a
          >
        </p>
        @if (projectName(); as name) {
          <p class="destination">La story sera ajoutée au projet {{ name }}.</p>
        }
        <div class="actions">
          <button mat-flat-button type="button" [disabled]="importing()" (click)="importIssue()">Importer</button>
          <a mat-button routerLink="/stories/tickets">Retour aux tickets Jira</a>
        </div>
        <p role="status" aria-live="polite" class="announce">{{ status() }}</p>
        <sw-elapsed class="hint" [running]="importing()" />
      </header>
      <article class="sheet document" aria-label="Description du ticket">
        @if (i.descriptionMarkdown.trim()) {
          <markdown [data]="i.descriptionMarkdown" />
        } @else {
          <p>Ce ticket n'a pas de description.</p>
        }
      </article>
    } @else if (failed()) {
      <p>Ce ticket n'a pas pu être lu. <a routerLink="/stories/tickets">Retour aux tickets Jira</a></p>
    } @else {
      <p role="status" aria-live="polite">Chargement du ticket…</p>
    }
  `,
  styles: `
    .key {
      margin: 0;
      color: var(--sw-role);
      font-weight: 600;
    }
    .head h1 {
      margin: 0.15rem 0 0;
      font-family: var(--sw-font-doc);
      font-size: var(--sw-step-3);
      font-weight: 600;
    }
    .meta {
      margin: 0.25rem 0 0.75rem;
      color: var(--sw-ink-soft);
    }
    .destination {
      margin: 0 0 0.75rem;
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
    }
    .announce:empty {
      display: none;
    }
    .sheet {
      margin-top: 1rem;
      max-width: calc(var(--sw-measure) + 5rem);
      padding: 1.5rem clamp(1rem, 3vw, 2.5rem);
      background: var(--sw-sheet);
      border: 1px solid var(--sw-rule);
      border-radius: var(--sw-radius-sheet);
      font-family: var(--sw-font-doc);
      line-height: 1.65;
      overflow-wrap: anywhere;
    }
    .sheet :is(pre, code) {
      white-space: pre-wrap;
    }
  `,
})
export class ItemDetailPage {
  private readonly api = inject(JiraApi);
  private readonly router = inject(Router);
  private readonly consent = inject(ConsentGate);
  /** 012 : l'import se fait dans le projet courant, annoncé avant l'action (FR-011). */
  private readonly projects = inject(ProjectsStore);
  protected readonly projectName = computed(() => this.projects.current()?.name ?? null);

  readonly key = input.required<string>();

  protected readonly issue = signal<JiraIssueView | null>(null);
  protected readonly failed = signal(false);
  protected readonly importing = signal(false);
  protected readonly status = signal('');

  private readonly agentContext = inject(AgentContext);

  constructor() {
    effect(() => void this.load(this.key()));
    // 028 : le ticket affiché est le contexte de l'agent
    effect((onCleanup) => {
      const ref = { kind: 'JIRA_ISSUE' as const, key: this.key() };
      this.agentContext.declare(ref);
      onCleanup(() => this.agentContext.clear(ref));
    });
  }

  private async load(key: string): Promise<void> {
    this.issue.set(null);
    this.failed.set(false);
    try {
      this.issue.set(await this.api.issue(key));
    } catch {
      this.failed.set(true);
    }
  }

  /**
   * 026 : le ticket entre tel quel, sans appel au modèle (consentement Jira seul) ; la story
   * s'ouvre, ou sa dernière version si elle est déjà rédigée.
   */
  protected async importIssue(): Promise<void> {
    if (!(await this.consent.ensure('JIRA'))) {
      return;
    }
    this.importing.set(true);
    this.status.set('Import du ticket, ou ouverture de sa story…');
    try {
      const session = await this.api.importIssue(this.key());
      const target = session.latestVersion
        ? ['/sessions', session.id, 'versions', String(session.latestVersion)]
        : ['/sessions', session.id];
      await this.router.navigate(target, { state: { warnings: session.warnings } });
    } catch {
      this.status.set('');
    } finally {
      this.importing.set(false);
    }
  }
}
