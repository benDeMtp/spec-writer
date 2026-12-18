import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { KnownStatus } from './task-workflow.api';

/** Statuts de la story dans Jira (033, contracts/api.md) : le premier de chaque liste est visé. */
export interface StatusMappingView {
  ready: string[];
  inProgress: string[];
  implemented: string[];
  configured: boolean;
  known: KnownStatus[];
}

export type StatusMappingInput = Pick<StatusMappingView, 'ready' | 'inProgress' | 'implemented'>;

@Injectable({ providedIn: 'root' })
export class StatusMappingApi {
  private readonly http = inject(HttpClient);

  private url(projectId: string): string {
    return `/api/projects/${encodeURIComponent(projectId)}/status-mapping`;
  }

  get(projectId: string): Promise<StatusMappingView> {
    return firstValueFrom(this.http.get<StatusMappingView>(this.url(projectId)));
  }

  save(projectId: string, mapping: StatusMappingInput): Promise<StatusMappingView> {
    // le refus s'affiche dans la rubrique, pas dans le bandeau global
    const headers = new HttpHeaders({ 'X-Sw-Silent': '1' });
    return firstValueFrom(this.http.put<StatusMappingView>(this.url(projectId), mapping, { headers }));
  }

  remove(projectId: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>(this.url(projectId)));
  }
}
