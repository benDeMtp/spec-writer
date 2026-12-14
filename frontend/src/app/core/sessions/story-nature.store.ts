import { Injectable, signal } from '@angular/core';
import { StoryNature } from './sessions.model';

/**
 * 030 : dernière nature dite pour une story, quel que soit l'écran qui l'a changée (menu de
 * l'en-tête, panneau de discussion) ; les écrans de la story la suivent sans recharger.
 */
@Injectable({ providedIn: 'root' })
export class StoryNatureStore {
  readonly changed = signal<{ sessionId: string; nature: StoryNature } | null>(null);

  announce(sessionId: string, nature: StoryNature): void {
    this.changed.set({ sessionId, nature });
  }
}
