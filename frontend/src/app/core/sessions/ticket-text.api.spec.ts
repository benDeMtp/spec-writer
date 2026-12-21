import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TicketTextApi } from './ticket-text.api';

describe('TicketTextApi (037)', () => {
  let api: TicketTextApi;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(TicketTextApi);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  it('lit le texte du ticket', async () => {
    const result = api.get('s 1');
    ctrl.expectOne({ method: 'GET', url: '/api/sessions/s%201/ticket-text' }).flush({ text: 't', hash: 'h' });
    expect(await result).toEqual({ text: 't', hash: 'h' });
  });

  it('envoie la saisie avec l’empreinte du texte de départ', async () => {
    const result = api.edit('s1', 'nouveau', 'h0');
    const req = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/ticket-text' });
    expect(req.request.body).toEqual({ text: 'nouveau', baseHash: 'h0' });
    req.flush({ text: 'nouveau', hash: 'h1' });
    expect((await result).hash).toBe('h1');
  });
});
