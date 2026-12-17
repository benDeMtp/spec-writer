import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { SprintRef } from '../../core/sprint/sprint.model';

/** 031 (contracts/ui.md) : marque discrète d'une story ou d'un ticket du sprint en cours. */
@Component({
  selector: 'sw-sprint-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (sprint(); as s) {
      <span class="badge" data-testid="sprint-badge" [attr.title]="'Dans le sprint en cours : ' + s.name"
        ><span class="sw-visually-hidden">Dans le sprint en cours : </span>{{ s.name }}</span
      >
    }
  `,
  styles: `
    :host {
      display: inline-flex;
    }
    .badge {
      display: inline-block;
      padding: 0 0.5rem;
      border-radius: 999px;
      border: 1px solid var(--mat-sys-primary, #3f51b5);
      font-size: 0.8125rem;
      line-height: 1.5rem;
      white-space: nowrap;
    }
  `,
})
export class SprintBadgeComponent {
  readonly sprint = input<SprintRef | null | undefined>(null);
}
