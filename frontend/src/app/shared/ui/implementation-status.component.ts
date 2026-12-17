import {
  ChangeDetectionStrategy,
  Component,
  inject,
  input,
  linkedSignal,
  output,
  viewChild,
} from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSelect, MatSelectModule } from '@angular/material/select';
import { firstValueFrom } from 'rxjs';
import { SessionsApi } from '../../core/sessions/sessions.api';
import {
  IMPLEMENTATION_LABELS,
  Implementation,
  ImplementationStatus,
} from '../../core/sessions/sessions.model';
import { ConfirmData, ConfirmDialogComponent } from './confirm-dialog.component';

const OPTIONS = (Object.keys(IMPLEMENTATION_LABELS) as ImplementationStatus[]).map((value) => ({
  value,
  label: IMPLEMENTATION_LABELS[value],
}));

/**
 * Statut d'implémentation d'une story, avec ou sans version (032) : quitter « implémentée » se
 * confirme en rappelant sa date (FR-026b de 002) ; « En cours » et « Implémentée » suivent les
 * tâches quand il y en a (015, FR-020a). L'erreur d'enregistrement passe par le bandeau de
 * l'application ; le sélecteur reprend alors la valeur enregistrée.
 */
@Component({
  selector: 'sw-implementation-status',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatSelectModule],
  template: `
    <mat-form-field appearance="outline" subscriptSizing="dynamic">
      <mat-label>Statut d'implémentation</mat-label>
      <mat-select [value]="shown()" (selectionChange)="change($event.value)">
        @for (o of options; track o.value) {
          <mat-option
            [value]="o.value"
            [disabled]="followsTasks() && (o.value === 'IN_PROGRESS' || o.value === 'IMPLEMENTED')"
            >{{ o.label }}</mat-option
          >
        }
      </mat-select>
    </mat-form-field>
    @if (followsTasks()) {
      <p class="hint">
        « En cours » et « Implémentée » suivent l’avancement des tâches. Repasser en Brouillon ou en
        Prête suspend leur suivi par les agents.
      </p>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .hint {
      color: var(--mat-sys-on-surface-variant);
      font-size: 0.875rem;
    }
  `,
})
export class ImplementationStatusComponent {
  private readonly api = inject(SessionsApi);
  private readonly dialog = inject(MatDialog);

  readonly sessionId = input.required<string>();
  readonly name = input.required<string>();
  readonly implementation = input.required<Implementation>();
  readonly followsTasks = input(false);
  /** Statut enregistré. */
  readonly changed = output<Implementation>();
  /** Texte à annoncer dans la région « status » de la page. */
  readonly announce = output<string>();

  protected readonly options = OPTIONS;
  /** Valeur affichée : suit le statut enregistré. */
  protected readonly shown = linkedSignal(() => this.implementation().status);
  private readonly select = viewChild(MatSelect);

  protected async change(target: ImplementationStatus): Promise<void> {
    const saved = this.implementation();
    this.shown.set(target);
    if (target === saved.status) {
      return;
    }
    const leaving = saved.status === 'IMPLEMENTED';
    if (leaving && !(await this.confirmLeaving(saved, target))) {
      this.revert(saved);
      return;
    }
    try {
      const implementation = await this.api.setStatus(this.sessionId(), target, leaving);
      this.changed.emit(implementation);
      this.announce.emit(`Statut : ${IMPLEMENTATION_LABELS[implementation.status]}.`);
    } catch {
      // Le bandeau de l'application affiche la cause.
      this.revert(saved);
    }
  }

  /**
   * Le sélecteur reprend la valeur enregistrée. Il garde sinon le choix de l'utilisateur quand la
   * valeur liée n'a pas changé entre deux détections (confirmation refusée sans délai).
   */
  private revert(saved: Implementation): void {
    this.shown.set(saved.status);
    const select = this.select();
    if (select) {
      select.value = saved.status;
    }
  }

  private async confirmLeaving(saved: Implementation, target: ImplementationStatus): Promise<boolean> {
    const since = saved.implementedAt
      ? new Date(saved.implementedAt).toLocaleDateString('fr-FR', { dateStyle: 'long' })
      : '';
    const data: ConfirmData = {
      title: 'Rétablir un statut antérieur ?',
      message:
        `« ${this.name()} » a été implémentée le ${since}. Elle redeviendra modifiable, ` +
        `au statut « ${IMPLEMENTATION_LABELS[target]} ».`,
      confirm: 'Rétablir',
    };
    const result = await firstValueFrom(
      this.dialog.open(ConfirmDialogComponent, { data }).afterClosed(),
    );
    return result === true;
  }
}
