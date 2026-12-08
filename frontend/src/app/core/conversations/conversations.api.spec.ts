import { TestBed } from '@angular/core/testing';
import { TURN_STREAM } from './conversations.api';
import { TurnEvent } from './conversations.model';

/**
 * Comme le vrai EventSource : un événement nommé « error » envoyé par le serveur passe aussi par
 * `onerror`, gestionnaire inscrit sur le même type d'événement.
 */
class FakeEventSource extends EventTarget {
  static last: FakeEventSource;
  static readonly CLOSED = 2;
  readyState = 1;
  private handler: ((e: Event) => void) | null = null;
  constructor(readonly url: string) {
    super();
    FakeEventSource.last = this;
  }
  set onerror(h: ((e: Event) => void) | null) {
    this.handler = h;
    this.addEventListener('error', (e) => this.handler?.(e));
  }
  close(): void {
    this.readyState = FakeEventSource.CLOSED;
  }
  emit(name: string, data: object): void {
    this.dispatchEvent(new MessageEvent(name, { data: JSON.stringify(data) }));
  }
  drop(): void {
    this.readyState = FakeEventSource.CLOSED;
    this.dispatchEvent(new Event('error'));
  }
}

describe('TURN_STREAM', () => {
  let events: TurnEvent[];

  beforeEach(() => {
    events = [];
    vi.stubGlobal('EventSource', FakeEventSource);
    TestBed.inject(TURN_STREAM)('/api/conversations/c1/turns/t1/events', (e) => events.push(e));
  });

  afterEach(() => vi.unstubAllGlobals());

  it('rend l’erreur du serveur telle quelle, sans la croire perdue', () => {
    FakeEventSource.last.emit('error', { code: 'LLM_INVALID_OUTPUT', userMessage: 'Réessayez.' });

    expect(events.map((e) => e.type)).toEqual(['error']);
  });

  it('annonce le suivi perdu quand la connexion se ferme avant la fin', () => {
    FakeEventSource.last.emit('started', { at: '2026-12-08T13:11:15Z' });
    FakeEventSource.last.drop();

    expect(events.map((e) => e.type)).toEqual(['started', 'gone']);
  });

  it('ne dit plus rien après la fin du tour', () => {
    FakeEventSource.last.emit('done', {});
    FakeEventSource.last.drop();

    expect(events.map((e) => e.type)).toEqual(['done']);
  });
});
