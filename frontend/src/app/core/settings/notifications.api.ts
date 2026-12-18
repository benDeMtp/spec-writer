import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

/**
 * Notifications du navigateur : sources mises à jour (017, FR-016), désactivées par défaut ; tickets
 * en travail modifiés dans Jira (035), activées par défaut.
 */
export interface NotificationSettings {
  sourceUpdates: boolean;
  ticketChanges: boolean;
}

export type NotificationKind = keyof NotificationSettings;

@Injectable({ providedIn: 'root' })
export class NotificationsApi {
  private readonly http = inject(HttpClient);

  get(): Promise<NotificationSettings> {
    return firstValueFrom(this.http.get<NotificationSettings>('/api/settings/notifications'));
  }

  /** Un réglage absent reste inchangé (035). */
  save(settings: Partial<NotificationSettings>): Promise<NotificationSettings> {
    return firstValueFrom(this.http.put<NotificationSettings>('/api/settings/notifications', settings));
  }
}
