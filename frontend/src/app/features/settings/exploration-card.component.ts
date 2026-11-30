import { ChangeDetectionStrategy, Component, OnDestroy, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import {
  ExplorationApi,
  ExplorationModelState,
  ExplorationSettings,
  QualificationProgress,
} from '../../core/settings/exploration.api';

const PERCENT = new Intl.NumberFormat('fr-FR', { style: 'percent', maximumFractionDigits: 0 });
const DAY = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'long', timeZone: 'Europe/Paris' });
const POLL_MS = 1000;

/** État d'un modèle en vocabulaire métier. */
export function verdictLabel(m: ExplorationModelState): string {
  const when = m.date ? ` le ${DAY.format(new Date(m.date))}` : '';
  const where = m.origin === 'LOCAL' ? ', qualifié sur ce poste' : '';
  switch (m.verdict) {
    case 'QUALIFIED':
      return `qualifié (rappel ${PERCENT.format(m.recall ?? 0)}${where}${when})`;
    case 'NOT_RELIABLE':
      return `pas assez fiable (rappel ${PERCENT.format(m.recall ?? 0)}${when})`;
    case 'STALE':
      return 'à requalifier : la consigne d’exploration a changé';
    case 'NONE':
      return 'non qualifié';
  }
}

/** Le modèle utilisé et, en cas de repli, pourquoi. */
export function effectiveLabel(s: ExplorationSettings): string {
  if (s.effective) {
    return `Les documents trop longs sont lus par ${s.effective}.`;
  }
  switch (s.fallback) {
    case 'UNAVAILABLE':
      return `Le modèle choisi (${s.chosen}) n’est plus disponible pour votre compte : le modèle de la génération est utilisé.`;
    case 'NOT_QUALIFIED':
      return `Le modèle choisi (${s.chosen}) n’est plus qualifié : le modèle de la génération est utilisé.`;
    default:
      return 'Le modèle de la génération lit les documents trop longs.';
  }
}

/**
 * Modèle d'exploration des documents (025, US3, US5) : seuls les modèles disponibles et qualifiés
 * se choisissent ; sans choix, le modèle de la génération est utilisé. Un modèle non qualifié peut
 * être qualifié sur ce poste, après l'annonce du nombre de requêtes et une confirmation.
 */
@Component({
  selector: 'sw-exploration-card',
  imports: [MatButtonModule, MatFormFieldModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sheet" aria-labelledby="exploration-title" data-testid="exploration-card">
      <h3 id="exploration-title">Exploration des documents</h3>
      <p class="scope">
        Un document trop long pour la génération est lu en entier par un modèle d’exploration, qui
        n’en transmet que des passages recopiés mot pour mot. Un modèle moins coûteux peut s’en
        charger s’il est qualifié.
      </p>
      @if (settings(); as s) {
        <p class="effective">{{ effective(s) }}</p>
        <mat-form-field appearance="outline" class="model">
          <mat-label>Modèle d’exploration</mat-label>
          <mat-select
            [value]="s.chosen ?? GENERATION"
            [disabled]="busy()"
            (selectionChange)="choose($event.value)"
          >
            <mat-select-trigger>{{ chosenName(s) }}</mat-select-trigger>
            <mat-option [value]="GENERATION">Modèle de la génération</mat-option>
            @for (m of s.models; track m.id) {
              <mat-option [value]="m.id" [disabled]="m.verdict !== 'QUALIFIED'">
                {{ m.name }} <span class="verdict">{{ verdict(m) }}</span>
              </mat-option>
            }
          </mat-select>
          <mat-hint>Seuls les modèles qualifiés pour l’exploration se choisissent.</mat-hint>
        </mat-form-field>
        @if (unqualified(s); as candidates) {
          @if (candidates.length && !running()) {
            <div class="qualify">
              <mat-form-field appearance="outline" class="model">
                <mat-label>Modèle à qualifier</mat-label>
                <mat-select [value]="candidate()?.id" (selectionChange)="pick(s, $event.value)">
                  @for (m of candidates; track m.id) {
                    <mat-option [value]="m.id"
                      >{{ m.name }} <span class="verdict">{{ verdict(m) }}</span></mat-option
                    >
                  }
                </mat-select>
              </mat-form-field>
              <button
                mat-stroked-button
                type="button"
                [disabled]="!candidate()"
                (click)="ask(candidate()!)"
              >
                Qualifier ce modèle pour l’exploration
              </button>
            </div>
          }
        }
      }
      @if (confirming(); as m) {
        <div class="confirm" role="group" aria-labelledby="confirm-text">
          <p id="confirm-text">
            La qualification de {{ m.name }} consomme environ {{ m.requests }} requêtes GitHub
            Copilot, sur un corpus fabriqué : aucun document de vos projets n’est envoyé.
          </p>
          <button mat-flat-button type="button" (click)="qualify(m)">
            Lancer la qualification
          </button>
          <button mat-button type="button" (click)="confirming.set(null)">Annuler</button>
        </div>
      }
      @if (progress(); as p) {
        <div class="progress">
          @if (p.state === 'RUNNING') {
            <progress
              [value]="p.done"
              [max]="p.requests"
              [attr.aria-label]="'Qualification de ' + p.model"
            ></progress>
          }
        </div>
      }
      <p class="hint" role="status" aria-live="polite">{{ message() }}</p>
    </section>
  `,
  styleUrl: './settings-card.scss',
  styles: `
    .model {
      width: 100%;
      max-width: 36rem;
    }
    .verdict {
      margin-left: 0.25rem;
      font-size: 0.8125rem;
      opacity: 0.8;
    }
    .qualify {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 0 1rem;
      margin-top: 0.5rem;
    }
    progress {
      width: 100%;
    }
  `,
})
export class ExplorationCardComponent implements OnDestroy {
  private readonly api = inject(ExplorationApi);
  private timer: ReturnType<typeof setTimeout> | undefined;

  protected readonly settings = signal<ExplorationSettings | null>(null);
  protected readonly busy = signal(false);
  protected readonly running = signal(false);
  protected readonly confirming = signal<ExplorationModelState | null>(null);
  protected readonly progress = signal<QualificationProgress | null>(null);
  protected readonly message = signal('');
  protected readonly candidate = signal<ExplorationModelState | null>(null);
  /** Valeur de l'option « Modèle de la génération » (pas de modèle choisi). */
  protected readonly GENERATION = '';

  constructor() {
    void this.load();
  }

  ngOnDestroy(): void {
    clearTimeout(this.timer);
  }

  protected verdict(m: ExplorationModelState): string {
    return verdictLabel(m);
  }

  protected effective(s: ExplorationSettings): string {
    return effectiveLabel(s);
  }

  protected chosenName(s: ExplorationSettings): string {
    return s.models.find((m) => m.id === s.chosen)?.name ?? 'Modèle de la génération';
  }

  protected unqualified(s: ExplorationSettings): ExplorationModelState[] {
    return s.models.filter((m) => m.verdict !== 'QUALIFIED');
  }

  protected pick(s: ExplorationSettings, id: string): void {
    this.candidate.set(s.models.find((m) => m.id === id) ?? null);
  }

  private async load(): Promise<void> {
    try {
      this.settings.set(await this.api.get());
    } catch {
      this.message.set('Le réglage de l’exploration n’a pas pu être lu.');
    }
  }

  protected async choose(value: string | null): Promise<void> {
    const model = value || null;
    this.busy.set(true);
    try {
      this.settings.set(await this.api.choose(model));
      this.message.set(
        model
          ? `Modèle d’exploration : ${model}.`
          : 'Le modèle de la génération lit les documents.',
      );
    } catch {
      this.message.set(
        'Ce modèle ne peut pas être choisi : il n’est pas qualifié ou plus disponible.',
      );
      await this.load();
    } finally {
      this.busy.set(false);
    }
  }

  protected ask(m: ExplorationModelState): void {
    this.confirming.set(m);
  }

  protected async qualify(m: ExplorationModelState): Promise<void> {
    this.confirming.set(null);
    try {
      this.progress.set(await this.api.qualify(m.id));
      this.running.set(true);
      this.message.set(`Qualification de ${m.name} en cours…`);
      this.poll();
    } catch {
      this.message.set('La qualification n’a pas pu démarrer : une autre est peut-être en cours.');
    }
  }

  private poll(): void {
    this.timer = setTimeout(async () => {
      const p = await this.api.current();
      this.progress.set(p);
      if (p?.state === 'RUNNING') {
        this.poll();
        return;
      }
      this.running.set(false);
      if (p?.state === 'DONE' && p.result) {
        const verdict = p.result.verdict === 'QUALIFIED' ? 'qualifié' : 'pas assez fiable';
        const missed = p.result.missed.length
          ? `, faits manqués : ${p.result.missed.join(', ')}`
          : '';
        this.message.set(
          `${p.model} : ${verdict}, qualifié sur ce poste (rappel ${PERCENT.format(p.result.recall)}${missed}).`,
        );
      } else if (p?.state === 'FAILED') {
        this.message.set(
          `La qualification de ${p.model} a été interrompue : ${p.reason ?? 'erreur'}. Relancez-la.`,
        );
      }
      await this.load();
    }, POLL_MS);
  }
}
