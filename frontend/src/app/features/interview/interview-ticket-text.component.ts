import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { MarkdownComponent } from 'ngx-markdown';
import { Stop } from '../../core/interviews/interviews.model';

/**
 * Texte du ticket relu en séance (037, R6), passage par passage. Chaque passage porte son ancre
 * (`data-anchor`) : sélectionner un passage y rattache une remarque ou une question, comme sur une
 * spécification.
 */
@Component({
  selector: 'sw-interview-ticket-text',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MarkdownComponent],
  template: `
    @for (stop of passages(); track stop.anchor.element) {
      <section class="el passage" [attr.data-anchor]="stop.anchor.element" [attr.aria-label]="stop.label">
        <p class="label" aria-hidden="true">{{ stop.label }}</p>
        <markdown [data]="stop.text" />
      </section>
    } @empty {
      <p>Le texte du ticket est vide.</p>
    }
  `,
  styles: `
    .passage {
      padding: 0.25rem 0 0.75rem;
      border-bottom: 1px solid var(--sw-rule);
    }
    .label {
      margin: 0.5rem 0 0;
      font-size: 0.8rem;
      color: var(--sw-ink-soft, inherit);
    }
  `,
})
export class InterviewTicketTextComponent {
  readonly stops = input.required<Stop[]>();
  protected readonly passages = computed(() => this.stops().filter((s) => s.kind === 'PASSAGE'));
}
