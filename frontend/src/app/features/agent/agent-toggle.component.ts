import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { AgentPanelStore } from '../../core/agent/agent-panel.store';

/** Bouton « Agent » (028, FR-001), toujours au même endroit : ouvre et ferme le panneau. */
@Component({
  selector: 'sw-agent-toggle',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule],
  template: `
    @if (store.available()) {
      <button
        id="agent-toggle"
        data-tour="agent-toggle"
        mat-flat-button
        type="button"
        aria-controls="agent-panel"
        [attr.aria-expanded]="store.open()"
        [disabled]="store.drafting() && store.open()"
        (click)="store.toggle()"
      >
        {{ store.open() ? 'Fermer l’agent' : 'Agent' }}
      </button>
    }
  `,
  styles: `
    :host {
      display: block;
      margin: 0 0 1.5rem 0.75rem;
    }
    :host:empty {
      display: none;
    }
  `,
})
export class AgentToggleComponent {
  protected readonly store = inject(AgentPanelStore);
}
