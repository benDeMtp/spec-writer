import { ChangeDetectionStrategy, Component, inject, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { TicketChange } from '../../core/jira/jira.model';
import { SwDatePipe } from './sw-date.pipe';
import { UnifiedDiffComponent } from './unified-diff.component';

/**
 * Ticket lié modifié dans Jira depuis le dernier échange (035, US1, contracts/ui.md) : ce qui a
 * changé, par le diff entre le texte de référence et le texte Jira actuel, puis les deux sorties.
 * Sans référence connue, le texte Jira entier est montré.
 */
@Component({
  selector: 'sw-ticket-change-banner',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, SwDatePipe, UnifiedDiffComponent],
  template: `
    @let c = change();
    <section class="banner" role="region" aria-labelledby="ticket-change-title" data-testid="ticket-change">
      <h2 id="ticket-change-title" tabindex="-1">Le ticket {{ c.issueKey }} a changé dans Jira</h2>
      <p>
        @if (c.changedAt) {
          Changement vu le {{ c.changedAt | swDate: 'd MMMM y à HH:mm' }}.
        }
        Relisez-le avant de continuer à {{ written() ? 'rédiger ou implémenter' : 'rédiger' }}.
        @if (c.localAhead) {
          Vos modifications locales ne sont pas encore envoyées vers Jira.
        }
      </p>
      @if (c.referenceKnown && c.diff) {
        <sw-unified-diff [diff]="c.diff" label="Changements dans Jira depuis le dernier échange" />
      } @else {
        <p>Le texte de départ n'est pas connu : voici le texte actuel du ticket.</p>
        <pre class="text" tabindex="0" role="region" aria-label="Texte actuel du ticket">{{ c.jiraText }}</pre>
      }
      <div class="actions">
        <button mat-stroked-button type="button" [disabled]="busy()" (click)="take.emit()">
          {{ written() ? 'Reprendre la version Jira' : 'Reprendre le texte Jira' }}
        </button>
        <button mat-flat-button type="button" [disabled]="busy()" (click)="integrate.emit()">
          Je les intègre moi-même
        </button>
      </div>
    </section>
  `,
  styles: `
    .banner {
      margin: 0 0 1rem;
      padding: 0.75rem 1rem;
      border: 1px solid var(--sw-outcome);
      border-left-width: 4px;
      border-radius: var(--sw-radius-field);
      background: var(--sw-paper);
    }
    h2 {
      margin: 0 0 0.35rem;
      font-size: var(--sw-step-1);
    }
    .text {
      max-height: 16rem;
      overflow: auto;
      padding: 0.5rem 0.75rem;
      border: 1px solid var(--sw-rule);
      white-space: pre-wrap;
      overflow-wrap: anywhere;
    }
    .text:focus-visible {
      outline: 2px solid var(--sw-pencil);
      outline-offset: 2px;
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
      margin-top: 0.75rem;
    }
  `,
})
export class TicketChangeBannerComponent {
  readonly change = input.required<TicketChange>();
  /** Story rédigée : on reprend la version Jira ; sinon le texte du ticket. */
  readonly written = input(false);
  readonly busy = input(false);
  readonly take = output<void>();
  readonly integrate = output<void>();
}

/** Choix de la confirmation avant de générer sur un ticket modifié (035, US2). */
export type TicketChangeChoice = 'view' | 'generate';

/** Confirmation avant de rédiger tant qu'un changement du ticket n'est pas traité (035, FR-008). */
@Component({
  selector: 'sw-ticket-change-confirm',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, MatDialogModule],
  template: `
    <h2 mat-dialog-title>Le ticket {{ data.issueKey }} a changé dans Jira</h2>
    <mat-dialog-content>
      <p>Ses changements ne sont pas encore pris en compte. Générer maintenant risque de rédiger sur un texte dépassé.</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" [mat-dialog-close]="undefined">Annuler</button>
      <button mat-stroked-button type="button" [mat-dialog-close]="'generate'">Générer quand même</button>
      <button mat-flat-button type="button" [mat-dialog-close]="'view'" cdkFocusInitial>Voir les changements</button>
    </mat-dialog-actions>
  `,
})
export class TicketChangeConfirmComponent {
  protected readonly data = inject<{ issueKey: string }>(MAT_DIALOG_DATA);
}
