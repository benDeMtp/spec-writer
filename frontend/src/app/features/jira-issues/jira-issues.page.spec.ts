import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { IssuePage } from '../../core/jira/jira.model';
import { Project } from '../../core/projects/projects.model';
import { ProjectsStore } from '../../core/projects/projects.store';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { JiraIssuesPage } from './jira-issues.page';

function issues(startAt: number, count: number, total: number, lastSync: IssuePage['lastSync'] = null): IssuePage {
  return {
    jiraProjectKey: 'FACT',
    lastSync,
    startAt,
    total,
    issues: Array.from({ length: count }, (_, i) => ({
      key: `FACT-${total - startAt - i}`,
      title: `Ticket ${total - startAt - i}`,
      status: 'En cours',
      statusCategory: 'indeterminate',
      updatedAt: '2026-10-30T10:00:00Z',
      sync: startAt === 0 && i === 0 ? ('CONFLICT' as const) : ('UNLINKED' as const),
      sessionId: startAt === 0 && i === 0 ? 'session-1' : null,
      parentKey: null,
      subtasks: [],
    })),
  };
}

/** Ticket de la vue (022) : une story, ses sous-tâches, ou une sous-tâche orpheline. */
function ticket(key: string, extra: Partial<IssuePage['issues'][number]> = {}): IssuePage['issues'][number] {
  return {
    key,
    title: `Titre ${key}`,
    status: 'À faire',
    statusCategory: 'new',
    updatedAt: '2026-11-25T09:00:00Z',
    sync: 'UNLINKED',
    sessionId: null,
    parentKey: null,
    subtasks: [],
    ...extra,
  };
}

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, 0));
  await fixture.whenStable();
  fixture.detectChanges();
}

describe('JiraIssuesPage', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<JiraIssuesPage>;
  let el: HTMLElement;

  let consent: boolean;

  beforeEach(() => {
    consent = true;
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ConsentGate, useValue: { ensure: async () => consent } },
      ],
    });
    TestBed.inject(ProjectsStore).current.set({ id: 'p1', effectiveJiraProjectKey: 'FACT' } as Project);
    ctrl = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(JiraIssuesPage);
    el = fixture.nativeElement;
  });

  function button(text: string): HTMLButtonElement {
    return Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes(text))!;
  }

  function expectPage(startAt: number, sort = 'updated', dir = 'desc') {
    const req = ctrl.expectOne((r) => r.url === '/api/projects/p1/jira-issues');
    expect(req.request.params.get('startAt')).toBe(String(startAt));
    expect(req.request.params.get('sort')).toBe(sort);
    expect(req.request.params.get('dir')).toBe(dir);
    expect(req.request.params.get('size')).toBe('50');
    expect(req.request.headers.has('X-Sw-Silent')).toBe(true);
    return req;
  }

  function header(label: string): HTMLTableCellElement {
    return Array.from(el.querySelectorAll('th')).find((th) => th.textContent?.includes(label))!;
  }

  it('colonnes, pages de 50, session liée ou import, état de synchro', async () => {
    fixture.detectChanges();
    expectPage(0).flush(issues(0, 50, 120));
    await settle(fixture);
    expect(Array.from(el.querySelectorAll('thead th')).map((th) => th.textContent?.replace(/[▲▼]/g, '').trim())).toEqual([
      'Ticket',
      'Titre',
      'Modifié le',
      'Statut',
      'Synchro',
      'Spécification',
    ]);
    expect(el.querySelectorAll('tbody tr')).toHaveLength(50);
    expect(el.querySelector('sw-pager .position')?.textContent?.trim()).toBe('1 à 50 sur 120');
    const first = el.querySelector('tbody tr')!;
    expect(first.querySelector('a')?.getAttribute('href')).toBe('/jira/FACT-120');
    expect(first.textContent).toContain('Ouvrir la story');
    expect(first.textContent).toContain('Conflit');
    expect(first.textContent).toContain('En cours');
    expect(el.querySelectorAll('tbody tr')[1].textContent).toContain('Non liée');
    expect(el.querySelectorAll('tbody tr')[1].textContent).toContain('Traiter');
    expect(el.querySelectorAll('tbody tr')[1].textContent).toContain('Voir le ticket');
    expect(el.querySelectorAll('tbody tr')[1].textContent).not.toContain('Voir et importer');
    expect(button('précédente').disabled).toBe(true);

    button('suivante').click();
    await settle(fixture);
    expectPage(50).flush(issues(50, 50, 120));
    await settle(fixture);
    expect(el.querySelector('sw-pager .position')?.textContent?.trim()).toBe('51 à 100 sur 120');
  });

  it('026 : une story liée pas encore rédigée est dite telle, sans état de synchro', async () => {
    fixture.detectChanges();
    const page = issues(0, 2, 2);
    page.issues[0] = { ...page.issues[0], sync: 'IN_SYNC', sessionId: 's9', written: false };
    expectPage(0).flush(page);
    await settle(fixture);
    const first = el.querySelector('tbody tr')!;
    expect(first.textContent).toContain('Pas encore rédigée');
    expect(first.textContent).not.toContain('À jour');
    expect(first.textContent).toContain('Ouvrir la story');
  });

  it('tri par en-tête : URL, retour à la page 1, aria-sort et annonce', async () => {
    fixture.detectChanges();
    expectPage(0).flush(issues(0, 50, 120));
    await settle(fixture);
    expect(header('Modifié le').getAttribute('aria-sort')).toBe('descending');
    expect(header('Statut').hasAttribute('aria-sort')).toBe(false);

    button('suivante').click();
    await settle(fixture);
    expectPage(50).flush(issues(50, 50, 120));
    await settle(fixture);

    header('Synchro').querySelector('button')!.click();
    await settle(fixture);
    expectPage(0, 'sync', 'asc').flush(issues(0, 50, 120));
    await settle(fixture);
    const router = TestBed.inject(Router);
    expect(router.url).toBe('/?tri=sync&ordre=asc');
    expect(header('Synchro').getAttribute('aria-sort')).toBe('ascending');
    expect(header('Modifié le').hasAttribute('aria-sort')).toBe(false);
    expect(el.querySelector('[aria-live="polite"]')?.textContent).toContain('Tickets triés par synchro, ordre croissant.');

    header('Synchro').querySelector('button')!.click();
    await settle(fixture);
    expectPage(0, 'sync', 'desc').flush(issues(0, 50, 120));
    await settle(fixture);
    expect(header('Synchro').getAttribute('aria-sort')).toBe('descending');
  });

  it('le tri de l’URL est repris à l’ouverture', async () => {
    await TestBed.inject(Router).navigateByUrl('/?tri=status&ordre=asc&page=2');
    fixture.detectChanges();
    expectPage(50, 'status', 'asc').flush(issues(50, 50, 120));
    await settle(fixture);
    expect(header('Statut').getAttribute('aria-sort')).toBe('ascending');
  });

  it('dernière synchronisation de Jira, ou invitation à synchroniser, puis resynchronisation', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      fixture.detectChanges();
      expectPage(0).flush(issues(0, 1, 1));
      await settle(fixture);
      expect(el.textContent).toContain("Jira n'a pas encore été synchronisé");

      button('Resynchroniser Jira').click();
      const start = ctrl.expectOne('/api/projects/p1/indexations');
      expect(start.request.body).toEqual({ mode: 'INCREMENTAL', sources: ['JIRA'] });
      start.flush({ status: 'RUNNING' });
      await vi.advanceTimersByTimeAsync(1000);
      ctrl.expectOne('/api/projects/p1/indexations/current').flush({ status: 'SUCCEEDED' });
      await vi.advanceTimersByTimeAsync(0);
      expectPage(0).flush(
        issues(0, 1, 1, { at: '2026-11-19T09:30:00Z', outcome: 'CHANGED', change: { added: 1, modified: 0, removed: 0 }, errorCode: null }),
      );
      await settle(fixture);
      expect(el.textContent).toContain('Dernière synchronisation de Jira : 19');
    } finally {
      vi.useRealTimers();
    }
  });

  it('erreur de lecture : la page affichée reste en place avec un message, puis Réessayer', async () => {
    fixture.detectChanges();
    expectPage(0).flush(issues(0, 50, 120));
    await settle(fixture);
    button('suivante').click();
    await settle(fixture);
    expectPage(50).flush({ code: 'INTERNAL_ERROR', userMessage: 'Erreur.', action: 'RETRY' }, { status: 500, statusText: 'KO' });
    await settle(fixture);
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Erreur. La page affichée est conservée.');
    expect(el.querySelector('sw-pager .position')?.textContent?.trim()).toBe('1 à 50 sur 120');
    button('Réessayer').click();
    expectPage(50).flush(issues(50, 50, 120));
    await settle(fixture);
    expect(el.querySelector('[role="alert"]')).toBeNull();
  });

  function settings(jira: object | null): void {
    ctrl.expectOne('/api/settings').flush({ copilot: {}, jira });
  }

  it('clé du projet, puis clé par défaut de l’application signalée', async () => {
    TestBed.inject(ProjectsStore).current.set({ id: 'p1', name: 'Aurora', jiraProjectKey: 'FACT', effectiveJiraProjectKey: 'FACT' } as Project);
    fixture.detectChanges();
    settings({ enabled: true });
    expectPage(0).flush(issues(0, 1, 1));
    await settle(fixture);
    expect(el.querySelector('.lead')?.textContent).toContain('Projet Jira FACT, lu dans');

    // même projet Jira : la liste n'est pas relue
    TestBed.inject(ProjectsStore).current.set({ id: 'p2', name: 'Recette', jiraProjectKey: null, effectiveJiraProjectKey: 'FACT' } as Project);
    await settle(fixture);
    expect(el.querySelector('.lead')?.textContent).toContain("Projet Jira FACT (clé par défaut de l'application)");
  });

  it('sans clé, Jira configuré : renvoi vers les réglages du projet, sans appel', async () => {
    TestBed.inject(ProjectsStore).current.set({ id: 'p1', name: 'Recette', effectiveJiraProjectKey: null } as Project);
    fixture.detectChanges();
    settings({ enabled: true });
    await settle(fixture);
    expect(el.textContent).toContain("Aucun projet Jira n'est associé à Recette.");
    const link = Array.from(el.querySelectorAll('a')).find((a) => a.textContent?.includes('Renseigner la clé Jira du projet'));
    expect(link?.getAttribute('href')).toBe('/projet/reglages#jira');
    ctrl.expectNone((r) => r.url.includes('jira-issues'));
  });

  it('Jira non configuré : renvoi vers la configuration', async () => {
    TestBed.inject(ProjectsStore).current.set({ id: 'p1', name: 'Recette', effectiveJiraProjectKey: null } as Project);
    fixture.detectChanges();
    settings(null);
    await settle(fixture);
    expect(el.textContent).toContain("Jira n'est pas configuré.");
    expect(Array.from(el.querySelectorAll('a')).find((a) => a.textContent?.includes('Ouvrir la configuration'))?.getAttribute('href')).toBe(
      '/configuration',
    );
  });

  it('022 : sous-tâches repliées sous leur parent, dépliables, orpheline signalée', async () => {
    await settle(fixture);
    expectPage(0).flush({
      jiraProjectKey: 'FACT',
      lastSync: null,
      startAt: 0,
      total: 3,
      issues: [
        ticket('S-1', { subtasks: [ticket('S-2'), ticket('S-3'), ticket('S-10')] }),
        ticket('A-1'),
        ticket('O-5', { parentKey: 'P-9' }),
      ],
    });
    await settle(fixture);

    const toggle = el.querySelector<HTMLButtonElement>('button[aria-expanded]')!;
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(toggle.getAttribute('aria-label')).toBe('Afficher les 3 sous-tâches de S-1');
    expect(toggle.textContent).toContain('3');
    expect(el.querySelectorAll('button[aria-expanded]')).toHaveLength(1);
    expect(el.querySelectorAll('tr.subtask')).toHaveLength(0);
    expect(el.querySelector('a[href="/jira/S-2"]')).toBeNull();
    // replié, aucune ligne à désigner (axe aria-valid-attr-value)
    expect(toggle.hasAttribute('aria-controls')).toBe(false);

    toggle.click();
    await settle(fixture);
    const rows = Array.from(el.querySelectorAll<HTMLTableRowElement>('tr.subtask'));
    expect(rows.map((r) => r.querySelector('a')?.getAttribute('href'))).toEqual(['/jira/S-2', '/jira/S-3', '/jira/S-10']);
    expect(rows[0].textContent).toContain('Sous-tâche de S-1');
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(toggle.getAttribute('aria-label')).toBe('Masquer les 3 sous-tâches de S-1');
    expect(rows.every((r) => toggle.getAttribute('aria-controls')!.split(' ').includes(r.id))).toBe(true);

    toggle.click();
    await settle(fixture);
    expect(el.querySelectorAll('tr.subtask')).toHaveLength(0);

    const orphan = Array.from(el.querySelectorAll('tbody tr')).find((r) => r.textContent?.includes('O-5'))!;
    expect(orphan.textContent).toContain('Sous-tâche de P-9');
  });

  it('022 : changer de page replie tout', async () => {
    await settle(fixture);
    const page = (startAt: number): IssuePage => ({
      jiraProjectKey: 'FACT',
      lastSync: null,
      startAt,
      total: 60,
      issues: [ticket(`S-${startAt + 1}`, { subtasks: [ticket(`T-${startAt + 1}`)] })],
    });
    expectPage(0).flush(page(0));
    await settle(fixture);
    el.querySelector<HTMLButtonElement>('button[aria-expanded]')!.click();
    await settle(fixture);
    expect(el.querySelectorAll('tr.subtask')).toHaveLength(1);
    await TestBed.inject(Router).navigate([], { queryParams: { page: 2 } });
    await settle(fixture);
    expectPage(50).flush(page(0));
    await settle(fixture);
    expect(el.querySelectorAll('tr.subtask')).toHaveLength(0);
  });

  describe('024 : filtres du label et des terminés', () => {
    beforeEach(() => sessionStorage.clear());

    function labelled(total: number): IssuePage {
      return { ...issues(0, total, total), label: 'spec-writer', labelled: true, done: false };
    }

    function box(text: string): HTMLInputElement | undefined {
      return Array.from(el.querySelectorAll<HTMLLabelElement>('fieldset.filters label'))
        .find((l) => l.textContent?.includes(text))
        ?.querySelector('input') ?? undefined;
    }

    it('s’ouvre sur le label et sans les terminés, puis lève chaque filtre en revenant à la page 1', async () => {
      fixture.detectChanges();
      const first = expectPage(0);
      expect(first.request.params.get('labelled')).toBe('true');
      expect(first.request.params.get('done')).toBe('false');
      first.flush(labelled(3));
      await settle(fixture);
      expect(el.querySelector('fieldset.filters legend')?.textContent).toContain('Filtres');
      expect(box('Avec le label spec-writer')?.checked).toBe(true);
      expect(box('Afficher les tickets terminés')?.checked).toBe(false);

      box('Afficher les tickets terminés')!.click();
      await settle(fixture);
      const withDone = expectPage(0);
      expect(withDone.request.params.get('done')).toBe('true');
      withDone.flush({ ...labelled(4), done: true });
      await settle(fixture);
      expect(JSON.parse(sessionStorage.getItem('sw-jira-filtres:p1')!)).toEqual({ labelled: true, done: true });

      box('Avec le label spec-writer')!.click();
      await settle(fixture);
      const all = expectPage(0);
      expect(all.request.params.get('labelled')).toBe('false');
      all.flush({ ...issues(0, 5, 5), label: 'spec-writer', labelled: false, done: true });
      await settle(fixture);
    });

    it('sans label réglé, le filtre du label n’est pas proposé', async () => {
      fixture.detectChanges();
      expectPage(0).flush({ ...issues(0, 2, 2), label: null, labelled: false, done: false });
      await settle(fixture);
      expect(box('Avec le label')).toBeUndefined();
      expect(box('Afficher les tickets terminés')).toBeDefined();
    });

    it('une liste vide sous les filtres propose de les retirer, et le choix gardé est relu', async () => {
      sessionStorage.setItem('sw-jira-filtres:p1', JSON.stringify({ labelled: true, done: true }));
      fixture.detectChanges();
      const kept = expectPage(0);
      expect(kept.request.params.get('done')).toBe('true');
      kept.flush({ ...issues(0, 0, 0), label: 'spec-writer', labelled: true, done: true });
      await settle(fixture);
      expect(el.textContent).toContain('Aucun ticket ne correspond aux filtres.');
      button('Retirer les filtres').click();
      await settle(fixture);
      const cleared = expectPage(0);
      expect(cleared.request.params.get('labelled')).toBe('false');
      expect(cleared.request.params.get('done')).toBe('true');
      cleared.flush({ ...issues(0, 1, 1), label: 'spec-writer', labelled: false, done: true });
      await settle(fixture);
    });
  });

  describe('031 : sprint en cours', () => {
    beforeEach(() => sessionStorage.clear());

    const ACTIVE = {
      outcome: 'AVAILABLE',
      readAt: '2026-12-14T08:00:00Z',
      sprints: [{ id: 412, name: 'Sprint 48', startAt: null, endAt: null, items: [] }],
    };

    function sprintBox(): HTMLInputElement {
      return Array.from(el.querySelectorAll<HTMLLabelElement>('fieldset.filters label'))
        .find((l) => l.textContent?.includes('Sprint en cours'))!
        .querySelector('input')!;
    }

    it('la case filtre sur le sprint, est gardée, et chaque ticket du sprint porte sa marque', async () => {
      fixture.detectChanges();
      ctrl.expectOne('/api/projects/p1/sprint').flush(ACTIVE);
      const first = expectPage(0);
      expect(first.request.params.has('sprint')).toBe(false);
      first.flush({
        ...issues(0, 0, 0),
        total: 2,
        issues: [ticket('FACT-1', { sprint: { id: 412, name: 'Sprint 48' } }), ticket('FACT-2')],
      });
      await settle(fixture);
      expect(sprintBox().disabled).toBe(false);
      const rows = el.querySelectorAll('tbody tr');
      expect(rows[0].querySelector('[data-testid="sprint-badge"]')?.textContent).toContain('Sprint 48');
      expect(rows[1].querySelector('[data-testid="sprint-badge"]')).toBeNull();

      sprintBox().click();
      await settle(fixture);
      const only = expectPage(0);
      expect(only.request.params.get('sprint')).toBe('true');
      only.flush({ ...issues(0, 1, 1) });
      await settle(fixture);
      expect(sessionStorage.getItem('sw-sprint-filtre:p1')).toBe('true');
    });

    it('sans sprint actif, la case est désactivée et dit pourquoi', async () => {
      fixture.detectChanges();
      ctrl.expectOne('/api/projects/p1/sprint').flush({ outcome: 'AVAILABLE', readAt: null, sprints: [] });
      expectPage(0).flush(issues(0, 1, 1));
      await settle(fixture);
      const box = sprintBox();
      expect(box.disabled).toBe(true);
      const hint = el.querySelector('#' + box.getAttribute('aria-describedby'));
      expect(hint?.textContent).toContain("Aucun sprint n'est en cours");
    });

    it('la resynchronisation relit le sprint : la case suit le nouvel état', async () => {
      vi.useFakeTimers({ shouldAdvanceTime: true });
      try {
        fixture.detectChanges();
        ctrl.expectOne('/api/projects/p1/sprint').flush(ACTIVE);
        expectPage(0).flush(issues(0, 1, 1));
        await settle(fixture);
        expect(sprintBox().disabled).toBe(false);

        button('Resynchroniser Jira').click();
        ctrl.expectOne('/api/projects/p1/indexations').flush({ status: 'RUNNING' });
        await vi.advanceTimersByTimeAsync(1000);
        ctrl.expectOne('/api/projects/p1/indexations/current').flush({ status: 'SUCCEEDED' });
        await vi.advanceTimersByTimeAsync(0);
        expectPage(0).flush(issues(0, 1, 1));
        await vi.advanceTimersByTimeAsync(0);
        ctrl.expectOne('/api/projects/p1/sprint').flush({ outcome: 'AVAILABLE', readAt: null, sprints: [] });
        await settle(fixture);
        expect(sprintBox().disabled).toBe(true);
      } finally {
        vi.useRealTimers();
      }
    });

    it('le choix gardé est relu à l’ouverture', async () => {
      sessionStorage.setItem('sw-sprint-filtre:p1', 'true');
      fixture.detectChanges();
      ctrl.expectOne('/api/projects/p1/sprint').flush(ACTIVE);
      expect(expectPage(0).request.params.get('sprint')).toBe('true');
    });
  });

  describe('034 : Traiter un ticket sans import préalable', () => {
    async function open(): Promise<void> {
      fixture.detectChanges();
      expectPage(0).flush({
        jiraProjectKey: 'FACT',
        lastSync: null,
        startAt: 0,
        total: 2,
        issues: [ticket('FACT-7'), ticket('FACT-8', { sessionId: 's8', sync: 'IN_SYNC' })],
      });
      await settle(fixture);
    }

    function traiter(key: string): HTMLButtonElement | null {
      return el.querySelector<HTMLButtonElement>(`button[aria-label="Traiter ${key}"]`);
    }

    it('un ticket non repris se traite : bouton principal, lien secondaire vers la fiche', async () => {
      await open();
      const [free, taken] = Array.from(el.querySelectorAll('tbody tr'));
      expect(traiter('FACT-7')?.textContent?.trim()).toBe('Traiter');
      const secondary = Array.from(free.querySelectorAll('a')).find((a) => a.textContent?.includes('Voir le ticket'));
      expect(secondary?.getAttribute('href')).toBe('/jira/FACT-7');
      expect(traiter('FACT-8')).toBeNull();
      expect(taken.textContent).toContain('Ouvrir la story');
    });

    it('Traiter importe tel quel puis ouvre la story ; le bouton est désactivé pendant l’import', async () => {
      await open();
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      traiter('FACT-7')!.click();
      await settle(fixture);
      const req = ctrl.expectOne((r) => r.url === '/api/jira/issues/FACT-7/import');
      expect(req.request.method).toBe('POST');
      expect(traiter('FACT-7')!.disabled).toBe(true);
      req.flush({ id: 's7', warnings: [] });
      await settle(fixture);
      expect(navigate).toHaveBeenCalledWith(['/sessions', 's7'], expect.anything());
    });

    it('un échec est dit dans une alerte, avec le message du serveur, et le bouton revient', async () => {
      await open();
      traiter('FACT-7')!.click();
      await settle(fixture);
      ctrl
        .expectOne((r) => r.url === '/api/jira/issues/FACT-7/import')
        .flush(
          { code: 'IMPORT_UNSTRUCTURABLE', userMessage: 'La description du ticket est trop courte.' },
          { status: 502, statusText: 'Bad Gateway' },
        );
      await settle(fixture);
      const alert = Array.from(el.querySelectorAll('[role="alert"]')).find((a) =>
        a.textContent?.includes('trop courte'),
      );
      expect(alert).toBeTruthy();
      expect(traiter('FACT-7')!.disabled).toBe(false);
    });

    it('sans consentement Jira, rien n’est importé', async () => {
      await open();
      consent = false;
      traiter('FACT-7')!.click();
      await settle(fixture);
      ctrl.expectNone((r) => r.url === '/api/jira/issues/FACT-7/import');
    });
  });
});
