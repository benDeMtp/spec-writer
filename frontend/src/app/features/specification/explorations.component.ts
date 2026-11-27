import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ExploredDocument } from '../../core/sessions/sessions.model';

const DATE = new Intl.DateTimeFormat('fr-FR', {
  dateStyle: 'long',
  timeStyle: 'short',
  timeZone: 'Europe/Paris',
});

/** Libellé du modèle d'une exploration : le modèle choisi, sinon celui de la génération et le motif du repli. */
export function explorationModel(x: ExploredDocument): string {
  if (x.model) {
    return x.model;
  }
  return x.fallback === 'UNAVAILABLE'
    ? 'modèle de la génération (le modèle d’exploration choisi n’est plus disponible)'
    : x.fallback === 'NOT_QUALIFIED'
      ? 'modèle de la génération (le modèle d’exploration choisi n’est pas qualifié)'
      : 'modèle de la génération';
}

/** Ce qui est arrivé au document, en vocabulaire métier. */
export function explorationOutcome(x: ExploredDocument): string {
  switch (x.outcome) {
    case 'EXPLORED': {
      const n = x.passages === 1 ? '1 passage retenu' : `${x.passages} passages retenus`;
      const over = x.overflow ? `, ${x.overflow} au-delà de la place disponible` : '';
      return n + over;
    }
    case 'NOTHING':
      return 'rien de pertinent trouvé pour cette demande';
    case 'FAILED':
      return `coupé à la fin d’une section : ${x.failure ?? 'l’exploration a échoué'}`;
  }
}

/**
 * Documents lus par extraction ciblée pour cette version (025, FR-009, FR-010) : trop longs pour
 * l'agent principal, ils ont été lus en entier par un agent d'exploration ; seuls des passages
 * recopiés de la source ont été transmis. Absent quand aucun document n'a été exploré.
 */
@Component({
  selector: 'sw-explorations',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (explorations().length) {
      <section aria-labelledby="explorations-title" data-testid="explorations">
        <h2 id="explorations-title">Documents lus par extraction ciblée</h2>
        <p class="hint">
          Trop longs pour être transmis en entier, ces documents ont été lus par un agent
          d’exploration&nbsp;: seuls des passages recopiés mot pour mot ont été transmis.
        </p>
        <ul>
          @for (x of explorations(); track x.ref) {
            <li [class.failed]="x.outcome === 'FAILED'">
              <strong>{{ x.title }}</strong>
              — {{ outcome(x) }}
              <span class="meta">
                · lu par {{ model(x) }}
                @if (x.reused && x.reusedAt) {
                  · réutilisée du {{ date(x.reusedAt) }}
                }
              </span>
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    ul {
      padding-left: 1.25rem;
    }
    .hint,
    .meta {
      color: var(--mat-sys-on-surface-variant);
    }
    li.failed {
      color: var(--mat-sys-error);
    }
  `,
})
export class ExplorationsComponent {
  readonly explorations = input<ExploredDocument[]>([]);

  outcome(x: ExploredDocument): string {
    return explorationOutcome(x);
  }

  model(x: ExploredDocument): string {
    return explorationModel(x);
  }

  date(at: string): string {
    return DATE.format(new Date(at));
  }
}
