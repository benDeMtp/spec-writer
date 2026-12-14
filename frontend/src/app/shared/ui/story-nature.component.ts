import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatMenuModule } from '@angular/material/menu';
import { firstValueFrom } from 'rxjs';
import { SessionsApi } from '../../core/sessions/sessions.api';
import { StoryNature } from '../../core/sessions/sessions.model';
import { StoryNatureStore } from '../../core/sessions/story-nature.store';
import { isProblem } from '../../core/http/problem';
import { ConfirmData, ConfirmDialogComponent } from './confirm-dialog.component';

const LABELS: Record<StoryNature, string> = { FUNCTIONAL: 'Fonctionnelle', TECHNICAL: 'Technique' };

/**
 * 030 (contracts/ui.md) : nature d'une story. En badge, « Technique » seulement (le cas courant ne
 * charge pas l'écran) ; en menu, « Nature : … ▾ » pour la dire ou la changer, effet immédiat annoncé.
 */
@Component({
  selector: 'sw-story-nature',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, MatMenuModule],
  template: `
    @if (mode() === 'badge') {
      @if (current() === 'TECHNICAL') {
        <span class="badge" data-testid="nature-badge">Technique</span>
      }
    } @else {
      <button mat-stroked-button type="button" class="menu" [matMenuTriggerFor]="natures" [disabled]="busy()">
        Nature : {{ label(current()) }} <span aria-hidden="true">▾</span>
      </button>
      <mat-menu #natures="matMenu" aria-label="Nature de la story">
        @for (n of all; track n) {
          <button mat-menu-item type="button" [attr.aria-current]="n === current() ? 'true' : null" (click)="choose(n)">
            {{ label(n) }}
          </button>
        }
      </mat-menu>
      <span class="sw-visually-hidden" role="status">{{ announced() }}</span>
      @if (problem()) {
        <span class="problem" role="alert">{{ problem() }}</span>
      }
    }
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 0.5rem;
    }
    .badge {
      display: inline-block;
      padding: 0 0.5rem;
      border-radius: 999px;
      border: 1px solid var(--mat-sys-outline, #79747e);
      font-size: 0.8125rem;
      line-height: 1.5rem;
    }
    .problem {
      margin: 0;
      color: var(--mat-sys-error, #b3261e);
    }
  `,
})
export class StoryNatureComponent {
  readonly sessionId = input.required<string>();
  readonly nature = input<StoryNature | undefined>('FUNCTIONAL');
  readonly mode = input<'badge' | 'menu'>('badge');
  /** La dernière version n'a pas de use case : le passage en fonctionnelle demande confirmation (FR-011). */
  readonly withoutUseCases = input(false);

  private readonly api = inject(SessionsApi);
  private readonly store = inject(StoryNatureStore);
  private readonly dialog = inject(MatDialog);

  protected readonly all: StoryNature[] = ['FUNCTIONAL', 'TECHNICAL'];
  private readonly said = signal<StoryNature | null>(null);
  protected readonly current = computed<StoryNature>(() => this.said() ?? this.nature() ?? 'FUNCTIONAL');
  protected readonly busy = signal(false);
  protected readonly announced = signal('');
  protected readonly problem = signal('');

  constructor() {
    // la nature changée ailleurs (panneau de discussion) est suivie sans recharger
    effect(() => {
      const changed = this.store.changed();
      if (changed && changed.sessionId === this.sessionId()) {
        this.said.set(changed.nature);
      }
    });
  }

  protected label(nature: StoryNature): string {
    return LABELS[nature];
  }

  protected async choose(nature: StoryNature): Promise<void> {
    if (nature === this.current() || this.busy()) {
      return;
    }
    if (nature === 'FUNCTIONAL' && this.withoutUseCases()) {
      const data: ConfirmData = {
        title: 'Passer en story fonctionnelle ?',
        message:
          'La prochaine version devra contenir des use cases et des scénarios. Demandez-les dans la discussion avant de proposer une nouvelle version.',
        confirm: 'Confirmer',
      };
      const confirmed = await firstValueFrom(this.dialog.open(ConfirmDialogComponent, { data }).afterClosed());
      if (confirmed !== true) {
        return;
      }
    }
    this.busy.set(true);
    this.problem.set('');
    try {
      const detail = await this.api.setNature(this.sessionId(), nature);
      const saved = detail.nature ?? nature;
      this.said.set(saved);
      this.store.announce(this.sessionId(), saved);
      this.announced.set(
        `La story est maintenant ${saved === 'TECHNICAL' ? 'technique' : 'fonctionnelle'}. Les prochaines versions suivront cette nature.`,
      );
    } catch (e) {
      this.problem.set(
        e instanceof HttpErrorResponse && isProblem(e.error)
          ? e.error.userMessage
          : 'La nature de la story n’a pas pu changer. Réessayez.',
      );
    } finally {
      this.busy.set(false);
    }
  }
}
