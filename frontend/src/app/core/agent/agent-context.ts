import { Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { ConversationsApi } from '../conversations/conversations.api';
import { ScreenLabel, ScreenRef, sameScreen } from '../conversations/conversations.model';
import { ProjectsStore } from '../projects/projects.store';

/**
 * Ce que montre l'écran courant (028, R2) : chaque page qui affiche une story, une version ou un
 * ticket le déclare, et l'efface en partant. Le libellé vient du serveur, qui relit l'objet : c'est
 * ce que le panneau de l'agent affiche avant l'envoi, et ce que la question emportera.
 */
@Injectable({ providedIn: 'root' })
export class AgentContext {
  private readonly api = inject(ConversationsApi);
  private readonly projects = inject(ProjectsStore);

  /** Référence déclarée par l'écran courant. */
  readonly ref = signal<ScreenRef | null>(null);
  /** Libellé relu pour cette référence ; nul tant qu'il n'est pas arrivé, ou introuvable. */
  readonly label = signal<ScreenLabel | null>(null);
  /** Contexte retiré par la personne pour l'écran courant (FR-008). */
  readonly withdrawn = signal(false);
  /** Vrai quand le panneau de l'agent est ouvert : le libellé n'est relu qu'alors. */
  readonly active = signal(false);

  /** Ce qui partira avec la prochaine question. */
  readonly screen = computed(() => {
    const ref = this.ref();
    const label = this.label();
    return ref && label && !this.withdrawn() ? { ref, label: label.label } : null;
  });

  constructor() {
    effect(() => {
      const ref = this.ref();
      const projectId = this.projects.currentId();
      if (this.active() && !untracked(this.label)) {
        untracked(() => void this.load(projectId, ref));
      }
    });
  }

  /** Appelé depuis l'effet d'une page : rien n'y est suivi, pour ne pas relancer cet effet. */
  declare(ref: ScreenRef): void {
    untracked(() => {
      if (sameScreen(this.ref(), ref)) {
        return;
      }
      this.withdrawn.set(false);
      this.label.set(null);
      this.ref.set(ref);
    });
  }

  /** N'efface que si l'écran qui part est encore celui déclaré. */
  clear(ref: ScreenRef): void {
    untracked(() => {
      if (sameScreen(this.ref(), ref)) {
        this.ref.set(null);
        this.label.set(null);
        this.withdrawn.set(false);
      }
    });
  }

  withdraw(): void {
    this.withdrawn.set(true);
  }

  restore(): void {
    this.withdrawn.set(false);
  }

  private async load(projectId: string | null, ref: ScreenRef | null): Promise<void> {
    if (!projectId || !ref) {
      return;
    }
    try {
      const label = await this.api.screenContext(projectId, ref);
      if (sameScreen(this.ref(), ref)) {
        this.label.set(label);
      }
    } catch {
      if (sameScreen(this.ref(), ref)) {
        this.label.set(null);
      }
    }
  }
}
