import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { AgentContext } from '../../core/agent/agent-context';
import { ProjectsStore } from '../../core/projects/projects.store';

/**
 * Ce que l'agent recevra avec la prochaine question (028, FR-007, FR-008) : l'objet de l'écran,
 * qu'on peut retirer puis remettre ; à défaut, le projet seul.
 */
@Component({
  selector: 'sw-agent-context-line',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule],
  template: `
    <p class="line" data-testid="agent-context">
      @if (label(); as l) {
        @if (context.withdrawn()) {
          <span>Sans contexte</span>
          <button mat-button type="button" [attr.aria-label]="'Remettre le contexte ' + l.label" (click)="context.restore()">
            Remettre
          </button>
        } @else {
          <span><span class="what">L’agent voit :</span> {{ l.label }}</span>
          <button mat-button type="button" [attr.aria-label]="'Retirer le contexte ' + l.label" (click)="context.withdraw()">
            Retirer
          </button>
        }
      } @else if (context.ref()) {
        <span class="hint">Lecture de ce que montre l’écran…</span>
      } @else {
        <span><span class="what">L’agent voit :</span> {{ project() }}</span>
      }
    </p>
  `,
  styles: `
    .line {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0 0.5rem;
      margin: 0 0 0.25rem;
      font-size: 0.875rem;
      color: var(--sw-ink-soft);
    }
    .what {
      font-weight: 600;
    }
    .line > span {
      overflow-wrap: anywhere;
    }
  `,
})
export class AgentContextLineComponent {
  protected readonly context = inject(AgentContext);
  private readonly projects = inject(ProjectsStore);
  protected readonly label = this.context.label;
  protected readonly project = computed(() => {
    const p = this.projects.current();
    return p ? `projet ${p.name}` : 'le projet';
  });
}
