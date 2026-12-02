import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Project } from '../projects/projects.model';
import { ProjectsStore } from '../projects/projects.store';
import { AgentContext } from './agent-context';
import { AgentPanelStore } from './agent-panel.store';

async function settle(): Promise<void> {
  for (let i = 0; i < 4; i++) {
    TestBed.tick();
    await new Promise((r) => setTimeout(r, 0));
  }
}

function summary(id: string, updatedAt: string, story: string | null = null): object {
  return {
    id,
    projectId: 'p1',
    name: id,
    createdAt: updatedAt,
    updatedAt,
    specification: story ? { sessionId: story, name: 'Story' } : null,
  };
}

describe('AgentPanelStore (028, R7)', () => {
  let ctrl: HttpTestingController;
  let store: AgentPanelStore;
  let context: AgentContext;
  let projects: ProjectsStore;

  beforeEach(() => {
    localStorage.removeItem('sw.agentPanelOpen');
    localStorage.removeItem('sw.agentPanelWidth');
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    ctrl = TestBed.inject(HttpTestingController);
    projects = TestBed.inject(ProjectsStore);
    projects.current.set({ id: 'p1', name: 'Aurora' } as Project);
    store = TestBed.inject(AgentPanelStore);
    context = TestBed.inject(AgentContext);
  });

  /** Les libellés du contexte ne comptent pas ici. */
  function labels(): void {
    ctrl.match((r) => r.url.endsWith('/screen-context')).forEach((r) =>
      r.flush({ kind: 'STORY', ref: 'x', label: 'x', outOfScope: false }),
    );
  }

  it('fermé par défaut, état et largeur gardés sur le poste', async () => {
    expect(store.open()).toBe(false);
    store.toggle();
    await settle();
    expect(localStorage.getItem('sw.agentPanelOpen')).toBe('1');
    expect(context.active()).toBe(true);
    store.setWidth(100);
    expect(store.width()).toBe(320);
    expect(localStorage.getItem('sw.agentPanelWidth')).toBe('320');
  });

  it('ailleurs que sur une story : la dernière conversation libre, sinon une libre vide', async () => {
    store.show();
    await settle();
    ctrl.expectOne('/api/projects/p1/conversations').flush([
      summary('old', '2026-11-01T00:00:00Z'),
      summary('story', '2026-11-30T00:00:00Z', 's1'),
      summary('recent', '2026-11-20T00:00:00Z'),
    ]);
    await settle();
    expect(store.conversationId()).toBe('recent');
    expect(store.story()).toBeNull();

    projects.current.set({ id: 'p2', name: 'Borée' } as Project);
    await settle();
    ctrl.expectOne('/api/projects/p2/conversations').flush([]);
    await settle();
    expect(store.conversationId()).toBeNull();
    expect(store.pending()).toEqual({ kind: 'free' });
  });

  it('sur une story : sa conversation, ou une vide créée au premier envoi ; ailleurs, elle reste', async () => {
    store.show();
    context.declare({ kind: 'VERSION', sessionId: 's1', version: 2 });
    await settle();
    labels();
    ctrl.expectOne('/api/sessions/s1/discussion').flush(null, { status: 204, statusText: 'No Content' });
    await settle();
    expect(store.pending()).toEqual({ kind: 'story', sessionId: 's1' });
    expect(store.story()).toBe('s1');

    const created = store.ensureConversation();
    const open = ctrl.expectOne((r) => r.method === 'POST' && r.url === '/api/sessions/s1/discussion');
    expect(open.request.body).toEqual({ fresh: false });
    open.flush({ conversationId: 'c1', specificationName: 'Salles', version: 2 });
    expect(await created).toBe('c1');
    expect(store.conversationId()).toBe('c1');

    // même story, autre version : rien ne change ; écran sans story : la conversation reste
    context.declare({ kind: 'STORY', sessionId: 's1' });
    await settle();
    labels();
    ctrl.expectNone('/api/sessions/s1/discussion');
    context.clear({ kind: 'STORY', sessionId: 's1' });
    await settle();
    expect(store.conversationId()).toBe('c1');
    ctrl.expectNone('/api/projects/p1/conversations');

    // autre story : sa conversation
    context.declare({ kind: 'STORY', sessionId: 's2' });
    await settle();
    labels();
    ctrl.expectOne('/api/sessions/s2/discussion').flush({ conversationId: 'c2', specificationName: 'B', version: null });
    await settle();
    expect(store.conversationId()).toBe('c2');
  });

  it('nouvelle conversation libre sur une story, puis question posée depuis l’accueil', async () => {
    store.show();
    context.declare({ kind: 'STORY', sessionId: 's1' });
    await settle();
    labels();
    ctrl.expectOne('/api/sessions/s1/discussion').flush({ conversationId: 'c1', specificationName: 'A', version: 1 });
    await settle();
    store.startFree();
    expect(store.conversationId()).toBeNull();
    const created = store.ensureConversation();
    ctrl.expectOne({ method: 'POST', url: '/api/projects/p1/conversations' }).flush(summary('free', '2026-11-30T00:00:00Z'));
    expect(await created).toBe('free');

    store.hide();
    store.ask('Où en est AUR-7 ?');
    expect(store.open()).toBe(true);
    expect(store.pending()).toEqual({ kind: 'free' });
    expect(store.question()).toBe('Où en est AUR-7 ?');
  });

  it('nouvelle conversation de la story ; conversation supprimée', async () => {
    store.select('c1', 's1');
    const fresh = store.freshStory();
    const req = ctrl.expectOne((r) => r.method === 'POST' && r.url === '/api/sessions/s1/discussion');
    expect(req.request.body).toEqual({ fresh: true });
    req.flush({ conversationId: 'c9', specificationName: 'A', version: 1 });
    await fresh;
    expect(store.conversationId()).toBe('c9');
    store.forget('c9');
    expect(store.pending()).toEqual({ kind: 'free' });
  });
});
