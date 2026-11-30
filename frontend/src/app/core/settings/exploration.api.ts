import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

/** État d'un modèle disponible pour l'exploration des documents (025, contracts/rest-api.md). */
export interface ExplorationModelState {
  id: string;
  name: string;
  verdict: 'QUALIFIED' | 'NOT_RELIABLE' | 'STALE' | 'NONE';
  origin: 'SHIPPED' | 'LOCAL' | null;
  recall: number | null;
  date: string | null;
  /** Requêtes d'une qualification locale. */
  requests: number;
}

export interface ExplorationSettings {
  chosen: string | null;
  effective: string | null;
  fallback: 'NOT_SET' | 'UNAVAILABLE' | 'NOT_QUALIFIED' | null;
  fingerprint: string;
  models: ExplorationModelState[];
}

export interface QualificationProgress {
  model: string;
  requests: number;
  done: number;
  state: 'RUNNING' | 'DONE' | 'FAILED';
  result: {
    verdict: 'QUALIFIED' | 'NOT_RELIABLE' | 'STALE';
    recall: number;
    fidelity: number;
    anchors: number;
    inventions: number;
    missed: string[];
  } | null;
  reason: string | null;
}

@Injectable({ providedIn: 'root' })
export class ExplorationApi {
  private readonly http = inject(HttpClient);

  get(): Promise<ExplorationSettings> {
    return firstValueFrom(this.http.get<ExplorationSettings>('/api/settings/exploration'));
  }

  choose(model: string | null): Promise<ExplorationSettings> {
    return firstValueFrom(this.http.put<ExplorationSettings>('/api/settings/exploration/model', { model }));
  }

  qualify(model: string): Promise<QualificationProgress> {
    return firstValueFrom(
      this.http.post<QualificationProgress>('/api/settings/exploration/qualifications', { model, confirmed: true }),
    );
  }

  async current(): Promise<QualificationProgress | null> {
    return firstValueFrom(
      this.http.get<QualificationProgress | null>('/api/settings/exploration/qualifications/current'),
    );
  }
}
