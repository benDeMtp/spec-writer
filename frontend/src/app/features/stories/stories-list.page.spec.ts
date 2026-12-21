import { ProjectsStore } from '../../core/projects/projects.store';
import { Project } from '../../core/projects/projects.model';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { Router, provideRouter } from '@angular/router';
import { SessionSummary } from '../../core/sessions/sessions.model';
import { StoriesListPage } from './stories-list.page';

const LIST: SessionSummary[] = [
  { id: 's1', name: 'Réservation de salles', state: 'GENERATED', updatedAt: '2026-10-30T10:00:00Z', latestVersion: 2, jiraKey: null, readable: true },
  { id: 's2', name: 'Paiement', state: 'QUESTIONING', updatedAt: '2026-10-29T10:00:00Z', latestVersion: null, jiraKey: null, readable: true },
  { id: 's3', name: 'Ancienne', state: 'QUESTIONING', updatedAt: '2026-10-28T10:00:00Z', latestVersion: null, jiraKey: null, readable: false },
];

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, 0));
  await fixture.whenStable();
  fixture.detectChanges();
}

function button(root: Element | Document, label: string): HTMLElement | undefined {
  return Array.from(root.querySelectorAll<HTMLElement>('button, a')).find((b) => b.textContent?.trim() === label);
}

describe('StoriesListPage', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<StoriesListPage>;
  let el: HTMLElement;

  /** La liste et les séances préparées, relues ensemble. */
  function list(sessions: SessionSummary[], prepared: unknown[] = []): void {
    ctrl.expectOne('/api/sessions').flush(sessions);
    ctrl.expectOne((r) => r.url === '/api/interviews' && r.params.get('state') === 'PREPARED').flush(prepared);
  }

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(StoriesListPage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    list(LIST);
    await settle(fixture);
  });

  it('liste les sessions avec leur état et propose de les reprendre', () => {
    const items = el.querySelectorAll('li');
    expect(items).toHaveLength(3);
    expect(items[0].textContent).toContain('Spécification générée, version 2');
    // une spécification générée s'ouvre sur sa dernière version ; sans version, sur son questionnaire
    expect(items[0].querySelector('a.name')?.getAttribute('href')).toBe('/sessions/s1/versions/2');
    expect(button(items[0], 'Reprendre')?.getAttribute('href')).toBe('/sessions/s1/versions/2');
    expect(button(items[1], 'Reprendre')?.getAttribute('href')).toBe('/sessions/s2');
  });

  it('026 : une story reprise telle quelle est « Pas encore rédigée » et s’ouvre sur sa page', async () => {
    const other = TestBed.createComponent(StoriesListPage);
    other.detectChanges();
    list([
      { id: 's9', name: 'Conflits', state: 'READY_TO_GENERATE', updatedAt: '2026-11-30T10:00:00Z', latestVersion: null,
        jiraKey: 'AUR-7', readable: true, written: false, stage: 'NOT_WRITTEN', nextAction: 'WRITE' },
    ]);
    await settle(other);
    const item = (other.nativeElement as HTMLElement).querySelector('li')!;
    expect(item.textContent).toContain('Pas encore rédigée');
    expect(item.textContent).not.toContain('Prête à générer');
    expect(button(item, 'Reprendre')?.getAttribute('href')).toBe('/sessions/s9');
  });

  it('signale une session illisible, sans lien, mais supprimable', () => {
    const damaged = el.querySelectorAll('li')[2];
    expect(damaged.textContent).toContain('Illisible');
    expect(damaged.querySelector('a')).toBeNull();
    expect(button(damaged, 'Reprendre')).toBeUndefined();
    expect(button(damaged, 'Supprimer')).toBeTruthy();
  });

  it('renomme en ligne', async () => {
    button(el.querySelectorAll('li')[1], 'Renommer')!.click();
    await settle(fixture);
    const input = el.querySelector<HTMLInputElement>('input[name="name"]')!;
    expect(input.value).toBe('Paiement');
    input.value = 'Paiement en ligne';
    input.dispatchEvent(new Event('input'));
    await settle(fixture);
    button(el, 'Enregistrer')!.click();
    const patch = ctrl.expectOne({ method: 'PATCH', url: '/api/sessions/s2' });
    expect(patch.request.body).toEqual({ name: 'Paiement en ligne' });
    patch.flush({ ...LIST[1], name: 'Paiement en ligne' });
    await settle(fixture);
    list([LIST[0], { ...LIST[1], name: 'Paiement en ligne' }]);
    await settle(fixture);
    expect(el.querySelector('.sheet .announce')?.textContent).toContain('Story renommée en « Paiement en ligne »');
  });

  it('supprime après confirmation dans un dialogue', async () => {
    button(el.querySelectorAll('li')[0], 'Supprimer')!.click();
    await settle(fixture);
    ctrl.expectOne('/api/sessions/s1/discussions/count').flush({ count: 0 });
    await settle(fixture);
    const dialog = document.querySelector('sw-confirm-dialog')!;
    expect(dialog.textContent).toContain('« Réservation de salles » et toutes ses versions seront supprimées définitivement');
    button(dialog, 'Annuler')!.click();
    await settle(fixture);
    ctrl.expectNone({ method: 'DELETE' });

    button(el.querySelectorAll('li')[0], 'Supprimer')!.click();
    await settle(fixture);
    ctrl.expectOne('/api/sessions/s1/discussions/count').flush({ count: 0 });
    await settle(fixture);
    button(document.querySelector('sw-confirm-dialog')!, 'Supprimer définitivement')!.click();
    await settle(fixture);
    ctrl.expectOne({ method: 'DELETE', url: '/api/sessions/s1?discussions=delete' }).flush(null);
    await settle(fixture);
    list(LIST.slice(1));
    await settle(fixture);
    expect(el.querySelectorAll('li')).toHaveLength(2);
  });

  it('onglet « Stories » : recherche et liste dans le même écran, sans titre de page (027)', async () => {
    expect(el.querySelector('h1')).toBeNull();
    expect(el.querySelector('form[role="search"]')).toBeTruthy();
    expect(el.querySelector('#search-title')?.tagName).toBe('H2');
    expect(el.querySelector('#list-title')?.textContent).toContain('Vos stories');
  });

  it('027 : filtre par étape, avec l’étape, la clé Jira et la version de chaque story', async () => {
    const other = TestBed.createComponent(StoriesListPage);
    const root = other.nativeElement as HTMLElement;
    other.detectChanges();
    list([
      { id: 'a', name: 'Conflits', state: 'READY_TO_GENERATE', updatedAt: 'x', latestVersion: null, jiraKey: 'AUR-7',
        readable: true, stage: 'NOT_WRITTEN', nextAction: 'WRITE' },
      { id: 'b', name: 'Avoirs', state: 'GENERATED', updatedAt: 'x', latestVersion: 2, jiraKey: 'AUR-8',
        readable: true, stage: 'CHANGES_TO_SEND', nextAction: 'SEND_TO_JIRA' },
      { id: 'c', name: 'Lettrage', state: 'GENERATED', updatedAt: 'x', latestVersion: 1, jiraKey: null,
        readable: true, stage: 'DONE', nextAction: 'OPEN' },
    ]);
    await settle(other);
    expect(root.querySelectorAll('li')[1].textContent).toContain('Modifications à envoyer, AUR-8, version 2');
    const select = root.querySelector('select')!;
    select.value = 'not-written';
    select.dispatchEvent(new Event('change'));
    await settle(other);
    expect(Array.from(root.querySelectorAll('li a.name')).map((a) => a.textContent)).toEqual(['Conflits']);
    expect(root.querySelector('.sheet .announce')?.textContent).toContain('1 story listée.');
    select.value = 'progress';
    select.dispatchEvent(new Event('change'));
    await settle(other);
    expect(Array.from(root.querySelectorAll('li a.name')).map((a) => a.textContent)).toEqual(['Conflits', 'Avoirs']);
  });

  describe('séances (021, US5)', () => {
    const WITH: SessionSummary[] = [
      { ...LIST[0], pending: { assumptions: 3, openQuestions: 2, sourceDeviations: 1 } },
      { ...LIST[1], id: 's4', name: 'Avoirs', latestVersion: 1, pending: { assumptions: 0, openQuestions: 0, sourceDeviations: 0 } },
      LIST[1],
    ];

    async function reopen(prepared: unknown[] = []): Promise<void> {
      fixture = TestBed.createComponent(StoriesListPage);
      el = fixture.nativeElement;
      document.body.appendChild(el);
      fixture.detectChanges();
      list(WITH, prepared);
      await settle(fixture);
    }

    afterEach(() => el.remove());

    it('les points à traiter se lisent avec le nom de la spécification', async () => {
      await reopen();
      const first = el.querySelectorAll('.sessions li')[0];
      expect(first.querySelector('.pending')?.textContent).toBe('3 hypothèses · 2 points ouverts · 1 écart entre sources');
      expect(first.querySelector('a.name')?.getAttribute('aria-describedby')).toBe('pending-s1');
      expect(el.querySelectorAll('.sessions li')[1].querySelector('.pending')?.textContent).toBe('Aucun point à traiter');
      // sans version, ni compteur ni case
      expect(el.querySelectorAll('.sessions li')[2].querySelector('.pending, .pick')).toBeNull();
    });

    it('037 : une story liée pas encore rédigée se coche pour une séance sur le texte de son ticket', async () => {
      const other = TestBed.createComponent(StoriesListPage);
      const root = other.nativeElement as HTMLElement;
      other.detectChanges();
      list([
        { id: 's9', name: 'Conflits', state: 'READY_TO_GENERATE', updatedAt: '2026-11-30T10:00:00Z', latestVersion: null,
          jiraKey: 'AUR-7', readable: true, written: false, reviewable: true },
        { ...LIST[1], reviewable: false },
      ]);
      await settle(other);
      const items = root.querySelectorAll('.sessions li');
      expect(items[0].querySelector('input.pick')?.getAttribute('aria-label')).toBe(
        'Sélectionner « Conflits » pour une séance',
      );
      expect(items[1].querySelector('input.pick')).toBeNull();
    });

    it('le filtre annonce le nombre affiché', async () => {
      await reopen();
      const filter = Array.from(el.querySelectorAll<HTMLLabelElement>('label')).find((l) =>
        l.textContent?.includes('Avec des points à traiter'),
      )!;
      filter.querySelector('input')!.click();
      await settle(fixture);
      expect(el.querySelectorAll('.sessions li')).toHaveLength(1);
      expect(el.querySelector('.sheet .announce')?.textContent).toBe('1 story affichée.');
    });

    it('cocher fait apparaître « Préparer une séance (n) », qui prépare puis ouvre la préparation', async () => {
      await reopen();
      expect(button(el, 'Préparer une séance (1)')).toBeUndefined();
      const boxes = el.querySelectorAll<HTMLInputElement>('input.pick');
      expect(boxes[0].getAttribute('aria-label')).toBe('Sélectionner « Réservation de salles » pour une séance');
      boxes[1].click();
      boxes[0].click();
      await settle(fixture);
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      button(el, 'Préparer une séance (2)')!.click();
      const post = ctrl.expectOne({ method: 'POST', url: '/api/interviews' });
      expect(post.request.body.specs.map((x: { sessionId: string }) => x.sessionId)).toEqual(['s1', 's4']);
      post.flush({ id: 'i1' });
      await settle(fixture);
      expect(navigate).toHaveBeenCalledWith(['/seances', 'i1', 'preparation']);
    });

    it('la séance préparée en tête : « Démarrer », « Modifier » et « Supprimer » après confirmation', async () => {
      const prepared = {
        id: 'i1',
        state: 'PREPARED',
        participants: [],
        createdAt: 'x',
        startedAt: null,
        finishedAt: null,
        specifications: [
          { sessionId: 's1', name: 'Réservation de salles' },
          { sessionId: 's4', name: 'Avoirs' },
        ],
        points: 7,
      };
      await reopen([prepared]);
      const head = el.querySelector('.prepared')!;
      expect(head.textContent).toContain('Séance préparée : 2 spécifications, 7 points');
      expect(button(head, 'Modifier')?.getAttribute('href')).toBe('/seances/i1/preparation');
      button(head, 'Supprimer')!.click();
      await settle(fixture);
      const dialog = document.querySelector('sw-confirm-dialog')!;
      expect(dialog.textContent).toContain('« Réservation de salles », « Avoirs »');
      button(dialog, 'Supprimer la séance')!.click();
      await settle(fixture);
      ctrl.expectOne({ method: 'DELETE', url: '/api/interviews/i1' }).flush(null);
      await settle(fixture);
      list(WITH, []);
      await settle(fixture);
      expect(el.querySelector('.prepared')).toBeNull();

      await reopen([prepared]);
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      button(el.querySelector('.prepared')!, 'Démarrer')!.click();
      ctrl.expectOne({ method: 'POST', url: '/api/interviews/i1/start' }).flush({ id: 'i1' });
      await settle(fixture);
      expect(navigate).toHaveBeenCalledWith(['/seances', 'i1']);
    });
  });

  describe('031 : sprint en cours', () => {
    const ACTIVE = {
      outcome: 'AVAILABLE',
      readAt: '2026-12-14T08:00:00Z',
      sprints: [{ id: 412, name: 'Sprint 48', startAt: null, endAt: null, items: [] }],
    };
    const STORIES: SessionSummary[] = [
      { id: 'a', name: 'Dans le sprint', state: 'GENERATED', updatedAt: 'x', latestVersion: 1, jiraKey: 'AUR-1',
        readable: true, stage: 'WRITTEN', nextAction: 'REVIEW', sprint: { id: 412, name: 'Sprint 48' } },
      { id: 'b', name: 'Hors sprint', state: 'GENERATED', updatedAt: 'x', latestVersion: 1, jiraKey: 'AUR-2',
        readable: true, stage: 'WRITTEN', nextAction: 'REVIEW', sprint: null },
    ];

    let root: HTMLElement;
    let page: ComponentFixture<StoriesListPage>;

    async function openWith(sprint: object): Promise<void> {
      TestBed.inject(ProjectsStore).current.set({ id: 'p1', effectiveJiraProjectKey: 'AUR' } as Project);
      page = TestBed.createComponent(StoriesListPage);
      root = page.nativeElement as HTMLElement;
      page.detectChanges();
      await settle(page);
      for (const r of ctrl.match('/api/sessions')) {
        r.flush(STORIES);
      }
      for (const r of ctrl.match((x) => x.url === '/api/interviews')) {
        r.flush([]);
      }
      for (const r of ctrl.match('/api/projects/p1/sprint')) {
        r.flush(sprint);
      }
      await settle(page);
    }

    function sprintBox(): HTMLInputElement {
      return Array.from(root.querySelectorAll<HTMLLabelElement>('.tools label'))
        .find((l) => l.textContent?.includes('Sprint en cours'))!
        .querySelector('input')!;
    }

    beforeEach(() => sessionStorage.clear());

    it('la case ne garde que les stories du sprint, qui portent leur marque, et le choix est gardé', async () => {
      await openWith(ACTIVE);
      expect(root.querySelectorAll('li [data-testid="sprint-badge"]')).toHaveLength(1);
      expect(sprintBox().disabled).toBe(false);
      sprintBox().click();
      await settle(page);
      expect(Array.from(root.querySelectorAll('li a.name')).map((a) => a.textContent)).toEqual(['Dans le sprint']);
      expect(sessionStorage.getItem('sw-sprint-filtre:p1')).toBe('true');
    });

    it('le choix gardé est relu, et sans sprint actif la case est désactivée avec son explication', async () => {
      sessionStorage.setItem('sw-sprint-filtre:p1', 'true');
      await openWith(ACTIVE);
      expect(sprintBox().checked).toBe(true);
      expect(Array.from(root.querySelectorAll('li a.name')).map((a) => a.textContent)).toEqual(['Dans le sprint']);

      sessionStorage.clear();
      await openWith({ outcome: 'NO_AGILE', readAt: null, sprints: [] });
      const box = sprintBox();
      expect(box.disabled).toBe(true);
      expect(root.querySelector('#' + box.getAttribute('aria-describedby'))?.textContent).toContain(
        "Aucun sprint n'est en cours",
      );
    });
  });
});
