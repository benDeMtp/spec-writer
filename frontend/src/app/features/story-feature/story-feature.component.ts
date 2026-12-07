import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { isProblem } from '../../core/http/problem';
import { RELIABILITY_LABELS } from '../../core/knowledge/provenance';
import { StoryFeatureApi } from '../../core/story-feature/story-feature.api';
import { FeatureChange, StoryFeatureView, reasonText } from '../../core/story-feature/story-feature.model';
import { SwDatePipe } from '../../shared/ui/sw-date.pipe';

/**
 * Feature de la story (029, contracts/ui.md) : la page Confluence retrouvée par l'Epic du ticket,
 * ou la raison de son absence ; la changer, l'écarter, revenir à l'automatique.
 */
@Component({
  selector: 'sw-story-feature',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, SwDatePipe],
  template: `
    <section class="feature" aria-label="Feature de la story">
      @if (view(); as v) {
        <div class="line">
          @switch (v.state) {
            @case ('FOUND') {
              <p>
                <span class="label">Feature :</span>
                <a [href]="v.page?.url" target="_blank" rel="noopener noreferrer"
                  >{{ v.page?.title }}<span class="sw-visually-hidden"> (nouvel onglet)</span></a
                >
                @if (v.epic; as e) {
                  <span class="meta">
                    · par l’Epic
                    @if (e.url) {
                      <a [href]="e.url" target="_blank" rel="noopener noreferrer"
                        >{{ e.key }}<span class="sw-visually-hidden"> (nouvel onglet)</span></a
                      >
                    } @else {
                      {{ e.key }}
                    }
                    @if (e.summary) {
                      · {{ e.summary }}
                    }
                  </span>
                }
                @if (v.page?.updatedAt) {
                  <span class="meta">· version du {{ v.page!.updatedAt | swDate: 'd MMM y' }}</span>
                }
                @if (v.page && !v.page.verified) {
                  <span class="meta warn">(non vérifiée : Confluence injoignable)</span>
                }
                <span class="meta">· {{ levelLabel() }}</span>
              </p>
            }
            @case ('CHOSEN') {
              <p>
                <span class="label">Feature :</span>
                <a [href]="v.page?.url" target="_blank" rel="noopener noreferrer"
                  >{{ v.page?.title }}<span class="sw-visually-hidden"> (nouvel onglet)</span></a
                >
                <span class="meta">· choisie</span>
                @if (v.page?.updatedAt) {
                  <span class="meta">· version du {{ v.page!.updatedAt | swDate: 'd MMM y' }}</span>
                }
                @if (v.page && !v.page.verified) {
                  <span class="meta warn">(non vérifiée : Confluence injoignable)</span>
                }
                <span class="meta">· {{ levelLabel() }}</span>
              </p>
            }
            @case ('AMBIGUOUS') {
              <p>
                <span class="label">Feature :</span> plusieurs pages possibles pour l’Epic {{ v.epic?.key }}.
                Choisissez celle qui décrit la feature :
              </p>
              <ul class="candidates">
                @for (c of v.candidates; track c.id) {
                  <li>
                    <button mat-stroked-button type="button" [disabled]="busy()" (click)="choosePage(c.id)">
                      {{ c.title }}
                    </button>
                  </li>
                }
              </ul>
            }
            @case ('EXCLUDED') {
              <p><span class="label">Feature écartée :</span> rien n’est transmis.</p>
            }
            @default {
              <p><span class="label">Pas de feature :</span> {{ reason() }}</p>
            }
          }
          @if (v.refreshing) {
            <span class="meta">vérification…</span>
          }
        </div>
        <div class="actions">
          @if (v.state === 'FOUND' || v.state === 'CHOSEN' || v.state === 'UNREADABLE') {
            <button mat-button type="button" (click)="openChoice()">Changer de page</button>
            <button mat-button type="button" [disabled]="busy()" (click)="apply({ mode: 'EXCLUDED' })">Écarter</button>
          } @else if (v.state !== 'AMBIGUOUS') {
            <button mat-button type="button" (click)="openChoice()">Choisir une page</button>
          } @else {
            <button mat-button type="button" (click)="openChoice()">Autre page</button>
          }
          @if (v.mode !== 'AUTO') {
            <button mat-button type="button" [disabled]="busy()" (click)="apply({ mode: 'AUTO' })">
              Revenir à l’automatique
            </button>
          }
        </div>
        @if (choosing()) {
          <form class="choose" (submit)="$event.preventDefault(); chooseAddress()">
            <label for="feature-address">Adresse de la page Confluence de la feature</label>
            <input
              id="feature-address"
              #address
              type="url"
              maxlength="2000"
              [value]="draft()"
              (input)="draft.set($any($event.target).value)"
              [attr.aria-describedby]="error() ? 'feature-error' : null"
              [attr.aria-invalid]="error() ? 'true' : null"
            />
            @if (error(); as e) {
              <p id="feature-error" class="error">{{ e }}</p>
            }
            <div class="buttons">
              <button mat-flat-button type="submit" [disabled]="busy() || !draft().trim()">Choisir</button>
              <button mat-button type="button" (click)="closeChoice()">Annuler</button>
            </div>
          </form>
        }
      }
      <p class="sw-visually-hidden" aria-live="polite">{{ announce() }}</p>
    </section>
  `,
  styles: `
    .feature {
      margin: 0 0 1.25rem;
      padding: 0.5rem 0.75rem;
      border-left: 3px solid var(--sw-rule);
      font-size: var(--sw-step--1, 0.9rem);
    }
    .line p {
      margin: 0;
    }
    .label {
      font-weight: 600;
    }
    .meta {
      color: var(--sw-ink-soft, inherit);
      margin-left: 0.25rem;
    }
    .warn {
      color: var(--sw-warn, inherit);
    }
    .candidates {
      list-style: none;
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
      padding: 0;
      margin: 0.5rem 0 0;
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 0.25rem;
      margin-top: 0.25rem;
    }
    .choose {
      display: grid;
      gap: 0.35rem;
      margin-top: 0.5rem;
      max-width: 40rem;
    }
    .choose input {
      padding: 0.4rem 0.5rem;
      font: inherit;
    }
    .error {
      margin: 0;
      color: var(--sw-error, #b3261e);
    }
    .buttons {
      display: flex;
      gap: 0.5rem;
    }
  `,
})
export class StoryFeatureComponent {
  readonly sessionId = input.required<string>();

  private readonly api = inject(StoryFeatureApi);
  private readonly address = viewChild<ElementRef<HTMLInputElement>>('address');
  protected readonly view = signal<StoryFeatureView | null>(null);
  protected readonly busy = signal(false);
  protected readonly choosing = signal(false);
  protected readonly draft = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly announce = signal('');
  protected readonly reason = computed(() => {
    const v = this.view();
    return v ? reasonText(v) : '';
  });
  protected readonly levelLabel = computed(() => {
    const v = this.view();
    return v ? `fiabilité : ${RELIABILITY_LABELS[v.level].toLowerCase()}` : '';
  });
  private timer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    effect(() => {
      const id = this.sessionId();
      untracked(() => void this.load(id, true));
    });
    inject(DestroyRef).onDestroy(() => {
      if (this.timer) {
        clearTimeout(this.timer);
      }
    });
  }

  private async load(id: string, again: boolean): Promise<void> {
    try {
      const v = await this.api.get(id);
      if (id !== this.sessionId()) {
        return;
      }
      this.view.set(v);
      // une résolution tourne en arrière-plan : une seule relecture, un peu plus tard (R7)
      if (v.refreshing && again) {
        this.timer = setTimeout(() => void this.load(id, false), 2000);
      }
    } catch {
      // la story reste utilisable sans sa feature
    }
  }

  protected openChoice(): void {
    this.error.set(null);
    this.choosing.set(true);
    setTimeout(() => this.address()?.nativeElement.focus());
  }

  protected closeChoice(): void {
    this.choosing.set(false);
    this.draft.set('');
    this.error.set(null);
  }

  protected chooseAddress(): void {
    const address = this.draft().trim();
    if (address) {
      void this.apply({ mode: 'CHOSEN', address });
    }
  }

  protected choosePage(pageId: string): void {
    void this.apply({ mode: 'CHOSEN', pageId });
  }

  protected async apply(change: FeatureChange): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      const v = await this.api.change(this.sessionId(), change);
      this.view.set(v);
      this.closeChoice();
      this.announce.set(
        v.state === 'EXCLUDED'
          ? 'Feature écartée.'
          : v.page
            ? `Feature : ${v.page.title}.`
            : `Pas de feature : ${reasonText(v)}`,
      );
    } catch (e) {
      const body = e instanceof HttpErrorResponse ? e.error : null;
      this.error.set(isProblem(body) ? body.userMessage : 'La page n’a pas pu être choisie. Réessayez.');
      if (!this.choosing()) {
        this.choosing.set(true);
      }
    } finally {
      this.busy.set(false);
    }
  }
}
