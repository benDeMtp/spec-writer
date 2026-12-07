import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { StoryFeatureView } from '../../core/story-feature/story-feature.model';
import { StoryFeatureComponent } from './story-feature.component';

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((r) => setTimeout(r, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

function view(over: Partial<StoryFeatureView>): StoryFeatureView {
  return {
    mode: 'AUTO',
    state: 'FOUND',
    reason: null,
    epic: { key: 'FEAT-12', summary: 'Réservation de salles', url: 'https://jira/browse/FEAT-12' },
    page: {
      id: '42',
      title: 'Feature — Réservation',
      url: 'https://wiki/pages/viewpage.action?pageId=42',
      version: 7,
      updatedAt: '2026-11-28T10:00:00Z',
      verified: true,
    },
    candidates: [],
    level: 'REFERENCE',
    checkedAt: '2026-12-02T09:00:00Z',
    refreshing: false,
    ...over,
  };
}

describe('StoryFeatureComponent (029)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<StoryFeatureComponent>;
  let el: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    ctrl = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(StoryFeatureComponent);
    fixture.componentRef.setInput('sessionId', 's1');
    el = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => ctrl.verify());

  function button(label: string): HTMLButtonElement {
    return Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;
  }

  it('feature trouvée : la page, l’Epic, la version et la fiabilité', async () => {
    ctrl.expectOne('/api/sessions/s1/feature').flush(view({}));
    await settle(fixture);
    const text = el.querySelector('[aria-label="Feature de la story"]')!.textContent!;
    expect(text).toContain('Feature — Réservation');
    expect(text).toContain('FEAT-12');
    expect(text).toContain('fiabilité : référence');
    expect(el.querySelector('a')?.getAttribute('href')).toBe('https://wiki/pages/viewpage.action?pageId=42');
  });

  it('pas d’Epic : la raison et « Choisir une page », qui accepte une adresse', async () => {
    ctrl.expectOne('/api/sessions/s1/feature').flush(view({ state: 'NONE', reason: 'NO_EPIC', page: null, epic: null }));
    await settle(fixture);
    expect(el.textContent).toContain('Le ticket n’est rattaché à aucun Epic.');
    button('Choisir une page').click();
    await settle(fixture);
    const input = el.querySelector<HTMLInputElement>('#feature-address')!;
    input.value = 'https://wiki/display/FEAT/Reservation';
    input.dispatchEvent(new Event('input'));
    await settle(fixture);
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const put = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/feature' });
    expect(put.request.body).toEqual({ mode: 'CHOSEN', address: 'https://wiki/display/FEAT/Reservation' });
    put.flush(view({ mode: 'CHOSEN', state: 'CHOSEN' }));
    await settle(fixture);
    expect(el.textContent).toContain('choisie');
    expect(button('Revenir à l’automatique')).toBeTruthy();
  });

  it('adresse refusée : le texte du serveur sous le champ', async () => {
    ctrl.expectOne('/api/sessions/s1/feature').flush(view({ state: 'NONE', reason: 'NO_PAGE', page: null }));
    await settle(fixture);
    button('Choisir une page').click();
    await settle(fixture);
    const input = el.querySelector<HTMLInputElement>('#feature-address')!;
    input.value = 'https://ailleurs/x';
    input.dispatchEvent(new Event('input'));
    await settle(fixture);
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/feature' }).flush(
      { code: 'VALIDATION_FAILED', userMessage: 'Cette page n’est pas sur le serveur Confluence déclaré.', action: 'EDIT_INPUT' },
      { status: 422, statusText: 'Unprocessable' },
    );
    await settle(fixture);
    expect(el.querySelector('#feature-error')?.textContent).toContain('pas sur le serveur');
    expect(el.querySelector('#feature-address')?.getAttribute('aria-describedby')).toBe('feature-error');
  });

  it('plusieurs pages : un clic en choisit une ; écarter', async () => {
    ctrl.expectOne('/api/sessions/s1/feature').flush(
      view({
        state: 'AMBIGUOUS',
        page: null,
        candidates: [
          { id: '1', title: 'Une', url: null },
          { id: '2', title: 'Deux', url: null },
        ],
      }),
    );
    await settle(fixture);
    expect(el.textContent).toContain('plusieurs pages possibles');
    button('Deux').click();
    const put = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/feature' });
    expect(put.request.body).toEqual({ mode: 'CHOSEN', pageId: '2' });
    put.flush(view({ mode: 'CHOSEN', state: 'CHOSEN' }));
    await settle(fixture);
    button('Écarter').click();
    const ex = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/feature' });
    expect(ex.request.body).toEqual({ mode: 'EXCLUDED' });
    ex.flush(view({ mode: 'EXCLUDED', state: 'EXCLUDED', page: null }));
    await settle(fixture);
    expect(el.textContent).toContain('Feature écartée');
  });

  it('page non vérifiée : signalée', async () => {
    ctrl.expectOne('/api/sessions/s1/feature').flush(
      view({ page: { ...view({}).page!, verified: false } }),
    );
    await settle(fixture);
    expect(el.textContent).toContain('non vérifiée');
  });
});
