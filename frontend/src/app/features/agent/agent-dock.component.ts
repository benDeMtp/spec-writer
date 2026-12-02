import { A11yModule } from '@angular/cdk/a11y';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { AGENT_PANEL_MIN, AgentPanelStore } from '../../core/agent/agent-panel.store';
import { AgentPanelComponent } from './agent-panel.component';

/** Sous cette largeur, le panneau passe par-dessus l'écran (028, cas limite « écran étroit »). */
export const AGENT_NARROW = 1100;
const STEP = 32;

/**
 * Place du panneau de l'agent dans la coquille (028, R1) : colonne de droite fixe, réglable, qui
 * réserve sa largeur au contenu (`--sw-agent-space`) ; par-dessus l'écran quand la fenêtre est
 * étroite. Le panneau lui-même n'est chargé qu'à sa première ouverture.
 */
@Component({
  selector: 'sw-agent-dock',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [A11yModule, AgentPanelComponent],
  template: `
    @if (store.visible()) {
      @if (narrow()) {
        <div class="scrim" aria-hidden="true" (click)="store.hide()"></div>
      }
      <aside
        id="agent-panel"
        class="dock"
        aria-labelledby="agent-panel-title"
        [class.narrow]="narrow()"
        [attr.role]="narrow() ? 'dialog' : null"
        [attr.aria-modal]="narrow() ? 'true' : null"
        [cdkTrapFocus]="narrow()"
        [style.width]="narrow() ? null : store.width() + 'px'"
      >
        @if (!narrow()) {
          <!-- poignée : tirer, ou flèches au clavier, pour régler la largeur du panneau -->
          <div
            class="splitter"
            role="separator"
            tabindex="0"
            aria-orientation="vertical"
            aria-label="Largeur du panneau de l’agent"
            aria-controls="agent-panel"
            [attr.aria-valuenow]="store.width()"
            [attr.aria-valuemin]="min"
            [attr.aria-valuemax]="max()"
            [attr.aria-valuetext]="store.width() + ' pixels'"
            (pointerdown)="startResize($event)"
            (keydown)="resizeByKey($event)"
          >
            <span class="grip" aria-hidden="true"></span>
          </div>
        }
        @defer (when store.visible()) {
          <sw-agent-panel />
        } @placeholder {
          <p class="loading" role="status">Ouverture de l’agent…</p>
        }
      </aside>
    }
  `,
  styles: `
    .dock {
      position: fixed;
      top: 0;
      right: 0;
      bottom: 0;
      z-index: 5;
      display: flex;
      flex-direction: column;
      background: var(--sw-sheet);
      border-left: 1px solid var(--sw-rule);
      box-shadow: -2px 0 8px rgb(0 0 0 / 6%);
    }
    .dock > sw-agent-panel {
      flex: 1;
      overflow-y: auto;
    }
    .dock.narrow {
      left: 0;
      width: auto;
      z-index: 20;
    }
    .scrim {
      position: fixed;
      inset: 0;
      z-index: 19;
      background: rgb(0 0 0 / 30%);
    }
    .splitter {
      position: absolute;
      top: 0;
      bottom: 0;
      left: -0.375rem;
      width: 0.75rem;
      cursor: col-resize;
      touch-action: none;
    }
    .grip {
      position: absolute;
      top: 50%;
      left: 0.3rem;
      width: 0.15rem;
      height: 2.5rem;
      margin-top: -1.25rem;
      background: var(--sw-rule);
      border-radius: 1px;
    }
    .splitter:focus-visible .grip,
    .splitter:hover .grip {
      background: var(--sw-pencil);
    }
    .loading {
      margin: 1rem;
      color: var(--sw-ink-soft);
    }
  `,
})
export class AgentDockComponent {
  protected readonly store = inject(AgentPanelStore);
  protected readonly min = AGENT_PANEL_MIN;
  private readonly viewport = signal(window.innerWidth);
  protected readonly narrow = computed(() => this.viewport() < AGENT_NARROW);
  protected readonly max = computed(() => Math.max(AGENT_PANEL_MIN, Math.round(this.viewport() * 0.6)));

  constructor() {
    const resize = (): void => this.viewport.set(window.innerWidth);
    window.addEventListener('resize', resize, { passive: true });
    inject(DestroyRef).onDestroy(() => {
      window.removeEventListener('resize', resize);
      document.documentElement.style.removeProperty('--sw-agent-space');
    });
    // le contenu garde sa place à gauche du panneau ; rien quand il passe par-dessus
    effect(() => {
      const space = this.store.visible() && !this.narrow() ? `${Math.min(this.store.width(), this.max())}px` : '0px';
      document.documentElement.style.setProperty('--sw-agent-space', space);
    });
  }

  protected startResize(event: PointerEvent): void {
    if (event.button !== 0) {
      return;
    }
    event.preventDefault();
    const handle = event.currentTarget as HTMLElement;
    handle.setPointerCapture?.(event.pointerId);
    const move = (e: PointerEvent): void => this.store.setWidth(Math.min(this.max(), window.innerWidth - e.clientX));
    const end = (): void => {
      handle.removeEventListener('pointermove', move);
      handle.removeEventListener('pointerup', end);
      handle.removeEventListener('pointercancel', end);
    };
    handle.addEventListener('pointermove', move);
    handle.addEventListener('pointerup', end);
    handle.addEventListener('pointercancel', end);
  }

  /** Flèche gauche élargit le panneau, flèche droite le réduit ; Origine et Fin aux bornes. */
  protected resizeByKey(event: KeyboardEvent): void {
    const current = this.store.width();
    const next =
      event.key === 'ArrowLeft'
        ? current + STEP
        : event.key === 'ArrowRight'
          ? current - STEP
          : event.key === 'Home'
            ? AGENT_PANEL_MIN
            : event.key === 'End'
              ? this.max()
              : null;
    if (next === null) {
      return;
    }
    event.preventDefault();
    this.store.setWidth(Math.min(this.max(), next));
  }
}
