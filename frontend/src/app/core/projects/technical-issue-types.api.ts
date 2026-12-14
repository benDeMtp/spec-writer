import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

/**
 * 030 (contracts/rest-api.md) : types de ticket Jira importés comme stories techniques ; `available` :
 * types de l'instance Jira, vide si Jira est injoignable ou non configuré.
 */
export interface TechnicalIssueTypesView {
  issueTypes: string[];
  available: string[];
}

@Injectable({ providedIn: 'root' })
export class TechnicalIssueTypesApi {
  private readonly http = inject(HttpClient);

  private url(projectId: string): string {
    return `/api/projects/${encodeURIComponent(projectId)}/technical-issue-types`;
  }

  get(projectId: string): Promise<TechnicalIssueTypesView> {
    return firstValueFrom(this.http.get<TechnicalIssueTypesView>(this.url(projectId)));
  }

  save(projectId: string, issueTypes: string[]): Promise<TechnicalIssueTypesView> {
    // le refus s'affiche dans la rubrique, pas dans le bandeau global
    const headers = new HttpHeaders({ 'X-Sw-Silent': '1' });
    return firstValueFrom(this.http.put<TechnicalIssueTypesView>(this.url(projectId), { issueTypes }, { headers }));
  }
}
