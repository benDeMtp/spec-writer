import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatTabsModule } from '@angular/material/tabs';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';
import { ProjectHeadingComponent } from '../../shared/ui/project-heading.component';

/**
 * Stories du projet courant (027, US3) : une seule page, nées dans spec-writer ou reprises de Jira,
 * avec un second onglet pour les tickets Jira du projet (repris ou non).
 */
@Component({
  selector: 'sw-stories-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, MatTabsModule, ProjectHeadingComponent, RouterLink, RouterOutlet],
  template: `
    <header class="head">
      <sw-project-heading label="Stories" />
      <a mat-flat-button routerLink="/nouveau">Nouvelle story</a>
    </header>
    <nav mat-tab-nav-bar [tabPanel]="panel" aria-label="Vues des stories">
      <a mat-tab-link routerLink="/stories" [active]="!tickets()" data-tour="stories-tab">Stories</a>
      <a mat-tab-link routerLink="/stories/tickets" [active]="tickets()" data-tour="tickets-tab">Tickets Jira</a>
    </nav>
    <mat-tab-nav-panel #panel>
      <router-outlet />
    </mat-tab-nav-panel>
  `,
  styles: `
    .head {
      display: flex;
      flex-wrap: wrap;
      gap: var(--sw-space-3, 0.75rem);
      align-items: center;
      justify-content: space-between;
      margin-block-end: var(--sw-space-3, 0.75rem);
    }
    mat-tab-nav-panel {
      display: block;
      padding-block-start: var(--sw-space-4, 1rem);
    }
  `,
})
export class StoriesPage {
  private readonly router = inject(Router);
  /** Onglet actif d'après l'adresse (sans `RouterLinkActive`, qui alourdirait le bundle initial). */
  private readonly url = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      map(() => this.router.url),
    ),
    { initialValue: this.router.url },
  );
  protected readonly tickets = computed(() => this.url().split(/[?#]/)[0].startsWith('/stories/tickets'));
}
