import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter } from '@angular/router';
import { provideMarkdown } from 'ngx-markdown';
import { TURN_STREAM } from '../../core/conversations/conversations.api';
import { ConversationMessage, TurnEvent } from '../../core/conversations/conversations.model';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { MENTION_DELAYS } from '../../shared/ui/mention.directive';
import { StoryNatureStore } from '../../core/sessions/story-nature.store';
import { DiscussionPanelComponent } from './discussion-panel.component';

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

function message(
  id: string,
  ordinal: number,
  role: 'USER' | 'AGENT',
  state: 'COMPLETE' | 'RUNNING' = 'COMPLETE',
): ConversationMessage {
  return {
    id,
    ordinal,
    role,
    text: role === 'USER' ? 'Qui émet l’avoir ?' : 'Le service comptable.',
    state,
    historyTruncated: false,
    createdAt: 'x',
    steps: [],
    sources: [],
    specificationVersion: role === 'AGENT' ? 3 : null,
  };
}

function detail(id: string, messages: ConversationMessage[]) {
  return {
    id,
    projectId: 'p1',
    name: 'Discussion : Avoirs',
    createdAt: 'x',
    updatedAt: 'x',
    sessions: [],
    memoryUntil: null,
    specification: { sessionId: 's1', name: 'Avoirs' },
    messages,
  };
}

describe('DiscussionPanelComponent', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<DiscussionPanelComponent>;
  let el: HTMLElement;
  let opened: string[];
  let listeners: ((e: TurnEvent) => void)[];

  beforeEach(() => {
    opened = [];
    listeners = [];
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideMarkdown(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        { provide: MENTION_DELAYS, useValue: { suggest: 0, resolve: 0 } },
        { provide: ConsentGate, useValue: { ensure: async () => true } },
        {
          provide: TURN_STREAM,
          useValue: (url: string, onEvent: (e: TurnEvent) => void) => {
            opened.push(url);
            listeners.push(onEvent);
            return { close: () => undefined };
          },
        },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DiscussionPanelComponent);
    fixture.componentRef.setInput('sessionId', 's1');
    fixture.componentRef.setInput('projectId', 'p1');
    fixture.componentRef.setInput('displayedVersion', 3);
    el = fixture.nativeElement;
    document.body.appendChild(el);
  });

  afterEach(() => el.remove());

  async function answer(
    conversationId: string,
    version: number,
    messages: ConversationMessage[],
    fresh = false,
  ) {
    const open = ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/discussion' });
    expect(open.request.body).toEqual({ fresh });
    open.flush({ conversationId, specificationName: 'Avoirs', version });
    await settle(fixture);
    ctrl.expectOne(`/api/conversations/${conversationId}`).flush(detail(conversationId, messages));
    await settle(fixture);
    ctrl.match((r) => r.url.includes('/attachments')).forEach((r) => r.flush([]));
    await settle(fixture);
  }

  it('reprend la discussion de la spécification, avec son contexte, et place le focus sur la saisie', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT')]);

    expect(el.textContent).toContain('Contexte : Avoirs, version 3');
    expect(el.querySelector('.older')).toBeNull();
    expect(el.textContent).toContain('Le service comptable.');
    expect(el.textContent).toContain('Contexte : version 3 de la spécification');
    expect(document.activeElement?.id).toBe('composer-text');
  });

  it('signale qu’une version plus ancienne est affichée', async () => {
    fixture.componentRef.setInput('displayedVersion', 2);
    await settle(fixture);
    await answer('c1', 3, []);

    expect(el.querySelector('.older')?.textContent).toContain(
      'Vous consultez la version 2. La discussion porte sur la version 3, la plus récente.',
    );
  });

  it('« Nouvelle discussion » repart d’un fil vide', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT')]);

    const fresh = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Nouvelle discussion'),
    )!;
    fresh.click();
    await settle(fixture);
    await answer('c2', 3, [], true);

    expect(el.textContent).not.toContain('Le service comptable.');
    expect(el.querySelector('.announce')?.textContent).toContain('Nouvelle discussion ouverte.');
  });

  it('reprend le suivi d’une réponse encore en cours', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT', 'RUNNING')]);

    expect(opened).toEqual(['/api/conversations/c1/turns/a1/events']);
  });

  it('dit pourquoi la discussion n’a pas pu s’ouvrir', async () => {
    await settle(fixture);
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/discussion' }).flush(
      {
        code: 'SPECIFICATION_LOCKED',
        userMessage: 'Cette spécification est implémentée : elle ne se discute plus.',
      },
      { status: 409, statusText: 'Conflict' },
    );
    await settle(fixture);

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('elle ne se discute plus');
  });

  function button(label: string): HTMLButtonElement {
    return Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;
  }

  it('« Proposer une nouvelle version » attend une discussion, puis suit la rédaction jusqu’à la relecture', async () => {
    await settle(fixture);
    await answer('c1', 3, []);
    expect(button('Proposer une nouvelle version').disabled).toBe(true);
    expect(el.querySelector('#propose-hint')?.textContent).toContain('Discutez d’abord');

    fixture.componentInstance['messages'].set([
      message('u1', 1, 'USER'),
      message('a1', 2, 'AGENT'),
    ]);
    await settle(fixture);
    const proposed: unknown[] = [];
    fixture.componentInstance.proposed.subscribe((p) => proposed.push(p));
    const drafting: boolean[] = [];
    fixture.componentInstance.drafting.subscribe((d) => drafting.push(d));
    button('Proposer une nouvelle version').click();
    await settle(fixture);
    ctrl.expectOne({ method: 'POST', url: '/api/conversations/c1/proposals/candidates' }).flush({
      changes: [
        { text: 'Ajouter l’annulation', origin: 'USER' },
        { text: 'Ajouter un délai de rétractation', origin: 'AGENT' },
      ],
    });
    await settle(fixture);
    const boxes = Array.from(el.querySelectorAll<HTMLInputElement>('sw-change-picker input'));
    expect(boxes.map((b) => b.checked)).toEqual([true, true]);
    expect(el.querySelector('sw-change-picker')?.textContent).toContain('dit par vous');
    expect(el.querySelector('sw-change-picker')?.textContent).toContain('proposé par l’agent');
    expect(document.activeElement).toBe(boxes[0]);
    expect(button('Proposer une nouvelle version').disabled).toBe(true);
    boxes[1].click();
    const other = el.querySelector<HTMLTextAreaElement>('#other-change')!;
    other.value = '- Notifier le client\n\n';
    other.dispatchEvent(new Event('input'));
    await settle(fixture);
    button('Rédiger la version').click();
    await settle(fixture);
    const start = ctrl.expectOne({ method: 'POST', url: '/api/conversations/c1/proposals' });
    expect(start.request.body).toEqual({ changes: ['Ajouter l’annulation', 'Notifier le client'] });
    start.flush({
      turnId: 't9',
      message: {
        ...message('u2', 3, 'USER'),
        text: 'Changements retenus pour la nouvelle version :\n- Ajouter l’annulation',
        steps: undefined,
        sources: undefined,
      },
    });
    await settle(fixture);

    expect(el.querySelector('sw-change-picker')).toBeNull();
    expect(el.textContent).toContain('Changements retenus pour la nouvelle version');
    expect(opened).toContain('/api/conversations/c1/turns/t9/events');
    const send = listeners.at(-1)!;
    send({ type: 'started', at: '2026-11-11T09:00:00Z' });
    send({ type: 'stage', stage: 'REVISE' });
    send({ type: 'reasoning', text: 'Je reprends l’annulation établie.' });
    await settle(fixture);
    expect(el.querySelector('.thinking .activity')?.textContent).toBe(
      'L’agent rédige une nouvelle version',
    );
    expect(el.querySelector('.thinking')?.textContent).toContain(
      'Je reprends l’annulation établie.',
    );
    expect(button('Proposer une nouvelle version').disabled).toBe(true);
    // fermer perdrait la rédaction : « Fermer » attend qu'elle soit finie
    expect(button('Fermer').disabled).toBe(true);
    expect(el.querySelector('#drafting-hint')?.textContent).toContain('quand elle sera prête');
    expect(drafting).toEqual([true]);

    send({
      type: 'done',
      state: 'COMPLETE',
      historyTruncated: false,
      durationMs: 20,
      proposalId: 'p1',
    });
    await settle(fixture);
    ctrl
      .expectOne('/api/sessions/s1/proposals/p1')
      .flush({ proposalId: 'p1', baseVersion: 3, proposed: { title: 'Avoirs' }, unifiedDiff: '' });
    await settle(fixture);

    expect(proposed).toHaveLength(1);
    expect(el.querySelector('.thinking')).toBeNull();
    expect(button('Fermer').disabled).toBe(false);
    expect(drafting).toEqual([true, false]);
    // pendant la relecture, aucune autre proposition
    fixture.componentRef.setInput('reviewing', true);
    await settle(fixture);
    expect(el.querySelector('#propose-hint')?.textContent).toContain('attend votre relecture');
  });

  async function confirmOne() {
    button('Proposer une nouvelle version').click();
    await settle(fixture);
    ctrl
      .expectOne({ method: 'POST', url: '/api/conversations/c1/proposals/candidates' })
      .flush({ changes: [{ text: 'Ajouter l’annulation', origin: 'USER' }] });
    await settle(fixture);
    button('Rédiger la version').click();
    await settle(fixture);
    ctrl
      .expectOne({ method: 'POST', url: '/api/conversations/c1/proposals' })
      .flush({ turnId: 't9', message: null });
    await settle(fixture);
  }

  it('suit la rédaction lancée par la révision d’une séance (021)', async () => {
    fixture.componentRef.setInput('turn', 't9');
    const drafting: boolean[] = [];
    fixture.componentInstance.drafting.subscribe((d) => drafting.push(d));
    const proposed: unknown[] = [];
    fixture.componentInstance.proposed.subscribe((p) => proposed.push(p));
    fixture.detectChanges();
    await answer('c1', 3, [message('m1', 1, 'USER')]);
    expect(opened).toContain('/api/conversations/c1/turns/t9/events');
    expect(drafting).toEqual([true]);
    expect(el.querySelector('.thinking')).not.toBeNull();
    listeners.at(-1)!({ type: 'done', state: 'COMPLETE', historyTruncated: false, durationMs: 20, proposalId: 'p9' });
    await settle(fixture);
    ctrl
      .expectOne('/api/sessions/s1/proposals/p9')
      .flush({ proposalId: 'p9', baseVersion: 3, proposed: { title: 'Avoirs' }, unifiedDiff: '' });
    await settle(fixture);
    expect(proposed).toHaveLength(1);
    expect(drafting).toEqual([true, false]);
  });

  it('sans changement relevé, seul le champ libre est proposé ; Échap annule', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT')]);

    button('Proposer une nouvelle version').click();
    await settle(fixture);
    ctrl
      .expectOne({ method: 'POST', url: '/api/conversations/c1/proposals/candidates' })
      .flush({ changes: [] });
    await settle(fixture);

    const picker = el.querySelector('sw-change-picker')!;
    expect(picker.querySelectorAll('input[type="checkbox"]')).toHaveLength(0);
    expect(picker.textContent).toContain('L’agent n’a relevé aucun changement');
    expect(document.activeElement?.id).toBe('other-change');
    expect(button('Rédiger la version').disabled).toBe(true);
    expect(picker.textContent).toContain('Cochez ou décrivez au moins un changement.');

    document.activeElement!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await settle(fixture);
    expect(el.querySelector('sw-change-picker')).toBeNull();
    expect(document.activeElement).toBe(button('Proposer une nouvelle version'));
    ctrl.expectNone({ method: 'POST', url: '/api/conversations/c1/proposals' });
  });

  it('dit quand la discussion n’a établi aucun changement, et pourquoi', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT')]);

    await confirmOne();
    listeners.at(-1)!({
      type: 'done',
      state: 'COMPLETE',
      historyTruncated: false,
      durationMs: 20,
      unchanged: true,
      reason: 'La discussion n’a posé que des questions',
    });
    await settle(fixture);

    expect(el.querySelector('.unchanged')?.textContent).toContain(
      // la raison du modèle reçoit son point final avant la phrase suivante
      'Aucun changement établi par la discussion : La discussion n’a posé que des questions. Précisez',
    );
    expect(button('Proposer une nouvelle version').disabled).toBe(false);
  });

  it('une rédaction en échec est annoncée', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT')]);

    await confirmOne();
    listeners.at(-1)!({
      type: 'error',
      code: 'LLM_INVALID_OUTPUT',
      userMessage: 'La réponse de l’IA était inexploitable. Réessayez.',
    });
    await settle(fixture);

    const alert = el.querySelector('[data-testid="discussion-problem"]')!;
    expect(alert.getAttribute('role')).toBe('alert');
    expect(alert.textContent).toContain('La nouvelle version n’a pas pu être rédigée. La réponse de l’IA était inexploitable.');
    // l'échec s'affiche au-dessus de la saisie, là où l'action a été lancée, sans renvoi au journal
    expect(alert.closest('[swComposerTop]')).not.toBeNull();
    expect(alert.querySelector('a[href="/journal"]')).toBeNull();
    expect(button('Proposer une nouvelle version').disabled).toBe(false);
  });

  it('030 : une story fonctionnelle sans use case propose de la passer en technique, puis de réessayer', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT')]);

    await confirmOne();
    listeners.at(-1)!({
      type: 'error',
      code: 'USE_CASE_REQUIRED',
      userMessage: 'Une story fonctionnelle garde au moins un use case. Passez-la en story technique pour une spécification sans use case.',
    });
    await settle(fixture);

    const alert = el.querySelector('[data-testid="discussion-problem"]')!;
    expect(alert.textContent).toContain('Une story fonctionnelle garde au moins un use case.');
    button('Passer en story technique').click();
    await settle(fixture);
    const put = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/nature' });
    expect(put.request.body).toEqual({ nature: 'TECHNICAL' });
    put.flush({ id: 's1', nature: 'TECHNICAL' });
    await settle(fixture);

    expect(TestBed.inject(StoryNatureStore).changed()).toEqual({ sessionId: 's1', nature: 'TECHNICAL' });
    expect(el.querySelector('[data-testid="discussion-problem"]')?.textContent).toContain(
      'La story est maintenant technique. Réessayez la rédaction.',
    );
    expect([...el.querySelectorAll('button')].some((b) => b.textContent?.includes('Passer en story technique'))).toBe(
      false,
    );
    button('Réessayer').click();
    await settle(fixture);
    ctrl.expectOne({ method: 'POST', url: '/api/conversations/c1/proposals' }).flush({ turnId: 't11', message: null });
    await settle(fixture);
  });

  it('une erreur inattendue renvoie au journal', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT')]);

    await confirmOne();
    listeners.at(-1)!({ type: 'error', code: 'INTERNAL_ERROR', userMessage: 'Une erreur inattendue est survenue, réessayez.' });
    await settle(fixture);

    const alert = el.querySelector('[data-testid="discussion-problem"]')!;
    expect(alert.textContent).toContain('Une erreur inattendue est survenue');
    expect(alert.querySelector('a[href="/journal"]')).not.toBeNull();
  });

  it('un suivi perdu le dit, et « Réessayer » relance la rédaction des mêmes changements', async () => {
    await settle(fixture);
    await answer('c1', 3, [message('u1', 1, 'USER'), message('a1', 2, 'AGENT')]);

    await confirmOne();
    listeners.at(-1)!({ type: 'gone' });
    await settle(fixture);

    const alert = el.querySelector('[data-testid="discussion-problem"]')!;
    expect(alert.textContent).toContain('Le suivi de la rédaction a été perdu');
    expect(button('Proposer une nouvelle version').disabled).toBe(false);
    button('Réessayer').click();
    await settle(fixture);
    const again = ctrl.expectOne({ method: 'POST', url: '/api/conversations/c1/proposals' });
    expect(again.request.body).toEqual({ changes: ['Ajouter l’annulation'] });
    again.flush({ turnId: 't10', message: null });
    await settle(fixture);
    expect(opened.at(-1)).toBe('/api/conversations/c1/turns/t10/events');
    expect(el.querySelector('[data-testid="discussion-problem"]')).toBeNull();
  });

  it('après une rédaction lancée par une séance, « Réessayer » relève de nouveau les changements', async () => {
    fixture.componentRef.setInput('turn', 't9');
    fixture.detectChanges();
    await answer('c1', 3, [message('m1', 1, 'USER')]);
    listeners.at(-1)!({ type: 'error', code: 'LLM_UNAVAILABLE', userMessage: 'Le service d’IA ne répond pas.' });
    await settle(fixture);

    button('Réessayer').click();
    await settle(fixture);
    ctrl.expectOne({ method: 'POST', url: '/api/conversations/c1/proposals/candidates' }).flush({ changes: [] });
    await settle(fixture);
  });

  it('037 : sur une story pas encore rédigée, propose une retouche du texte du ticket', async () => {
    fixture.componentRef.setInput('displayedVersion', 0);
    fixture.componentRef.setInput('turn', 't7');
    const proposed: unknown[] = [];
    fixture.componentInstance.proposed.subscribe((p) => proposed.push(p));
    const ticket: string[] = [];
    fixture.componentInstance.ticketProposed.subscribe((id) => ticket.push(id));
    fixture.detectChanges();
    await answer('c1', 0, [message('m1', 1, 'USER')]);
    expect(el.textContent).toContain('Proposer une retouche du texte');
    expect(el.textContent).not.toContain('Proposer une nouvelle version');
    expect(el.textContent).not.toContain('version 0');
    listeners.at(-1)!({
      type: 'done',
      state: 'COMPLETE',
      historyTruncated: false,
      durationMs: 20,
      proposalId: 'p7',
      proposalKind: 'TICKET_TEXT',
    });
    await settle(fixture);
    ctrl.expectNone('/api/sessions/s1/proposals/p7');
    expect(proposed).toHaveLength(0);
    expect(ticket).toEqual(['p7']);
  });
});
