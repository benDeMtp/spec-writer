import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ExplorationSettings } from '../../core/settings/exploration.api';
import { ExplorationCardComponent, effectiveLabel } from './exploration-card.component';

const flat = (t: string | null | undefined): string => (t ?? '').replace(/\s+/g, ' ').trim();

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

const SETTINGS: ExplorationSettings = {
  chosen: null,
  effective: null,
  fallback: 'NOT_SET',
  fingerprint: 'f',
  models: [
    {
      id: 'claude-haiku-5.5',
      name: 'Claude Haiku 5.5',
      verdict: 'QUALIFIED',
      origin: 'SHIPPED',
      recall: 0.97,
      date: '2026-11-28T10:00:00Z',
      requests: 10,
    },
    {
      id: 'kimi-k3',
      name: 'Kimi K3',
      verdict: 'NONE',
      origin: null,
      recall: null,
      date: null,
      requests: 12,
    },
  ],
};

describe('ExplorationCardComponent (025)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<ExplorationCardComponent>;
  let el: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ExplorationCardComponent);
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/settings/exploration').flush(SETTINGS);
    await settle(fixture);
  });

  function open(index: number): HTMLElement[] {
    (el.querySelectorAll('mat-select .mat-mdc-select-trigger')[index] as HTMLElement).click();
    fixture.detectChanges();
    return Array.from(document.querySelectorAll<HTMLElement>('mat-option'));
  }

  it('ne laisse choisir que les modèles qualifiés, et dit quel modèle lit les documents', () => {
    expect(el.textContent).toContain('Le modèle de la génération lit les documents trop longs.');
    expect(el.querySelector('mat-label')?.textContent).toContain('Modèle d’exploration');
    expect(flat(el.querySelector('mat-select')?.textContent)).toBe('Modèle de la génération');
    const options = open(0);
    expect(options.map((o) => flat(o.textContent))).toEqual([
      'Modèle de la génération',
      expect.stringContaining('Claude Haiku 5.5 qualifié (rappel 97'),
      'Kimi K3 non qualifié',
    ]);
    expect(options.map((o) => o.getAttribute('aria-disabled'))).toEqual(['false', 'false', 'true']);
  });

  it('choisit un modèle qualifié', async () => {
    open(0)[1].click();
    const req = ctrl.expectOne('/api/settings/exploration/model');
    expect(req.request.body).toEqual({ model: 'claude-haiku-5.5' });
    req.flush({
      ...SETTINGS,
      chosen: 'claude-haiku-5.5',
      effective: 'claude-haiku-5.5',
      fallback: null,
    });
    await settle(fixture);
    expect(el.textContent).toContain('Les documents trop longs sont lus par claude-haiku-5.5.');
    expect(flat(el.querySelector('mat-select')?.textContent)).toBe('Claude Haiku 5.5');
  });

  it('annonce le coût et attend la confirmation avant de qualifier', async () => {
    const button = () =>
      Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Qualifier'))!;
    expect(button().disabled).toBe(true);
    const candidates = open(1);
    expect(candidates.map((o) => flat(o.textContent))).toEqual(['Kimi K3 non qualifié']);
    candidates[0].click();
    await settle(fixture);
    button().click();
    fixture.detectChanges();
    expect(el.textContent).toContain('environ 12 requêtes');
    ctrl.expectNone('/api/settings/exploration/qualifications');
    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.includes('Lancer'))!
      .click();
    const req = ctrl.expectOne('/api/settings/exploration/qualifications');
    expect(req.request.body).toEqual({ model: 'kimi-k3', confirmed: true });
    req.flush({
      model: 'kimi-k3',
      requests: 12,
      done: 0,
      state: 'RUNNING',
      result: null,
      reason: null,
    });
    await settle(fixture);
    expect(el.querySelector('progress')).not.toBeNull();
    expect(el.querySelector('[role="status"]')?.textContent).toContain(
      'Qualification de Kimi K3 en cours',
    );
  });

  it('explique un repli', () => {
    expect(effectiveLabel({ ...SETTINGS, chosen: 'kimi-k3', fallback: 'UNAVAILABLE' })).toContain(
      'n’est plus disponible pour votre compte',
    );
  });
});
