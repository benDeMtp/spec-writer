import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { Router, provideRouter } from '@angular/router';
import { Project } from '../../core/projects/projects.model';
import { ProjectsStore } from '../../core/projects/projects.store';
import { SessionSummary } from '../../core/sessions/sessions.model';
import { AgentPanelStore } from '../../core/agent/agent-panel.store';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { HomePage } from './home.page';

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

function story(id: string, over: Partial<SessionSummary>): SessionSummary {
  return {
    id,
    name: `Story ${id}`,
    state: 'GENERATED',
    updatedAt: '2026-11-30T09:00:00Z',
    lastActivityAt: '2026-11-30T09:00:00Z',
    latestVersion: 1,
    jiraKey: null,
    readable: true,
    stage: 'WRITTEN',
    nextAction: 'REVIEW',
    ...over,
  };
}

function issue(key: string): object {
  return {
    key,
    title: `Ticket ${key}`,
    status: 'À faire',
    statusCategory: 'new',
    updatedAt: '2026-11-30T08:00:00Z',
    sync: 'NONE',
    sessionId: null,
    parentKey: null,
    subtasks: [],
  };
}

describe('HomePage (027)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<HomePage>;
  let el: HTMLElement;
  let consent: boolean;

  beforeEach(() => {
    consent = true;
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: ConsentGate, useValue: { ensure: async () => consent } },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(ProjectsStore).current.set({
      id: 'p1',
      name: 'Aurora',
      jiraProjectKey: 'AUR',
      effectiveJiraProjectKey: 'AUR',
    } as Project);
  });

  async function open(stories: SessionSummary[], jira: object | null, issues: object[] = [], total = issues.length) {
    fixture = TestBed.createComponent(HomePage);
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/settings').flush({ copilot: {}, jira });
    ctrl.expectOne('/api/sessions').flush(stories);
    await settle(fixture);
    if (jira) {
      const req = ctrl.expectOne((r) => r.url === '/api/projects/p1/jira-issues');
      expect(req.request.params.get('unlinked')).toBe('true');
      expect(req.request.params.get('labelled')).toBe('true');
      expect(req.request.params.get('done')).toBe('false');
      expect(req.request.params.get('size')).toBe('10');
      expect(req.request.params.get('sort')).toBe('updated');
      req.flush({ jiraProjectKey: 'AUR', lastSync: null, total, startAt: 0, issues });
      await settle(fixture);
    }
  }

  function links(section: string): HTMLAnchorElement[] {
    return Array.from(el.querySelectorAll<HTMLAnchorElement>(`section[aria-labelledby="${section}"] li a[mat-stroked-button]`));
  }

  it('stories en cours avec étape et action suivante, les terminées écartées', async () => {
    await open(
      [
        story('a', { name: 'Conflits', jiraKey: 'AUR-7', latestVersion: null, stage: 'NOT_WRITTEN', nextAction: 'WRITE' }),
        story('b', { name: 'Avoirs', latestVersion: 3, stage: 'CHANGES_TO_SEND', nextAction: 'SEND_TO_JIRA' }),
        story('c', { name: 'Ancienne', stage: 'DONE', nextAction: 'OPEN' }),
        story('d', { name: 'Abîmée', readable: false, stage: 'DAMAGED', nextAction: 'NONE' }),
      ],
      null,
    );
    expect(el.querySelector('h1')?.textContent).toContain('Accueil');
    const items = el.querySelectorAll('section[aria-labelledby="stories-title"] li');
    expect(items).toHaveLength(2);
    expect(items[0].textContent).toContain('Conflits');
    expect(items[0].textContent).toContain('AUR-7');
    expect(items[0].textContent).toContain('Pas encore rédigée');
    const [write, send] = links('stories-title');
    expect(write.textContent?.trim()).toBe('Rédiger la spécification');
    expect(write.getAttribute('href')).toBe('/sessions/a');
    expect(send.textContent?.trim()).toBe('Envoyer vers Jira');
    expect(send.getAttribute('href')).toBe('/sessions/b/versions/3');
  });

  it('au plus 10 stories, puis un lien vers toutes', async () => {
    await open(
      Array.from({ length: 12 }, (_, i) => story(`s${i}`, {})),
      null,
    );
    expect(el.querySelectorAll('section[aria-labelledby="stories-title"] li')).toHaveLength(10);
    const all = Array.from(el.querySelectorAll('a')).find((a) => a.textContent?.includes('Toutes les stories'));
    expect(all?.textContent).toContain('(12)');
    expect(all?.getAttribute('href')).toBe('/stories');
  });

  it('aucune story : on propose d’en commencer une', async () => {
    await open([], null);
    expect(el.textContent).toContain('Aucune story en cours.');
    expect(Array.from(el.querySelectorAll('a')).find((a) => a.textContent?.includes('Commencer une story'))?.getAttribute('href')).toBe(
      '/nouveau',
    );
  });

  it('Jira non configuré : invitation à le configurer, sans lire les tickets', async () => {
    await open([], null);
    expect(el.textContent).toContain("Jira n'est pas configuré pour ce projet.");
    ctrl.expectNone((r) => r.url.includes('jira-issues'));
  });

  it('tickets arrivés : total, lien vers la liste, import tel quel puis la story', async () => {
    await open([], { enabled: true }, [issue('AUR-9'), issue('AUR-8')], 14);
    const items = el.querySelectorAll('section[aria-labelledby="tickets-title"] li');
    expect(items).toHaveLength(2);
    expect(items[0].textContent).toContain('AUR-9 · Ticket AUR-9');
    expect(items[0].querySelector('a')?.getAttribute('href')).toBe('/jira/AUR-9');
    const count = Array.from(el.querySelectorAll('a')).find((a) => a.textContent?.includes('à reprendre'));
    expect(count?.textContent?.trim()).toBe('14 tickets à reprendre');
    expect(count?.getAttribute('href')).toBe('/stories/tickets');

    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    (items[0].querySelector('button') as HTMLButtonElement).click();
    await settle(fixture);
    ctrl.expectOne({ method: 'POST', url: '/api/jira/issues/AUR-9/import' }).flush({ id: 's9', warnings: [] });
    await settle(fixture);
    expect(navigate).toHaveBeenCalledWith(['/sessions', 's9'], { state: { warnings: [] } });
  });

  it('import refusé sans accord pour Jira', async () => {
    consent = false;
    await open([], { enabled: true }, [issue('AUR-9')]);
    (el.querySelector('section[aria-labelledby="tickets-title"] li button') as HTMLButtonElement).click();
    await settle(fixture);
    ctrl.expectNone((r) => r.url.includes('/import'));
  });

  it('aucun ticket à reprendre', async () => {
    await open([], { enabled: true }, []);
    expect(el.textContent).toContain('Aucun ticket à reprendre.');
  });

  it('la question à l’agent part dans le panneau, l’accueil reste ; vide, rien ne part', async () => {
    await open([], null);
    const ask = vi.spyOn(TestBed.inject(AgentPanelStore), 'ask').mockImplementation(() => undefined);
    const input = el.querySelector<HTMLInputElement>('form.ask input')!;
    const submit = el.querySelector<HTMLButtonElement>('form.ask button[type="submit"]')!;
    expect(submit.disabled).toBe(true);
    input.value = '  Où en est AUR-7 ?  ';
    input.dispatchEvent(new Event('input'));
    await settle(fixture);
    expect(submit.disabled).toBe(false);
    submit.click();
    await settle(fixture);
    expect(ask).toHaveBeenCalledWith('Où en est AUR-7 ?');
    expect(input.value).toBe('');
  });
});
