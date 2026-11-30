import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { Router, provideRouter } from '@angular/router';
import { AgentContext } from '../../core/agent/agent-context';
import { AgentPanelStore } from '../../core/agent/agent-panel.store';
import { TURN_STREAM } from '../../core/conversations/conversations.api';
import { Project } from '../../core/projects/projects.model';
import { ProjectsStore } from '../../core/projects/projects.store';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { AgentPanelComponent } from './agent-panel.component';

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 4; i++) {
    await new Promise((r) => setTimeout(r, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

function detail(id: string, messages: object[] = []): object {
  return {
    id,
    projectId: 'p1',
    name: 'Avoirs',
    createdAt: '2026-11-30T09:00:00Z',
    updatedAt: '2026-11-30T09:00:00Z',
    specification: null,
    messages,
    sessions: [],
    memoryUntil: null,
  };
}

describe('AgentPanelComponent (028)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<AgentPanelComponent>;
  let el: HTMLElement;
  let store: AgentPanelStore;
  let context: AgentContext;

  beforeEach(() => {
    localStorage.removeItem('sw.agentPanelOpen');
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: ConsentGate, useValue: { ensure: async () => true } },
        { provide: TURN_STREAM, useValue: () => ({ close: () => undefined }) },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(ProjectsStore).current.set({ id: 'p1', name: 'Aurora' } as Project);
    store = TestBed.inject(AgentPanelStore);
    context = TestBed.inject(AgentContext);
    store.show();
  });

  async function open(): Promise<void> {
    fixture = TestBed.createComponent(AgentPanelComponent);
    el = fixture.nativeElement;
    fixture.detectChanges();
    await settle(fixture);
  }

  it('sans objet à l’écran : le projet, la dernière conversation libre et son fil', async () => {
    await open();
    ctrl.expectOne('/api/projects/p1/conversations').flush([
      { id: 'c1', projectId: 'p1', name: 'Avoirs', createdAt: 'x', updatedAt: '2026-11-30T09:00:00Z', specification: null },
    ]);
    await settle(fixture);
    ctrl.expectOne('/api/conversations/c1').flush(
      detail('c1', [
        {
          id: 'm1',
          ordinal: 1,
          role: 'USER',
          text: 'Que dit cette version ?',
          state: 'COMPLETE',
          historyTruncated: false,
          createdAt: 'x',
          steps: [],
          sources: [],
          context: { kind: 'VERSION', ref: 's1@v3', label: 'Conflits, v3' },
        },
      ]),
    );
    await settle(fixture);
    expect(el.querySelector('h2')?.textContent).toContain('Avoirs');
    expect(el.querySelector('[data-testid="agent-context"]')?.textContent).toContain('projet Aurora');
    // la question garde le contexte avec lequel elle est partie
    expect(el.querySelector('.question .seen')?.textContent).toContain('Conflits, v3');
  });

  it('contexte de l’écran affiché, retiré puis remis ; la question part avec', async () => {
    context.declare({ kind: 'JIRA_ISSUE', key: 'AUR-9' });
    await open();
    ctrl.expectOne((r) => r.url.endsWith('/screen-context')).flush({
      kind: 'JIRA_ISSUE',
      ref: 'AUR-9',
      label: 'Ticket AUR-9 · Avoirs',
      outOfScope: false,
    });
    ctrl.expectOne('/api/projects/p1/conversations').flush([]);
    await settle(fixture);
    const line = () => el.querySelector('[data-testid="agent-context"]')!;
    expect(line().textContent).toContain('L’agent voit : Ticket AUR-9 · Avoirs');
    (line().querySelector('button') as HTMLButtonElement).click();
    await settle(fixture);
    expect(line().textContent).toContain('Sans contexte');
    (line().querySelector('button') as HTMLButtonElement).click();
    await settle(fixture);

    const area = el.querySelector('textarea')!;
    area.value = 'Ce ticket est-il clair ?';
    area.dispatchEvent(new Event('input'));
    area.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
    await settle(fixture);
    ctrl.expectOne({ method: 'POST', url: '/api/projects/p1/conversations' }).flush({
      id: 'c9',
      projectId: 'p1',
      name: 'Nouvelle conversation',
      createdAt: 'x',
      updatedAt: 'x',
    });
    await settle(fixture);
    const sent = ctrl.expectOne('/api/conversations/c9/messages');
    expect(sent.request.body).toEqual({ text: 'Ce ticket est-il clair ?', context: { kind: 'JIRA_ISSUE', key: 'AUR-9' } });
    sent.flush({ userMessageId: 'q1', turnId: 't1' });
    await settle(fixture);
    expect(el.querySelector('.question .seen')?.textContent).toContain('Ticket AUR-9 · Avoirs');
    // la conversation créée au premier envoi n'est pas relue : le fil la suit déjà
    ctrl.expectNone('/api/conversations/c9');
  });

  it('Échap ferme le panneau ; « Agrandir » mène à la vue plein écran', async () => {
    store.select('c1');
    await open();
    ctrl.match('/api/conversations/c1').forEach((r) => r.flush(detail('c1')));
    await settle(fixture);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === 'Agrandir')!.click();
    expect(navigate).toHaveBeenCalledWith(['/conversations', 'c1']);
    el.querySelector('h2')!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    expect(store.open()).toBe(false);
  });

  it('historique : une conversation choisie s’ouvre dans le panneau', async () => {
    store.select('c1');
    await open();
    ctrl.match('/api/conversations/c1').forEach((r) => r.flush(detail('c1')));
    Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === 'Historique')!.click();
    await settle(fixture);
    const list = [
      { id: 'c1', projectId: 'p1', name: 'Avoirs', createdAt: 'x', updatedAt: 'x', specification: null },
      {
        id: 'c2',
        projectId: 'p1',
        name: 'Story : Salles',
        createdAt: 'x',
        updatedAt: 'x',
        specification: { sessionId: 's2', name: 'Salles' },
      },
    ];
    ctrl.match('/api/projects/p1/conversations').forEach((r) => r.flush(list));
    await settle(fixture);
    expect(el.querySelector('#agent-history')?.textContent).toContain('Story : Salles');
    (Array.from(el.querySelectorAll('#agent-history a')).find((a) => a.textContent?.includes('Story : Salles')) as HTMLElement).click();
    await settle(fixture);
    expect(store.conversationId()).toBe('c2');
    expect(store.story()).toBe('s2');
    ctrl.expectOne('/api/conversations/c2').flush(detail('c2'));
  });
});
