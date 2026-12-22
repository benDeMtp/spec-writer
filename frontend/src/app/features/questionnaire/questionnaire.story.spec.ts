import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { AgentContext } from '../../core/agent/agent-context';
import { AgentPanelStore } from '../../core/agent/agent-panel.store';
import { provideRouter } from '@angular/router';
import { provideMarkdown } from 'ngx-markdown';
import { SessionDetail } from '../../core/sessions/sessions.model';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { QuestionnairePage } from './questionnaire.page';

/** 026 (US2, US3) : la story reprise telle quelle, pas encore rédigée. */
function story(over: Partial<SessionDetail> = {}): SessionDetail {
  return {
    id: 's1',
    projectId: 'p0',
    name: 'Conflits d’agenda',
    state: 'READY_TO_GENERATE',
    updatedAt: '2026-11-30T09:00:00Z',
    latestVersion: null,
    written: false,
    jiraKey: 'AUR-7',
    linkedTicket: {
      issueKey: 'AUR-7',
      issueUrl: 'https://jira.example/browse/AUR-7',
      syncState: 'IN_SYNC',
      linkedVersionNumber: 0,
    },
    origin: 'JIRA_IMPORT',
    readable: true,
    need: 'Début du texte',
    ticketText: 'Les commerciaux sont **alertés** d’un conflit.',
    ticketChanged: false,
    language: 'fr',
    progress: { answered: 0, skipped: 0, total: 0 },
    currentBatch: [],
    answeredQuestions: [],
    warnings: [],
    implementation: { status: 'DRAFT', implementedAt: null, evolvedFromSessionId: null },
    ...over,
  } as SessionDetail;
}

function ticketText(text: string) {
  return { text, hash: 'h0', syncState: 'IN_SYNC', editable: true, edits: [] };
}

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

function button(el: HTMLElement, label: string): HTMLButtonElement | undefined {
  return Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.trim() === label);
}

describe('QuestionnairePage : story non rédigée (026)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<QuestionnairePage>;
  let el: HTMLElement;
  let ensure: ReturnType<typeof vi.fn>;

  async function open(detail: SessionDetail): Promise<void> {
    fixture = TestBed.createComponent(QuestionnairePage);
    fixture.componentRef.setInput('id', 's1');
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1').flush(detail);
    await settle(fixture);
    if (detail.linkedTicket && detail.written === false) {
      // 037 : le texte du ticket est lu par son composant
      ctrl.expectOne({ method: 'GET', url: '/api/sessions/s1/ticket-text' }).flush(ticketText(detail.ticketText ?? ''));
      await settle(fixture);
    }
  }

  beforeEach(() => {
    ensure = vi.fn(async () => true);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideMarkdown(),
        { provide: ConsentGate, useValue: { ensure } },
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
  });

  it('montre le texte du ticket, son lien et l’absence de spécification', async () => {
    await open(story());
    expect(el.querySelector('#story-title')?.textContent).toBe('Pas encore de spécification rédigée');
    expect(el.querySelector('.ticket a')?.getAttribute('href')).toBe('https://jira.example/browse/AUR-7');
    expect(el.querySelector('[aria-label="Texte du ticket"]')?.textContent).toContain('alertés');
    expect(button(el, 'Rédiger la spécification')).toBeDefined();
    expect(el.querySelector('sw-progress')).toBeNull();
    expect(el.textContent).not.toContain('Questionnaire terminé');
    // pas de contrôle des tickets proches pour une story reprise
    ctrl.expectNone('/api/sessions/s1/related-issues');
  });

  it('« Rédiger la spécification » demande Copilot puis ouvre les premières questions', async () => {
    await open(story());
    button(el, 'Rédiger la spécification')!.click();
    await settle(fixture);
    expect(ensure).toHaveBeenCalledWith('COPILOT');
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/questioning' }).flush(
      story({
        state: 'QUESTIONING',
        progress: { answered: 0, skipped: 0, total: 1 },
        currentBatch: [
          {
            id: 'q1',
            theme: 'GOAL',
            label: 'Qui est alerté ?',
            rationale: 'Cadrer',
            suggestions: [],
            defaultValue: null,
            state: 'PENDING',
            answer: null,
          },
        ],
      }),
    );
    await settle(fixture);
    expect(el.querySelector('#story-title')).toBeNull();
    expect(el.textContent).toContain('Qui est alerté ?');
    expect(button(el, 'Terminer le questionnaire')).toBeDefined();
  });

  it('un ticket modifié dans Jira se reprend (035 : bandeau avec le diff)', async () => {
    await open(story());
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-change/check' }).flush(
      { issueKey: 'AUR-7', pending: true, changedAt: '2026-12-18T10:00:00Z', referenceKnown: true,
        diff: '--- Référence\n+++ Jira\n@@ -1 +1 @@\n-ancien\n+nouveau', jiraText: '# x', localAhead: false },
    );
    await settle(fixture);
    expect(el.querySelector('#ticket-change-title')?.textContent).toContain('Le ticket AUR-7 a changé dans Jira');
    expect(el.querySelector('sw-unified-diff')?.textContent).toContain('nouveau');
    button(el, 'Reprendre le texte Jira')!.click();
    await settle(fixture);
    ctrl
      .expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-text' })
      .flush(story({ ticketText: 'Nouveau texte', ticketChanged: false }));
    await settle(fixture);
    ctrl.expectOne({ method: 'GET', url: '/api/sessions/s1/ticket-text' }).flush(ticketText('Nouveau texte'));
    await settle(fixture);
    ctrl.expectOne({ method: 'GET', url: '/api/sessions/s1/ticket-change' }).flush({
      issueKey: 'AUR-7', pending: false, changedAt: null, referenceKnown: true, diff: null, jiraText: null,
      localAhead: false,
    });
    await settle(fixture);
    expect(el.querySelector('#ticket-change-title')).toBeNull();
    expect(el.querySelector('[aria-label="Texte du ticket"]')?.textContent).toContain('Nouveau texte');
  });

  it('035 : « Je les intègre moi-même » retire le bandeau sans toucher au texte', async () => {
    await open(story());
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-change/check' }).flush(
      { issueKey: 'AUR-7', pending: true, changedAt: '2026-12-18T10:00:00Z', referenceKnown: true,
        diff: '--- Référence\n+++ Jira\n@@ -1 +1 @@\n-ancien\n+nouveau', jiraText: '# x', localAhead: false },
    );
    await settle(fixture);
    button(el, 'Je les intègre moi-même')!.click();
    await settle(fixture);
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-change/integrate' }).flush({
      issueKey: 'AUR-7', pending: false, changedAt: null, referenceKnown: true, diff: null, jiraText: null,
      localAhead: false,
    });
    await settle(fixture);
    ctrl.expectOne({ method: 'GET', url: '/api/sessions/s1' }).flush(story());
    await settle(fixture);
    expect(el.querySelector('#ticket-change-title')).toBeNull();
    ctrl.expectNone({ method: 'POST', url: '/api/sessions/s1/ticket-text' });
  });

  it('035 : rédiger sur un ticket modifié demande confirmation', async () => {
    await open(story());
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-change/check' }).flush(
      { issueKey: 'AUR-7', pending: true, changedAt: '2026-12-18T10:00:00Z', referenceKnown: true,
        diff: '--- Référence\n+++ Jira\n@@ -1 +1 @@\n-ancien\n+nouveau', jiraText: '# x', localAhead: false },
    );
    await settle(fixture);
    button(el, 'Rédiger la spécification')!.click();
    await settle(fixture);
    const dialog = document.querySelector('sw-ticket-change-confirm')!;
    expect(dialog.textContent).toContain('Le ticket AUR-7 a changé dans Jira');
    const labels = Array.from(dialog.querySelectorAll('button')).map((b) => b.textContent?.trim());
    expect(labels).toEqual(['Annuler', 'Générer quand même', 'Voir les changements']);
    (Array.from(dialog.querySelectorAll('button')).find((b) => b.textContent?.includes('Voir'))!).click();
    await settle(fixture);
    expect(ensure).not.toHaveBeenCalled();
    ctrl.expectNone('/api/sessions/s1/questioning');
  });

  it('028 : « Discuter avec l’IA » ouvre le panneau de l’agent sur la conversation de la story', async () => {
    await open(story());
    const openStory = vi.spyOn(TestBed.inject(AgentPanelStore), 'openStory').mockImplementation(() => undefined);
    button(el, "Discuter avec l'IA")!.click();
    expect(openStory).toHaveBeenCalledWith('s1');
    // la story affichée est le contexte de l'agent
    expect(TestBed.inject(AgentContext).ref()).toEqual({ kind: 'STORY', sessionId: 's1' });
  });

  it('037 : la story accueille la discussion, dont la retouche proposée se relit sur la fiche', async () => {
    await open(story());
    const agent = TestBed.inject(AgentPanelStore);
    expect(agent.host()).toEqual(
      expect.objectContaining({ sessionId: 's1', displayedVersion: 0, reviewing: false }),
    );
    agent.ticketProposal.set({ sessionId: 's1', id: 'p1' });
    await settle(fixture);
    expect(agent.ticketProposal()).toBeNull();
    ctrl.expectOne('/api/sessions/s1/ticket-text/proposals/p1').flush({
      id: 'p1',
      text: 'Texte retouché',
      unifiedDiff: '--- a\n+++ b',
      summary: 'Ajout',
      stale: false,
      origin: 'DISCUSSION',
    });
    await settle(fixture);
    expect(el.querySelector('[aria-label="Proposition de l’IA"]')).not.toBeNull();
    expect(agent.host()?.reviewing).toBe(true);
    fixture.destroy();
    expect(agent.host()).toBeNull();
  });

  it('037 : une story implémentée n’accueille pas de retouche par la discussion', async () => {
    await open(story({ implementation: { status: 'IMPLEMENTED', implementedAt: 'x', evolvedFromSessionId: null } }));
    expect(TestBed.inject(AgentPanelStore).host()).toBeNull();
  });

  it('une story déjà rédigée garde la page du questionnaire', async () => {
    await open(story({ written: true, latestVersion: 1, state: 'GENERATED' }));
    expect(el.querySelector('#story-title')).toBeNull();
  });
});
