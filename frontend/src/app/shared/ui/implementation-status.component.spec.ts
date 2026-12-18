import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { ConfirmData } from './confirm-dialog.component';
import { ImplementationStatusComponent } from './implementation-status.component';
import { Implementation } from '../../core/sessions/sessions.model';

const DRAFT: Implementation = { status: 'DRAFT', implementedAt: null, evolvedFromSessionId: null };
const IMPLEMENTED: Implementation = {
  status: 'IMPLEMENTED',
  implementedAt: '2026-11-02T10:00:00Z',
  evolvedFromSessionId: null,
};

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

describe('ImplementationStatusComponent (032)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<ImplementationStatusComponent>;
  let el: HTMLElement;
  let confirmAnswer: boolean;
  let confirmations: ConfirmData[];
  let changed: Implementation[];
  let announced: string[];
  let ticketsAsked: number;

  beforeEach(() => {
    confirmAnswer = true;
    confirmations = [];
    changed = [];
    announced = [];
    ticketsAsked = 0;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        {
          provide: MatDialog,
          useValue: {
            open: (_: unknown, config: { data: ConfirmData }) => {
              confirmations.push(config.data);
              return { afterClosed: () => of(confirmAnswer) };
            },
          },
        },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => el?.remove());

  async function render(implementation: Implementation, followsTasks = false, written = true): Promise<void> {
    fixture = TestBed.createComponent(ImplementationStatusComponent);
    fixture.componentRef.setInput('sessionId', 's1');
    fixture.componentRef.setInput('name', 'Paiement en ligne');
    fixture.componentRef.setInput('implementation', implementation);
    fixture.componentRef.setInput('followsTasks', followsTasks);
    fixture.componentRef.setInput('written', written);
    fixture.componentInstance.createTicket.subscribe(() => ticketsAsked++);
    fixture.componentInstance.changed.subscribe((i) => {
      changed.push(i);
      fixture.componentRef.setInput('implementation', i);
    });
    fixture.componentInstance.announce.subscribe((t) => announced.push(t));
    el = fixture.nativeElement;
    document.body.appendChild(el);
    await settle(fixture);
  }

  function options(): HTMLElement[] {
    return Array.from(document.querySelectorAll<HTMLElement>('mat-option'));
  }

  function shown(): string {
    return el.querySelector('.mat-mdc-select-value')?.textContent?.trim() ?? '';
  }

  async function choose(label: string): Promise<void> {
    (el.querySelector('.mat-mdc-select-trigger') as HTMLElement).click();
    await settle(fixture);
    options()
      .find((o) => o.textContent?.includes(label))!
      .click();
    await settle(fixture);
  }

  it('étiquette et quatre statuts, dans l’ordre', async () => {
    await render(DRAFT);
    expect(el.querySelector('mat-label')?.textContent).toContain("Statut d'implémentation");
    (el.querySelector('.mat-mdc-select-trigger') as HTMLElement).click();
    await settle(fixture);
    expect(options().map((o) => o.textContent?.trim())).toEqual([
      'Brouillon',
      'Prête à implémenter',
      'En cours',
      'Implémentée',
    ]);
    expect(shown()).toBe('Brouillon');
  });

  it('tâches suivies : « En cours » et « Implémentée » indisponibles, avec l’explication', async () => {
    await render(DRAFT, true);
    expect(el.querySelector('.hint')?.textContent).toContain('suivent l’avancement des tâches');
    (el.querySelector('.mat-mdc-select-trigger') as HTMLElement).click();
    await settle(fixture);
    const disabled = options()
      .filter((o) => o.getAttribute('aria-disabled') === 'true')
      .map((o) => o.textContent?.trim());
    expect(disabled).toEqual(['En cours', 'Implémentée']);
  });

  it('changement simple : enregistré sans confirmation, puis annoncé', async () => {
    await render(DRAFT);
    await choose('Implémentée');
    expect(confirmations).toHaveLength(0);
    const req = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/status' });
    expect(req.request.body).toEqual({ status: 'IMPLEMENTED', confirmUnlock: false });
    req.flush(IMPLEMENTED);
    await settle(fixture);
    expect(changed).toEqual([IMPLEMENTED]);
    expect(announced).toEqual(['Statut : Implémentée.']);
    expect(shown()).toBe('Implémentée');
  });

  it('quitter « implémentée » : confirmation qui rappelle la date, puis déverrouillage', async () => {
    await render(IMPLEMENTED);
    await choose('Prête');
    expect(confirmations[0].title).toBe('Rétablir un statut antérieur ?');
    expect(confirmations[0].message).toContain('« Paiement en ligne » a été implémentée le 2 novembre 2026');
    expect(confirmations[0].confirm).toBe('Rétablir');
    const req = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/status' });
    expect(req.request.body).toEqual({ status: 'READY', confirmUnlock: true });
    req.flush({ ...DRAFT, status: 'READY' });
    await settle(fixture);
    expect(announced).toEqual(['Statut : Prête à implémenter.']);
  });

  it('confirmation refusée : aucun appel, la valeur enregistrée revient', async () => {
    confirmAnswer = false;
    await render(IMPLEMENTED);
    await choose('Brouillon');
    expect(confirmations).toHaveLength(1);
    ctrl.expectNone({ method: 'PUT', url: '/api/sessions/s1/status' });
    expect(changed).toHaveLength(0);
    expect(shown()).toBe('Implémentée');
  });

  it('erreur d’enregistrement : la valeur enregistrée revient, rien n’est annoncé', async () => {
    await render(DRAFT, false);
    await choose('En cours');
    ctrl
      .expectOne({ method: 'PUT', url: '/api/sessions/s1/status' })
      .flush({ code: 'STATUS_FOLLOWS_TASKS' }, { status: 409, statusText: 'Conflict' });
    await settle(fixture);
    expect(changed).toHaveLength(0);
    expect(announced).toHaveLength(0);
    expect(shown()).toBe('Brouillon');
  });

  describe('statuts reliés à Jira (033)', () => {
    const LINKED: Implementation = {
      status: 'IN_PROGRESS',
      implementedAt: null,
      evolvedFromSessionId: null,
      tracker: {
        issueKey: 'AGD-42',
        status: 'En revue',
        category: 'indeterminate',
        readAt: '2026-12-18T10:00:00Z',
        stale: false,
      },
      trackerLinked: true,
    };

    async function open(): Promise<void> {
      (el.querySelector('.mat-mdc-select-trigger') as HTMLElement).click();
      await settle(fixture);
    }

    it('story liée : le statut Jira est affiché, Brouillon n’est pas proposé', async () => {
      await render(LINKED);
      expect(el.querySelector('.tracker')?.textContent?.trim()).toBe('Jira : En revue');
      await open();
      expect(options().map((o) => o.textContent?.trim())).toEqual([
        'Prête à implémenter',
        'En cours',
        'Implémentée',
      ]);
    });

    it('relecture échouée : la date du dernier statut connu est dite en texte', async () => {
      await render({ ...LINKED, tracker: { ...LINKED.tracker!, stale: true } });
      const text = el.querySelector('.tracker')?.textContent ?? '';
      expect(text).toContain('Jira : En revue');
      expect(text).toContain('lu le 18 décembre 2026');
      expect(text).toContain('Jira n’a pas pu être relu');
    });

    it('changement : sélecteur désactivé pendant la transition, annoncée', async () => {
      await render(LINKED);
      await choose('Implémentée');
      expect(announced).toEqual(['Mise à jour dans Jira…']);
      expect(el.querySelector('mat-select')?.getAttribute('aria-disabled')).toBe('true');
      ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/status' }).flush({
        ...LINKED,
        status: 'IMPLEMENTED',
        tracker: { ...LINKED.tracker!, status: 'Terminé', category: 'done' },
      });
      await settle(fixture);
      expect(announced).toEqual(['Mise à jour dans Jira…', 'Statut : Implémentée.']);
      expect(el.querySelector('mat-select')?.getAttribute('aria-disabled')).toBe('false');
      expect(el.querySelector('.tracker')?.textContent?.trim()).toBe('Jira : Terminé');
    });

    it('story liée dont le statut Jira n’a pas encore été lu : pas de Brouillon ni de création', async () => {
      await render({ ...DRAFT, status: 'READY', tracker: null, trackerLinked: true, linked: true });
      expect(el.querySelector('.tracker')?.textContent?.trim()).toBe('Jira : statut pas encore lu');
      await open();
      expect(options().map((o) => o.textContent?.trim())).toEqual([
        'Prête à implémenter',
        'En cours',
        'Implémentée',
      ]);
    });

    it('story non liée d’un projet relié : Brouillon, ou créer le ticket', async () => {
      await render({ ...DRAFT, tracker: null, trackerLinked: true });
      await open();
      expect(options().map((o) => o.textContent?.trim())).toEqual([
        'Brouillon',
        'Prête à implémenter : créer le ticket Jira',
      ]);
      options()[1].click();
      await settle(fixture);
      ctrl.expectNone({ method: 'PUT', url: '/api/sessions/s1/status' });
      expect(ticketsAsked).toBe(1);
      expect(shown()).toBe('Brouillon');
    });

    it('sans version, créer le ticket est indisponible, avec l’explication', async () => {
      await render({ ...DRAFT, tracker: null, trackerLinked: true }, false, false);
      expect(el.querySelector('.hint')?.textContent).toContain(
        'Rédigez d’abord une version, ou importez un ticket',
      );
      await open();
      expect(options()[1].getAttribute('aria-disabled')).toBe('true');
    });
  });
});
