import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { isProblem } from '../../core/http/problem';
import { TechnicalIssueTypesApi } from '../../core/projects/technical-issue-types.api';

/**
 * 030 (contracts/ui.md) : rubrique « Stories techniques ». Les tickets Jira de ces types sont
 * importés comme stories techniques ; cases des types de l'instance, saisie libre si Jira est
 * injoignable.
 */
@Component({
  selector: 'sw-technical-issue-types',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule],
  template: `
    <fieldset>
      <legend>Types de ticket Jira importés comme stories techniques</legend>
      @if (choices().length) {
        @for (t of choices(); track t) {
          <label class="choice">
            <input type="checkbox" [checked]="isChosen(t)" [disabled]="!loaded()" (change)="toggle(t)" />
            {{ t }}
          </label>
        }
      } @else {
        <label for="sw-technical-types">Types, séparés par des virgules</label>
        <input
          id="sw-technical-types"
          type="text"
          autocomplete="off"
          aria-describedby="sw-technical-types-hint"
          [value]="typed()"
          [disabled]="!loaded()"
          (input)="typed.set($any($event.target).value)"
        />
        <p id="sw-technical-types-hint" class="hint">
          Jira ne donne pas ses types de ticket : saisissez-les tels que Jira les affiche, par exemple « Tâche
          technique, Spike ».
        </p>
      }
    </fieldset>
    <div class="actions">
      <button mat-flat-button type="button" [disabled]="busy() || !loaded()" (click)="save()">Enregistrer</button>
    </div>
    @if (problem()) {
      <p class="problem" role="alert">{{ problem() }}</p>
    }
    <p class="sw-visually-hidden" role="status" aria-live="polite">{{ announce() }}</p>
  `,
  styles: `
    fieldset {
      border: none;
      padding: 0;
      margin: 0;
      display: grid;
      gap: 0.25rem;
      max-width: 32rem;
    }
    legend {
      font-weight: 600;
      margin-bottom: 0.25rem;
    }
    .choice {
      display: flex;
      gap: 0.5rem;
      align-items: center;
    }
    input[type='text'] {
      font: inherit;
      padding: 0.4rem 0.5rem;
      border: 1px solid var(--sw-rule);
      border-radius: var(--sw-radius-field);
    }
    .hint {
      color: var(--sw-ink-soft);
      margin: 0.25rem 0;
    }
    .actions {
      margin: 0.5rem 0 1rem;
    }
    .problem {
      padding: 0.5rem 0.75rem;
      border-left: 4px solid var(--mat-sys-error, #b3261e);
    }
  `,
})
export class TechnicalIssueTypesComponent {
  private readonly api = inject(TechnicalIssueTypesApi);
  readonly projectId = input.required<string>();

  private readonly available = signal<string[]>([]);
  protected readonly chosen = signal<string[]>([]);
  protected readonly typed = signal('');
  protected readonly busy = signal(false);
  /** Réglage lu : avant, une saisie serait écrasée par la lecture (champs désactivés). */
  protected readonly loaded = signal(false);
  protected readonly problem = signal('');
  protected readonly announce = signal('');

  /** Types de l'instance, plus ceux réglés qu'elle ne propose plus. */
  protected readonly choices = computed(() => {
    const all = [...this.available()];
    if (!all.length) {
      return all;
    }
    for (const t of this.chosen()) {
      if (!all.some((a) => same(a, t))) {
        all.push(t);
      }
    }
    return all;
  });

  constructor() {
    effect(() => {
      const id = this.projectId();
      this.loaded.set(false);
      void this.api
        .get(id)
        .then((v) => this.show(v.issueTypes, v.available))
        .catch(() => this.problem.set('Le réglage n’a pas pu être lu. Rechargez la page.'))
        .finally(() => this.loaded.set(true));
    });
  }

  protected isChosen(type: string): boolean {
    return this.chosen().some((c) => same(c, type));
  }

  protected toggle(type: string): void {
    this.chosen.update((all) => (all.some((c) => same(c, type)) ? all.filter((c) => !same(c, type)) : [...all, type]));
  }

  protected async save(): Promise<void> {
    const types = this.choices().length
      ? this.chosen()
      : this.typed()
          .split(',')
          .map((t) => t.trim())
          .filter((t) => t);
    this.busy.set(true);
    this.problem.set('');
    try {
      const v = await this.api.save(this.projectId(), types);
      this.show(v.issueTypes, v.available);
      this.announce.set(
        v.issueTypes.length
          ? `Types enregistrés : ${v.issueTypes.join(', ')}.`
          : 'Aucun type : les tickets importés sont des stories fonctionnelles.',
      );
    } catch (e) {
      this.problem.set(
        e instanceof HttpErrorResponse && isProblem(e.error)
          ? e.error.userMessage
          : 'Les types n’ont pas pu être enregistrés.',
      );
    } finally {
      this.busy.set(false);
    }
  }

  private show(issueTypes: string[], available: string[]): void {
    this.available.set(available);
    this.chosen.set(issueTypes);
    this.typed.set(issueTypes.join(', '));
  }
}

function same(a: string, b: string): boolean {
  return a.toLocaleLowerCase() === b.toLocaleLowerCase();
}
