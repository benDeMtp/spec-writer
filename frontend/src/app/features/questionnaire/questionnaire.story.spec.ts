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

  it('un ticket modifié dans Jira se reprend', async () => {
    await open(story({ ticketChanged: true }));
    expect(el.textContent).toContain('Le ticket a changé dans Jira depuis son import.');
    button(el, 'Reprendre le texte du ticket')!.click();
    await settle(fixture);
    ctrl
      .expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-text' })
      .flush(story({ ticketText: 'Nouveau texte', ticketChanged: false }));
    await settle(fixture);
    expect(el.textContent).not.toContain('Le ticket a changé');
    expect(el.querySelector('[aria-label="Texte du ticket"]')?.textContent).toContain('Nouveau texte');
  });

  it('028 : « Discuter avec l’IA » ouvre le panneau de l’agent sur la conversation de la story', async () => {
    await open(story());
    const openStory = vi.spyOn(TestBed.inject(AgentPanelStore), 'openStory').mockImplementation(() => undefined);
    button(el, "Discuter avec l'IA")!.click();
    expect(openStory).toHaveBeenCalledWith('s1');
    // la story affichée est le contexte de l'agent
    expect(TestBed.inject(AgentContext).ref()).toEqual({ kind: 'STORY', sessionId: 's1' });
  });

  it('une story déjà rédigée garde la page du questionnaire', async () => {
    await open(story({ written: true, latestVersion: 1, state: 'GENERATED' }));
    expect(el.querySelector('#story-title')).toBeNull();
  });
});
