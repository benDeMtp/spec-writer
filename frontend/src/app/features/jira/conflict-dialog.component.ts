import { SwDatePipe } from '../../shared/ui/sw-date.pipe';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MarkdownComponent } from 'ngx-markdown';
import { ConflictResolution, JiraConflict } from '../../core/jira/jira.model';
import { UnifiedDiffComponent } from '../../shared/ui/unified-diff.component';

/**
 * Le ticket a changé dans Jira depuis la dernière lecture (FR-048). 035 : ce qui a changé dans Jira
 * est montré par le diff depuis le dernier échange (le texte Jira entier si la référence n'est pas
 * connue), votre version reste repliée ; trois choix explicites, sans fusion par l'IA. Rien n'est
 * écrit tant que l'utilisateur n'a pas choisi.
 */
@Component({
  selector: 'sw-conflict-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [SwDatePipe, MarkdownComponent, MatButtonModule, MatDialogModule, UnifiedDiffComponent],
  template: `
    <h2 mat-dialog-title>Le ticket a été modifié dans Jira</h2>
    <mat-dialog-content>
      <p>
        Quelqu'un a modifié le ticket le {{ data.jiraUpdated | swDate: 'd MMMM y à HH:mm' }}, après votre dernière
        lecture. Rien n'a été envoyé. Reprenez la version Jira, reportez vous-même ses changements dans votre
        version, ou écrasez-la avec la vôtre.
      </p>
      <section aria-labelledby="jira-version" class="version">
        <h3 id="jira-version">Ce qui a changé dans Jira</h3>
        @if (data.referenceKnown && data.jiraDiff) {
          <sw-unified-diff [diff]="data.jiraDiff" label="Changements dans Jira depuis le dernier échange" />
        } @else {
          <p>Le texte de départ n'est pas connu : voici la version Jira entière.</p>
          <div class="body" tabindex="0" aria-labelledby="jira-version">
            <markdown [data]="data.jiraDescriptionMarkdown" />
          </div>
        }
      </section>
      <details class="local">
        <summary>Votre version</summary>
        <section aria-label="Votre version" class="version">
          <div class="body" tabindex="0" aria-label="Votre version"><markdown [data]="data.localMarkdown" /></div>
        </section>
      </details>
    </mat-dialog-content>
    <mat-dialog-actions class="choices">
      <button mat-button type="button" [mat-dialog-close]="undefined">Annuler</button>
      <span class="spacer"></span>
      <button mat-stroked-button type="button" [mat-dialog-close]="choice('TAKE_JIRA')">Reprendre la version Jira</button>
      @if (data.allowIntegrate !== false) {
        <button mat-stroked-button type="button" [mat-dialog-close]="choice('INTEGRATE')">Je les intègre moi-même</button>
      }
      <button mat-flat-button type="button" [mat-dialog-close]="choice('OVERWRITE')">Écraser avec ma version</button>
    </mat-dialog-actions>
  `,
  styles: `
    .local {
      margin-top: 1rem;
    }
    summary {
      cursor: pointer;
      font-weight: 650;
    }
    h3 {
      margin: 0 0 0.35rem;
      font-size: var(--sw-step-0);
      font-weight: 650;
    }
    .body {
      max-height: 20rem;
      overflow: auto;
      padding: 0.5rem 0.75rem;
      border: 1px solid var(--sw-rule);
      border-radius: var(--sw-radius-field);
      font-family: var(--sw-font-doc);
      overflow-wrap: anywhere;
    }
    .body:focus-visible {
      outline: 2px solid var(--sw-pencil);
      outline-offset: 2px;
    }
    .choices {
      flex-wrap: wrap;
      gap: 0.5rem;
    }
    .spacer {
      flex: 1;
    }
  `,
})
export class ConflictDialogComponent {
  protected readonly data = inject<JiraConflict>(MAT_DIALOG_DATA);

  protected choice(resolution: ConflictResolution): ConflictResolution {
    return resolution;
  }
}
