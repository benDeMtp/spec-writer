import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { CurrentSprintView } from './sprint.model';

/** 031 : sprint en cours du projet, lu dans l'état local (aucun appel à Jira). */
@Injectable({ providedIn: 'root' })
export class SprintApi {
  private readonly http = inject(HttpClient);

  current(projectId: string): Promise<CurrentSprintView> {
    // une rubrique de l'accueil : son échec ne remplit pas le bandeau global
    const headers = new HttpHeaders({ 'X-Sw-Silent': '1' });
    return firstValueFrom(
      this.http.get<CurrentSprintView>(`/api/projects/${encodeURIComponent(projectId)}/sprint`, { headers }),
    );
  }
}
