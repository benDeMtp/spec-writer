import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { FeatureChange, StoryFeatureView } from './story-feature.model';

/** Les refus d'une adresse s'affichent sous le champ, pas dans le bandeau. */
const SILENT = new HttpHeaders({ 'X-Sw-Silent': '1' });

/** Feature d'une story (029, contracts/rest-api.md). */
@Injectable({ providedIn: 'root' })
export class StoryFeatureApi {
  private readonly http = inject(HttpClient);

  get(sessionId: string): Promise<StoryFeatureView> {
    return firstValueFrom(
      this.http.get<StoryFeatureView>(`/api/sessions/${encodeURIComponent(sessionId)}/feature`, { headers: SILENT }),
    );
  }

  change(sessionId: string, change: FeatureChange): Promise<StoryFeatureView> {
    return firstValueFrom(
      this.http.put<StoryFeatureView>(`/api/sessions/${encodeURIComponent(sessionId)}/feature`, change, {
        headers: SILENT,
      }),
    );
  }
}
