import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  linkedSignal,
  output,
  signal,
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

interface Option {
  value: ImplementationStatus | typeof CREATE_TICKET;
  label: string;
}

/** Option d'une story non liée d'un projet relié : elle ouvre la création du ticket (033). */
const CREATE_TICKET = 'CREATE_TICKET';

const OPTIONS: Option[] = (Object.keys(IMPLEMENTATION_LABELS) as ImplementationStatus[]).map(
  (value) => ({ value, label: IMPLEMENTATION_LABELS[value] }),
);

/**
 * Statut d'implémentation d'une story, avec ou sans version (032) : quitter « implémentée » se
 * confirme en rappelant sa date (FR-026b de 002) ; « En cours » et « Implémentée » suivent les
 * tâches quand il y en a (015, FR-020a). L'erreur d'enregistrement passe par le bandeau de
 * l'application ; le sélecteur reprend alors la valeur enregistrée.
 *
 * 033 : une story liée suit son ticket Jira (statut affiché, pas de retour en Brouillon, changement
 * fait dans Jira) ; une story non liée d'un projet relié reste en Brouillon jusqu'à la création de
 * son ticket.
 */
@Component({
  selector: 'sw-implementation-status',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatSelectModule],
  template: `
    <mat-form-field appearance="outline" subscriptSizing="dynamic">
      <mat-label>Statut d'implémentation</mat-label>
      <mat-select
        [value]="shown()"
        [disabled]="saving()"
        [attr.aria-describedby]="hintId()"
        (selectionChange)="change($event.value)"
      >
        @for (o of options(); track o.value) {
          <mat-option [value]="o.value" [disabled]="unavailable(o.value)">{{ o.label }}</mat-option>
        }
      </mat-select>
    </mat-form-field>
    @if (tracker(); as t) {
      <p class="tracker">
        Jira : {{ t.status }}
        @if (t.stale) {
          — lu le {{ readOn(t.readAt) }}, Jira n’a pas pu être relu
        }
      </p>
    } @else if (linked()) {
      <p class="tracker">Jira : statut pas encore lu</p>
    }
    @if (needsVersion()) {
      <p class="hint" [id]="sessionId() + '-status-hint'">
        Rédigez d’abord une version, ou importez un ticket, pour créer le ticket Jira.
      </p>
    }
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
    .hint,
    .tracker {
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
  /** La story a une version : son ticket peut être créé (033). */
  readonly written = input(true);
  /** Statut enregistré. */
  readonly changed = output<Implementation>();
  /** Texte à annoncer dans la région « status » de la page. */
  readonly announce = output<string>();
  /** Story non liée d'un projet relié : l'utilisateur demande la création du ticket (033). */
  readonly createTicket = output<void>();

  protected readonly tracker = computed(() => this.implementation().tracker ?? null);
  /** Story liée : son statut suit le ticket, même s'il n'a pas encore pu être lu. */
  protected readonly linked = computed(
    () => !!this.tracker() || this.implementation().linked === true,
  );
  /** Story non liée d'un projet relié à Jira : Brouillon seul, ou créer le ticket. */
  private readonly ticketRequired = computed(
    () => !this.linked() && this.implementation().trackerLinked === true,
  );
  protected readonly options = computed<Option[]>(() => {
    if (this.linked()) {
      return OPTIONS.filter((o) => o.value !== 'DRAFT');
    }
    if (this.ticketRequired()) {
      return [OPTIONS[0], { value: CREATE_TICKET, label: 'Prête à implémenter : créer le ticket Jira' }];
    }
    return OPTIONS;
  });
  protected readonly needsVersion = computed(() => this.ticketRequired() && !this.written());
  protected readonly hintId = computed(() =>
    this.needsVersion() ? this.sessionId() + '-status-hint' : null,
  );
  /** Valeur affichée : suit le statut enregistré. */
  protected readonly shown = linkedSignal<string>(() => this.implementation().status);
  protected readonly saving = signal(false);
  private readonly select = viewChild(MatSelect);

  protected unavailable(value: Option['value']): boolean {
    if (value === CREATE_TICKET) {
      return !this.written();
    }
    return this.followsTasks() && (value === 'IN_PROGRESS' || value === 'IMPLEMENTED');
  }

  protected readOn(at: string): string {
    return new Date(at).toLocaleDateString('fr-FR', { dateStyle: 'long' });
  }

  protected async change(choice: Option['value']): Promise<void> {
    const saved = this.implementation();
    if (choice === CREATE_TICKET) {
      this.revert(saved);
      this.createTicket.emit();
      return;
    }
    const target = choice;
    this.shown.set(target);
    if (target === saved.status) {
      return;
    }
    const leaving = saved.status === 'IMPLEMENTED';
    if (leaving && !(await this.confirmLeaving(saved, target))) {
      this.revert(saved);
      return;
    }
    if (this.linked()) {
      this.announce.emit('Mise à jour dans Jira…');
    }
    this.saving.set(true);
    try {
      const implementation = await this.api.setStatus(this.sessionId(), target, leaving);
      this.changed.emit(implementation);
      this.announce.emit(`Statut : ${IMPLEMENTATION_LABELS[implementation.status]}.`);
    } catch {
      // Le bandeau de l'application affiche la cause.
      this.revert(saved);
    } finally {
      this.saving.set(false);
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
