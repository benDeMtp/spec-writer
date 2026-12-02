import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Project } from '../projects/projects.model';
import { ProjectsStore } from '../projects/projects.store';
import { AgentContext } from './agent-context';

async function settle(): Promise<void> {
  for (let i = 0; i < 3; i++) {
    TestBed.tick();
    await new Promise((r) => setTimeout(r, 0));
  }
}

describe('AgentContext (028)', () => {
  let ctrl: HttpTestingController;
  let ctx: AgentContext;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(ProjectsStore).current.set({ id: 'p1', name: 'Aurora' } as Project);
    ctx = TestBed.inject(AgentContext);
    ctx.active.set(true);
  });

  it('panneau fermé : rien n’est lu', async () => {
    ctx.active.set(false);
    ctx.declare({ kind: 'STORY', sessionId: 's1' });
    await settle();
    ctrl.expectNone(() => true);
    ctx.active.set(true);
    await settle();
    ctrl.expectOne(() => true);
  });

  it('déclare, relit le libellé, puis efface seulement l’écran encore déclaré', async () => {
    ctx.declare({ kind: 'VERSION', sessionId: 's1', version: 3 });
    await settle();
    const req = ctrl.expectOne((r) => r.url === '/api/projects/p1/screen-context');
    expect(req.request.params.get('kind')).toBe('VERSION');
    expect(req.request.params.get('sessionId')).toBe('s1');
    expect(req.request.params.get('version')).toBe('3');
    req.flush({ kind: 'VERSION', ref: 's1@v3', label: 'Conflits, v3', outOfScope: false });
    await settle();
    expect(ctx.screen()).toEqual({ ref: { kind: 'VERSION', sessionId: 's1', version: 3 }, label: 'Conflits, v3' });

    // la page suivante déclare la sienne avant que la précédente ne parte
    ctx.declare({ kind: 'JIRA_ISSUE', key: 'AUR-9' });
    ctx.clear({ kind: 'VERSION', sessionId: 's1', version: 3 });
    expect(ctx.ref()).toEqual({ kind: 'JIRA_ISSUE', key: 'AUR-9' });
    await settle();
    ctrl.expectOne((r) => r.params.get('key') === 'AUR-9').flush({
      kind: 'JIRA_ISSUE',
      ref: 'AUR-9',
      label: 'Ticket AUR-9 · Avoirs (hors périmètre)',
      outOfScope: true,
    });
    await settle();
    expect(ctx.label()?.outOfScope).toBe(true);
    ctx.clear({ kind: 'JIRA_ISSUE', key: 'AUR-9' });
    expect(ctx.screen()).toBeNull();
  });

  it('retiré pour l’écran courant, remis à la déclaration suivante', async () => {
    ctx.declare({ kind: 'STORY', sessionId: 's1' });
    await settle();
    ctrl.expectOne(() => true).flush({ kind: 'STORY', ref: 's1', label: 'Story · Salles', outOfScope: false });
    await settle();
    ctx.withdraw();
    expect(ctx.screen()).toBeNull();
    ctx.restore();
    expect(ctx.screen()?.label).toBe('Story · Salles');
    ctx.withdraw();
    ctx.declare({ kind: 'STORY', sessionId: 's2' });
    expect(ctx.withdrawn()).toBe(false);
  });

  it('objet introuvable : aucun contexte', async () => {
    ctx.declare({ kind: 'STORY', sessionId: 'gone' });
    await settle();
    ctrl.expectOne(() => true).flush({ code: 'NOT_FOUND' }, { status: 404, statusText: 'Not Found' });
    await settle();
    expect(ctx.screen()).toBeNull();
  });
});
