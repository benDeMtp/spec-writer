import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { StatusMappingView } from '../../core/projects/status-mapping.api';
import { StatusMappingComponent } from './status-mapping.component';

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

const URL = '/api/projects/p1/status-mapping';

const NONE: StatusMappingView = {
  ready: [],
  inProgress: [],
  implemented: [],
  configured: false,
  known: [
    { name: 'À faire', category: 'new', seen: true },
    { name: 'En cours', category: 'indeterminate', seen: true },
    { name: 'En recette', category: 'indeterminate', seen: true },
    { name: 'Terminé', category: 'done', seen: true },
  ],
};

describe('StatusMappingComponent (033)', () => {
  let fixture: ComponentFixture<StatusMappingComponent>;
  let ctrl: HttpTestingController;
  let el: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    ctrl = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(StatusMappingComponent);
    fixture.componentRef.setInput('projectId', 'p1');
    el = fixture.nativeElement;
    fixture.detectChanges();
  });

  function target(group: string): HTMLSelectElement {
    return el.querySelector<HTMLSelectElement>(`select[name="${group}-target"]`)!;
  }

  function box(group: string, name: string): HTMLInputElement {
    return el.querySelector<HTMLInputElement>(`input[name="${group}"][value="${name}"]`)!;
  }

  function button(label: string): HTMLButtonElement {
    return Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;
  }

  async function choose(select: HTMLSelectElement, value: string): Promise<void> {
    select.value = value;
    select.dispatchEvent(new Event('change'));
    await settle(fixture);
  }

  it('sans réglage, la catégorie Jira décide ; trois statuts, avec leurs libellés', async () => {
    ctrl.expectOne(URL).flush(NONE);
    await settle(fixture);
    expect(Array.from(el.querySelectorAll('legend')).map((l) => l.textContent?.trim())).toEqual([
      'Prête à implémenter',
      'En cours',
      'Implémentée',
    ]);
    expect(target('implemented').value).toBe('');
    expect(el.textContent).toContain('la catégorie Jira décide');
    expect(button('Revenir aux catégories Jira')).toBeUndefined();
  });

  it('le statut visé passe en tête ; un statut associé ailleurs est indisponible', async () => {
    ctrl.expectOne(URL).flush(NONE);
    await settle(fixture);
    await choose(target('implemented'), 'En recette');
    box('implemented', 'Terminé').click();
    await settle(fixture);
    expect(box('inProgress', 'En recette').disabled).toBe(true);
    expect(box('inProgress', 'Terminé').disabled).toBe(true);
    expect(box('implemented', 'En recette').disabled).toBe(true);
    button('Enregistrer').click();
    const put = ctrl.expectOne({ method: 'PUT', url: URL });
    expect(put.request.body).toEqual({ ready: [], inProgress: [], implemented: ['En recette', 'Terminé'] });
    put.flush({ ...NONE, implemented: ['En recette', 'Terminé'], configured: true });
    await settle(fixture);
    expect(el.querySelector('[role=status]')?.textContent).toContain('Réglage enregistré');

    button('Revenir aux catégories Jira').click();
    ctrl.expectOne({ method: 'DELETE', url: URL }).flush(null);
    await settle(fixture);
    expect(target('implemented').value).toBe('');
  });

  it('le refus de l’API s’affiche dans la rubrique', async () => {
    ctrl.expectOne(URL).flush({
      ...NONE,
      ready: ['Ancien'],
      configured: true,
      known: [...NONE.known, { name: 'Ancien', category: null, seen: false }],
    });
    await settle(fixture);
    expect(target('ready').value).toBe('Ancien');
    button('Enregistrer').click();
    ctrl
      .expectOne({ method: 'PUT', url: URL })
      .flush({ code: 'VALIDATION_FAILED', userMessage: 'Refusé par l’API.' }, { status: 422, statusText: 'KO' });
    await settle(fixture);
    expect(el.querySelector('[role=alert]')?.textContent).toContain('Refusé par l’API.');
  });

  it('sans statut connu, attendre la synchronisation de Jira', async () => {
    ctrl.expectOne(URL).flush({ ...NONE, known: [] });
    await settle(fixture);
    expect(el.textContent).toContain('après la synchronisation de Jira');
    expect(button('Enregistrer')).toBeUndefined();
  });
});
