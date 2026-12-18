import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter } from '@angular/router';
import { provideMarkdown } from 'ngx-markdown';
import { Implementation, SessionDetail } from '../../core/sessions/sessions.model';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { QuestionnairePage } from './questionnaire.page';

/** 032 : statut d'implémentation d'une story pas encore rédigée. */
const IMPLEMENTED: Implementation = {
  status: 'IMPLEMENTED',
  implementedAt: '2026-11-02T10:00:00Z',
  evolvedFromSessionId: null,
};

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
    ticketText: 'Les commerciaux sont alertés d’un conflit.',
    ticketChanged: true,
    language: 'fr',
    progress: { answered: 0, skipped: 0, total: 0 },
    currentBatch: [],
    answeredQuestions: [],
    warnings: [],
    implementation: { status: 'DRAFT', implementedAt: null, evolvedFromSessionId: null },
    ...over,
  } as SessionDetail;
}

function questioning(over: Partial<SessionDetail> = {}): SessionDetail {
  return story({
    state: 'QUESTIONING',
    ticketChanged: false,
    progress: { answered: 0, skipped: 0, total: 1 },
    currentBatch: [
      {
        id: 'q1',
        theme: 'GOAL',
        label: 'Qui est alerté ?',
        rationale: 'Cadrer',
        suggestions: ['Les commerciaux'],
        defaultValue: null,
        state: 'PENDING',
        answer: null,
      },
    ],
    ...over,
  });
}

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

function button(el: HTMLElement, label: string): HTMLButtonElement | undefined {
  return Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find(
    (b) => b.textContent?.trim() === label,
  );
}

describe('QuestionnairePage : statut d’une story pas encore rédigée (032)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<QuestionnairePage>;
  let el: HTMLElement;

  async function open(detail: SessionDetail, tasksTotal = 0): Promise<void> {
    fixture = TestBed.createComponent(QuestionnairePage);
    fixture.componentRef.setInput('id', 's1');
    el = fixture.nativeElement;
    document.body.appendChild(el);
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1').flush(detail);
    await settle(fixture);
    ctrl.match('/api/sessions/s1/tasks').forEach((r) =>
      r.flush({ progress: { done: 0, total: tasksTotal }, tasks: [] }),
    );
    await settle(fixture);
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideMarkdown(),
        { provide: ConsentGate, useValue: { ensure: async () => true } },
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => el?.remove());

  async function choose(label: string): Promise<void> {
    (el.querySelector('sw-implementation-status .mat-mdc-select-trigger') as HTMLElement).click();
    await settle(fixture);
    Array.from(document.querySelectorAll<HTMLElement>('mat-option'))
      .find((o) => o.textContent?.includes(label))!
      .click();
    await settle(fixture);
  }

  it('montre le statut avant l’invitation à rédiger', async () => {
    await open(story());
    const selector = el.querySelector('sw-implementation-status');
    expect(selector?.textContent).toContain("Statut d'implémentation");
    expect(selector?.textContent).toContain('Brouillon');
    const title = el.querySelector('#story-title')!;
    expect(selector!.compareDocumentPosition(title) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('« implémentée » verrouille la rédaction et la reprise du ticket, puis s’annonce', async () => {
    await open(story());
    // 035 : le ticket lié est relu à l'ouverture ; changé, le bandeau propose de le reprendre
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-change/check' }).flush(
      { issueKey: 'AUR-7', pending: true, changedAt: '2026-12-18T10:00:00Z', referenceKnown: true,
        diff: '--- Référence\n+++ Jira\n@@ -1 +1 @@\n-ancien\n+nouveau', jiraText: '# x', localAhead: false },
    );
    await settle(fixture);
    expect(button(el, 'Rédiger la spécification')!.disabled).toBe(false);
    expect(button(el, 'Reprendre le texte Jira')!.disabled).toBe(false);
    await choose('Implémentée');
    ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/status' }).flush(IMPLEMENTED);
    await settle(fixture);
    expect(button(el, 'Rédiger la spécification')!.disabled).toBe(true);
    expect(button(el, 'Reprendre le texte Jira')!.disabled).toBe(true);
    expect(el.querySelector('#locked-reason')?.textContent).toMatch(/Implémentée le 2 \S+ 2026/);
    expect(el.querySelector('.status-announce')?.textContent).toContain('Statut : Implémentée.');
    // 028 : la conversation reste ouverte
    expect(button(el, "Discuter avec l'IA")!.disabled).toBe(false);
  });

  it('questionnaire en cours : le statut se change aussi, et les réponses se ferment', async () => {
    await open(questioning());
    expect(el.querySelector('sw-implementation-status')).not.toBeNull();
    await choose('Implémentée');
    ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/status' }).flush(IMPLEMENTED);
    await settle(fixture);
    expect(button(el, 'Terminer le questionnaire')?.disabled ?? true).toBe(true);
    expect(el.querySelector('#locked-reason')).not.toBeNull();
  });

  it('tâches suivies : « En cours » et « Implémentée » indisponibles', async () => {
    await open(story(), 2);
    expect(el.querySelector('sw-implementation-status .hint')?.textContent).toContain(
      'suivent l’avancement des tâches',
    );
  });

  it('les tâches illisibles ne bloquent pas le statut', async () => {
    fixture = TestBed.createComponent(QuestionnairePage);
    fixture.componentRef.setInput('id', 's1');
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1').flush(story());
    await settle(fixture);
    ctrl
      .expectOne('/api/sessions/s1/tasks')
      .flush({ code: 'NOT_FOUND' }, { status: 404, statusText: 'Not Found' });
    await settle(fixture);
    expect(el.querySelector('sw-implementation-status .hint')).toBeNull();
    expect(el.querySelector('sw-implementation-status')).not.toBeNull();
  });
});
