import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { isProblem } from '../../core/http/problem';
import { StatusMappingApi, StatusMappingInput, StatusMappingView } from '../../core/projects/status-mapping.api';
import { KnownStatus } from '../../core/projects/task-workflow.api';

type Group = keyof StatusMappingInput;

const GROUPS: { key: Group; label: string }[] = [
  { key: 'ready', label: 'Prête à implémenter' },
  { key: 'inProgress', label: 'En cours' },
  { key: 'implemented', label: 'Implémentée' },
];

/** Même nom de statut, sans la casse ni les accents (023, research R3). */
function same(a: string, b: string): boolean {
  const n = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();
  return n(a) === n(b);
}

interface Choice {
  target: string;
  others: string[];
}

const EMPTY: Record<Group, Choice> = {
  ready: { target: '', others: [] },
  inProgress: { target: '', others: [] },
  implemented: { target: '', others: [] },
};

/**
 * Rubrique « Statuts de la story dans Jira » (033, US3) : pour chaque statut d'une story liée, le
 * statut Jira que vise spec-writer et les autres statuts Jira qui valent ce statut ; sans réglage, la
 * catégorie Jira décide.
 */
@Component({
  selector: 'sw-status-mapping',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule],
  template: `
    <p class="hint">
      Une story liée prend le statut de son ticket Jira. Le statut visé est celui où spec-writer amène le ticket quand
      vous changez le statut de la story ; sans réglage, la catégorie Jira décide (à faire, en cours, terminé).
    </p>
    @if (view(); as v) {
      @if (!v.known.length) {
        <p class="hint">Les statuts du projet apparaîtront ici après la synchronisation de Jira.</p>
      } @else {
        <div class="columns">
          @for (g of groups; track g.key) {
            <fieldset>
              <legend>{{ g.label }}</legend>
              <label class="target">
                Statut visé
                <select [name]="g.key + '-target'" (change)="setTarget(g.key, $any($event.target).value)">
                  <option value="" [selected]="!choices()[g.key].target">Catégorie Jira</option>
                  @for (s of v.known; track s.name) {
                    <option
                      [value]="s.name"
                      [selected]="choices()[g.key].target === s.name"
                      [disabled]="usedElsewhere(g.key, s.name)"
                    >
                      {{ s.name }}
                    </option>
                  }
                </select>
              </label>
              <p class="sub">Valent aussi « {{ g.label }} » :</p>
              @for (s of v.known; track s.name) {
                <label>
                  <input
                    type="checkbox"
                    [name]="g.key"
                    [value]="s.name"
                    [checked]="isChecked(g.key, s.name)"
                    [disabled]="usedElsewhere(g.key, s.name) || isTarget(g.key, s.name)"
                    (change)="toggle(g.key, s.name)"
                  />
                  {{ s.name }}
                  @if (isTarget(g.key, s.name)) {
                    <span class="note">(statut visé)</span>
                  } @else if (!s.seen) {
                    <span class="note">(plus vu dans l’index)</span>
                  } @else if (s.category) {
                    <span class="note">({{ category(s) }})</span>
                  }
                </label>
              }
            </fieldset>
          }
        </div>
        <div class="actions">
          <button mat-flat-button type="button" [disabled]="busy()" (click)="save()">Enregistrer</button>
          @if (v.configured) {
            <button mat-button type="button" [disabled]="busy()" (click)="remove()">Revenir aux catégories Jira</button>
          }
        </div>
      }
    }
    @if (problem()) {
      <p class="problem" role="alert">{{ problem() }}</p>
    }
    <p class="sw-visually-hidden" role="status" aria-live="polite">{{ announce() }}</p>
  `,
  styles: `
    .columns {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(14rem, 1fr));
      gap: 1rem;
    }
    fieldset {
      margin: 0;
      padding: 0.75rem 1rem;
      border: 1px solid var(--sw-rule);
      border-radius: var(--sw-radius-field);
    }
    legend {
      font-weight: 600;
      padding: 0 0.25rem;
    }
    label {
      display: flex;
      align-items: center;
      gap: 0.5rem;
      padding: 0.15rem 0;
    }
    label.target {
      flex-direction: column;
      align-items: stretch;
      gap: 0.25rem;
    }
    .sub {
      margin: 0.75rem 0 0.25rem;
      font-size: var(--sw-step--1);
    }
    .note,
    .hint,
    .sub {
      color: var(--sw-ink-soft);
    }
    .note {
      font-size: var(--sw-step--1);
    }
    .actions {
      display: flex;
      gap: 0.5rem;
      margin-top: 0.75rem;
    }
    .problem {
      padding: 0.5rem 0.75rem;
      border-left: 4px solid var(--mat-sys-error, #b3261e);
    }
  `,
})
export class StatusMappingComponent {
  private readonly api = inject(StatusMappingApi);
  readonly projectId = input.required<string>();

  protected readonly groups = GROUPS;
  protected readonly view = signal<StatusMappingView | null>(null);
  protected readonly choices = signal<Record<Group, Choice>>(EMPTY);
  protected readonly busy = signal(false);
  protected readonly problem = signal('');
  protected readonly announce = signal('');

  constructor() {
    effect(() => {
      const id = this.projectId();
      void this.api.get(id).then((v) => this.show(v));
    });
  }

  private show(v: StatusMappingView): void {
    this.view.set(v);
    const choice = (names: string[]): Choice => ({ target: names[0] ?? '', others: names.slice(1) });
    this.choices.set({ ready: choice(v.ready), inProgress: choice(v.inProgress), implemented: choice(v.implemented) });
  }

  protected category(s: KnownStatus): string {
    return s.category === 'new' ? 'à faire' : s.category === 'done' ? 'terminé' : 'en cours';
  }

  protected isTarget(group: Group, name: string): boolean {
    const t = this.choices()[group].target;
    return !!t && same(t, name);
  }

  protected isChecked(group: Group, name: string): boolean {
    return this.isTarget(group, name) || this.choices()[group].others.some((o) => same(o, name));
  }

  /** Un statut Jira ne vaut qu'un seul statut de la story. */
  protected usedElsewhere(group: Group, name: string): boolean {
    return GROUPS.some((g) => g.key !== group && this.isChecked(g.key, name));
  }

  protected setTarget(group: Group, name: string): void {
    this.choices.update((all) => ({
      ...all,
      [group]: { target: name, others: all[group].others.filter((o) => !name || !same(o, name)) },
    }));
  }

  protected toggle(group: Group, name: string): void {
    this.choices.update((all) => {
      const others = all[group].others;
      const next = others.some((o) => same(o, name)) ? others.filter((o) => !same(o, name)) : [...others, name];
      return { ...all, [group]: { ...all[group], others: next } };
    });
  }

  private input(): StatusMappingInput {
    const list = (c: Choice) => (c.target ? [c.target, ...c.others] : c.others);
    const c = this.choices();
    return { ready: list(c.ready), inProgress: list(c.inProgress), implemented: list(c.implemented) };
  }

  protected async save(): Promise<void> {
    this.busy.set(true);
    this.problem.set('');
    try {
      this.show(await this.api.save(this.projectId(), this.input()));
      this.announce.set('Réglage enregistré : les stories liées suivent leurs tickets avec ces statuts.');
    } catch (e) {
      this.problem.set(
        e instanceof HttpErrorResponse && isProblem(e.error) ? e.error.userMessage : 'Le réglage n’a pas pu être enregistré.',
      );
    } finally {
      this.busy.set(false);
    }
  }

  protected async remove(): Promise<void> {
    this.busy.set(true);
    try {
      await this.api.remove(this.projectId());
      const v = this.view();
      this.show({ ready: [], inProgress: [], implemented: [], configured: false, known: (v?.known ?? []).filter((s) => s.seen) });
      this.announce.set('Réglage retiré : la catégorie Jira décide du statut des stories.');
    } finally {
      this.busy.set(false);
    }
  }
}
