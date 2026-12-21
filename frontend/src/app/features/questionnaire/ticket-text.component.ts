import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { firstValueFrom } from 'rxjs';
import { ConflictResolution, JiraConflict } from '../../core/jira/jira.model';
import { ConflictDialogComponent } from '../jira/conflict-dialog.component';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MarkdownComponent } from 'ngx-markdown';
import {
  TicketText,
  TicketTextApi,
  TicketTextOrigin,
  TicketTextProposal,
} from '../../core/sessions/ticket-text.api';
import { SwDatePipe } from '../../shared/ui/sw-date.pipe';
import { UnifiedDiffComponent } from '../../shared/ui/unified-diff.component';

const ORIGINS: Record<TicketTextOrigin, string> = {
  AI: 'proposition de l’IA',
  MANUAL: 'saisie',
  INTERVIEW: 'séance de relecture',
  JIRA: 'version Jira reprise',
};

/**
 * Texte du ticket d'une story pas encore rédigée (037) : affiché, retouché à la main, avec
 * l'historique de ses retouches.
 */
@Component({
  selector: 'sw-ticket-text',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MarkdownComponent, SwDatePipe,
    UnifiedDiffComponent],
  template: `
    @if (view(); as v) {
      @if (ahead()) {
        <p class="ahead">Texte retouché, pas encore envoyé dans Jira.</p>
      }
      @if (proposal(); as p) {
        <section class="proposal" aria-label="Proposition de l’IA">
          <h3>Proposition de l’IA</h3>
          @if (p.summary) {
            <p>{{ p.summary }}</p>
          }
          @if (p.stale) {
            <p class="error" role="alert">
              Le texte du ticket a changé depuis cette proposition : rejetez-la et demandez-en une nouvelle.
            </p>
          }
          <sw-unified-diff [diff]="p.unifiedDiff" label="Différences proposées pour le texte du ticket" />
          <div class="actions">
            <button mat-flat-button type="button" [disabled]="p.stale || locked() || saving()" (click)="apply(p)">
              Appliquer au texte du ticket
            </button>
            <button mat-button type="button" [disabled]="saving()" (click)="reject(p)">Rejeter</button>
          </div>
        </section>
      }
      @if (draft() === null) {
        <div class="actions">
          <button mat-stroked-button type="button" [disabled]="locked() || !v.editable || saving()" (click)="startEdit()">
            Modifier le texte
          </button>
          @if (ahead()) {
            <button mat-flat-button type="button" [disabled]="locked() || !v.editable || saving()" (click)="push()">
              Envoyer vers Jira
            </button>
          }
        </div>
        @if (confirmTake()) {
          <div class="confirm" role="alert">
            <p>Vos retouches pas encore envoyées seront abandonnées : le texte redevient celui du ticket dans Jira.</p>
            <button mat-stroked-button type="button" [disabled]="saving()" (click)="push('TAKE_JIRA')">
              Reprendre la version Jira
            </button>
            <button mat-button type="button" (click)="confirmTake.set(false)">Annuler</button>
          </div>
        }
        <article class="document" aria-label="Texte du ticket">
          <markdown [data]="v.text" />
        </article>
      } @else {
        <form class="editor" (ngSubmit)="save()">
          <mat-form-field appearance="outline" class="field">
            <mat-label>Texte du ticket</mat-label>
            <textarea matInput name="ticketText" rows="16" [ngModel]="draft()" (ngModelChange)="draft.set($event)"
              [attr.aria-describedby]="error() ? 'ticket-text-error' : null"></textarea>
            <mat-hint>Markdown : titres, listes, gras, liens et tableaux sont repris dans Jira.</mat-hint>
          </mat-form-field>
          @if (error(); as e) {
            <p id="ticket-text-error" class="error" role="alert">{{ e }}</p>
          }
          <div class="actions">
            <button mat-flat-button type="submit" [disabled]="saving()">Enregistrer</button>
            <button mat-button type="button" [disabled]="saving()" (click)="cancel()">Annuler</button>
          </div>
        </form>
      }
      <p class="sw-visually-hidden" role="status" aria-live="polite">{{ announce() }}</p>
      @if (v.edits.length) {
        <details class="history">
          <summary>Historique des retouches ({{ v.edits.length }})</summary>
          <ol>
            @for (e of v.edits; track e.at + e.origin) {
              <li>
                <p class="when">{{ e.at | swDate: 'd MMMM y, HH:mm' }} — {{ origin(e.origin) }}</p>
                <sw-unified-diff [diff]="e.unifiedDiff" label="Retouche du texte du ticket" />
              </li>
            }
          </ol>
        </details>
      }
    }
  `,
  styles: `
    .ahead {
      margin: 0 0 0.5rem;
      font-weight: 600;
    }
    .actions {
      display: flex;
      gap: 0.5rem;
      margin: 0.5rem 0;
    }
    .field {
      width: 100%;
    }
    .error {
      color: var(--mat-sys-error);
    }
    .confirm {
      margin: 0.5rem 0;
      padding: 0.5rem 0.75rem;
      border: 1px solid var(--sw-rule);
      border-radius: var(--sw-radius-field);
    }
    .proposal {
      margin: 0.5rem 0 1rem;
      padding: 0.75rem 1rem;
      border: 1px solid var(--sw-rule);
      border-left: 3px solid var(--sw-pencil);
      border-radius: var(--sw-radius-field);
    }
    .proposal h3 {
      margin: 0 0 0.5rem;
    }
    .history ol {
      list-style: none;
      padding: 0;
    }
    .when {
      margin: 0.75rem 0 0.25rem;
      font-weight: 600;
    }
  `,
})
export class TicketTextComponent implements OnInit {
  private readonly api = inject(TicketTextApi);
  private readonly dialog = inject(MatDialog);

  readonly sessionId = input.required<string>();
  /** Story implémentée : aucune retouche. */
  readonly locked = input(false);
  /** Le texte a changé : la page met à jour la story. */
  readonly changed = output<TicketText>();
  /** Une proposition attend sa relecture (ou ne l'attend plus). */
  readonly reviewing = output<boolean>();

  protected readonly view = signal<TicketText | null>(null);
  protected readonly draft = signal<string | null>(null);
  protected readonly proposal = signal<TicketTextProposal | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly announce = signal('');
  /** Reprise de la version Jira choisie dans la boîte de conflit : à confirmer (US2-3). */
  protected readonly confirmTake = signal(false);
  protected readonly ahead = computed(() => {
    const s = this.view()?.syncState;
    return s === 'LOCAL_AHEAD' || s === 'CONFLICT';
  });
  private baseHash = '';

  async ngOnInit(): Promise<void> {
    await this.reload();
  }

  async reload(): Promise<void> {
    this.view.set(await this.api.get(this.sessionId()));
  }

  /** Proposition de l'IA rédigée dans la discussion (US1), relue ici par diff. */
  async review(proposalId: string): Promise<void> {
    try {
      this.proposal.set(await this.api.proposal(this.sessionId(), proposalId));
      this.reviewing.emit(true);
      this.announce.set('Proposition de l’IA à relire.');
    } catch {
      // le bandeau des erreurs dit pourquoi (proposition expirée)
    }
  }

  protected async apply(p: TicketTextProposal): Promise<void> {
    this.saving.set(true);
    try {
      const applied = await this.api.accept(this.sessionId(), p.id);
      this.view.set(applied);
      this.closeProposal();
      this.announce.set('Proposition appliquée au texte du ticket.');
      this.changed.emit(applied);
    } catch {
      // le bandeau des erreurs dit pourquoi (texte changé entre-temps, proposition expirée)
    } finally {
      this.saving.set(false);
    }
  }

  protected async reject(p: TicketTextProposal): Promise<void> {
    this.saving.set(true);
    try {
      await this.api.discard(this.sessionId(), p.id);
    } catch {
      // une proposition déjà expirée est rejetée de fait
    } finally {
      this.saving.set(false);
      this.closeProposal();
      this.announce.set('Proposition rejetée.');
    }
  }

  private closeProposal(): void {
    this.proposal.set(null);
    this.reviewing.emit(false);
  }

  protected origin(o: TicketTextOrigin): string {
    return ORIGINS[o];
  }

  protected startEdit(): void {
    const v = this.view();
    if (!v) {
      return;
    }
    this.baseHash = v.hash;
    this.error.set(null);
    this.draft.set(v.text);
  }

  protected cancel(): void {
    this.draft.set(null);
    this.error.set(null);
  }

  /** Envoi vers Jira ; un conflit ouvre la boîte de la 035, sans « Je les intègre moi-même ». */
  protected async push(resolution?: 'OVERWRITE' | 'TAKE_JIRA'): Promise<void> {
    this.saving.set(true);
    this.confirmTake.set(false);
    try {
      const outcome = await this.api.push(this.sessionId(), resolution);
      if (outcome.kind === 'pushed') {
        this.view.set(outcome.view);
        this.announce.set(resolution === 'TAKE_JIRA' ? 'Version Jira reprise.' : 'Texte envoyé dans Jira.');
        this.changed.emit(outcome.view);
        return;
      }
      const choice = await firstValueFrom(
        this.dialog
          .open<ConflictDialogComponent, JiraConflict, ConflictResolution>(ConflictDialogComponent, {
            data: { ...outcome.conflict, allowIntegrate: false },
            width: '48rem',
            maxWidth: '95vw',
            autoFocus: 'first-heading',
          })
          .afterClosed(),
      );
      if (choice === 'OVERWRITE') {
        this.saving.set(false);
        await this.push('OVERWRITE');
      } else if (choice === 'TAKE_JIRA') {
        this.confirmTake.set(true);
      }
    } catch {
      // le bandeau des erreurs dit quoi faire
    } finally {
      this.saving.set(false);
    }
  }

  protected async save(): Promise<void> {
    const text = this.draft() ?? '';
    if (!text.trim()) {
      this.error.set('Le texte du ticket ne peut pas être vide.');
      return;
    }
    this.saving.set(true);
    try {
      const saved = await this.api.edit(this.sessionId(), text, this.baseHash);
      this.view.set(saved);
      this.draft.set(null);
      this.error.set(null);
      this.announce.set('Texte du ticket enregistré.');
      this.changed.emit(saved);
    } catch {
      // le bandeau des erreurs dit pourquoi (texte changé entre-temps, story implémentée) ; la saisie reste
      this.error.set('Le texte n’a pas été enregistré : rechargez la page si le texte a changé entre-temps.');
    } finally {
      this.saving.set(false);
    }
  }
}
