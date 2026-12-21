import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { provideMarkdown } from 'ngx-markdown';
import { TicketText } from '../../core/sessions/ticket-text.api';
import { TicketTextComponent } from './ticket-text.component';

/** 037 (US3) : texte du ticket d'une story pas encore rédigée, retouché à la main. */
function view(over: Partial<TicketText> = {}): TicketText {
  return { text: 'Les commerciaux sont **alertés**.', hash: 'h0', syncState: 'IN_SYNC', editable: true, edits: [], ...over };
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

describe('TicketTextComponent (037)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<TicketTextComponent>;
  let el: HTMLElement;

  async function open(v: TicketText, locked = false): Promise<void> {
    fixture = TestBed.createComponent(TicketTextComponent);
    fixture.componentRef.setInput('sessionId', 's1');
    fixture.componentRef.setInput('locked', locked);
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1/ticket-text').flush(v);
    await settle(fixture);
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideMarkdown(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  it('affiche le texte du ticket, sans mention quand il est à jour', async () => {
    await open(view());
    expect(el.querySelector('article')?.textContent).toContain('alertés');
    expect(el.textContent).not.toContain('pas encore envoyé dans Jira');
  });

  it('dit qu’un texte retouché n’est pas encore envoyé', async () => {
    await open(view({ syncState: 'LOCAL_AHEAD' }));
    expect(el.textContent).toContain('Texte retouché, pas encore envoyé dans Jira');
  });

  it('modifie le texte, enregistre avec l’empreinte de départ et prévient la page', async () => {
    await open(view());
    const changed = vi.fn();
    fixture.componentInstance.changed.subscribe(changed);
    button(el, 'Modifier le texte')!.click();
    await settle(fixture);
    const area = el.querySelector<HTMLTextAreaElement>('textarea')!;
    expect(el.querySelector('label')?.textContent).toContain('Texte du ticket');
    area.value = 'Texte corrigé';
    area.dispatchEvent(new Event('input'));
    await settle(fixture);
    button(el, 'Enregistrer')!.click();
    const req = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/ticket-text' });
    expect(req.request.body).toEqual({ text: 'Texte corrigé', baseHash: 'h0' });
    req.flush(view({ text: 'Texte corrigé', hash: 'h1', syncState: 'LOCAL_AHEAD',
      edits: [{ at: '2026-12-21T10:00:00Z', origin: 'MANUAL', unifiedDiff: '--- Avant\n+++ Après\n-a\n+b\n' }] }));
    await settle(fixture);
    expect(el.querySelector('textarea')).toBeNull();
    expect(el.querySelector('article')?.textContent).toContain('Texte corrigé');
    expect(changed).toHaveBeenCalledWith(expect.objectContaining({ text: 'Texte corrigé' }));
    expect(el.textContent).toContain('Historique des retouches');
    expect(el.textContent).toContain('saisie');
  });

  it('annuler ne change rien ; un texte vide n’est pas envoyé', async () => {
    await open(view());
    button(el, 'Modifier le texte')!.click();
    await settle(fixture);
    const area = el.querySelector<HTMLTextAreaElement>('textarea')!;
    area.value = '   ';
    area.dispatchEvent(new Event('input'));
    await settle(fixture);
    button(el, 'Enregistrer')!.click();
    await settle(fixture);
    expect(el.textContent).toContain('Le texte du ticket ne peut pas être vide.');
    button(el, 'Annuler')!.click();
    await settle(fixture);
    expect(el.querySelector('textarea')).toBeNull();
    expect(el.querySelector('article')?.textContent).toContain('alertés');
  });

  it('une story implémentée ne se retouche pas', async () => {
    await open(view({ editable: false }), true);
    expect(button(el, 'Modifier le texte')?.disabled).toBe(true);
  });

  // ---------- T017 (US2) : envoi vers Jira ----------

  it('« Envoyer vers Jira » n’apparaît que pour un texte en avance, et envoie', async () => {
    await open(view());
    expect(button(el, 'Envoyer vers Jira')).toBeUndefined();
    fixture.destroy();
    await open(view({ syncState: 'LOCAL_AHEAD' }));
    button(el, 'Envoyer vers Jira')!.click();
    const req = ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-text/push' });
    expect(req.request.body).toEqual({ confirm: true });
    req.flush(view({ syncState: 'IN_SYNC' }));
    await settle(fixture);
    expect(el.textContent).not.toContain('pas encore envoyé dans Jira');
    expect(el.textContent).toContain('Texte envoyé dans Jira.');
  });

  it('conflit : la boîte de la 035, sans « Je les intègre moi-même » ; écraser renvoie', async () => {
    await open(view({ syncState: 'LOCAL_AHEAD' }));
    const dialog = TestBed.inject(MatDialog);
    const opened = vi.spyOn(dialog, 'open').mockReturnValue({ afterClosed: () => of('OVERWRITE') } as never);
    button(el, 'Envoyer vers Jira')!.click();
    ctrl.expectOne('/api/sessions/s1/ticket-text/push').flush(
      { code: 'JIRA_CONFLICT', userMessage: 'm', jiraDescriptionMarkdown: 'j', localMarkdown: 'l',
        jiraUpdated: '2026-12-21T11:00:00Z', jiraDiff: '--- Référence\n+++ Jira\n', referenceKnown: true },
      { status: 409, statusText: 'Conflict' },
    );
    await settle(fixture);
    expect(opened).toHaveBeenCalled();
    expect((opened.mock.calls[0][1] as { data: { allowIntegrate: boolean } }).data.allowIntegrate).toBe(false);
    const again = ctrl.expectOne('/api/sessions/s1/ticket-text/push');
    expect(again.request.body).toEqual({ confirm: true, conflictResolution: 'OVERWRITE' });
    again.flush(view({ syncState: 'IN_SYNC' }));
    await settle(fixture);
  });

  it('reprendre la version Jira demande de confirmer l’abandon des retouches', async () => {
    await open(view({ syncState: 'LOCAL_AHEAD' }));
    vi.spyOn(TestBed.inject(MatDialog), 'open').mockReturnValue({ afterClosed: () => of('TAKE_JIRA') } as never);
    button(el, 'Envoyer vers Jira')!.click();
    ctrl.expectOne('/api/sessions/s1/ticket-text/push').flush(
      { code: 'JIRA_CONFLICT', userMessage: 'm', jiraDescriptionMarkdown: 'j', localMarkdown: 'l',
        jiraUpdated: '2026-12-21T11:00:00Z', jiraDiff: null, referenceKnown: false },
      { status: 409, statusText: 'Conflict' },
    );
    await settle(fixture);
    expect(el.textContent).toContain('Vos retouches pas encore envoyées seront abandonnées');
    ctrl.expectNone('/api/sessions/s1/ticket-text/push');
    button(el, 'Reprendre la version Jira')!.click();
    const req = ctrl.expectOne('/api/sessions/s1/ticket-text/push');
    expect(req.request.body).toEqual({ confirm: true, conflictResolution: 'TAKE_JIRA' });
    req.flush(view({ text: 'texte Jira', syncState: 'IN_SYNC' }));
    await settle(fixture);
    expect(el.querySelector('article')?.textContent).toContain('texte Jira');
  });

  describe('proposition de l’IA (US1)', () => {
    const proposal = {
      id: 'p1',
      text: 'Texte retouché',
      unifiedDiff: '--- Texte actuel\n+++ Proposition\n@@ -1 +1 @@\n-avant\n+après',
      summary: 'Ajoute le virement.',
      stale: false,
      origin: 'DISCUSSION',
    };

    it('montre le diff et le résumé, puis applique la proposition', async () => {
      await open(view());
      const changed = vi.fn();
      fixture.componentInstance.changed.subscribe(changed);
      void fixture.componentInstance.review('p1');
      ctrl.expectOne('/api/sessions/s1/ticket-text/proposals/p1').flush(proposal);
      await settle(fixture);
      const panel = el.querySelector<HTMLElement>('[aria-label="Proposition de l’IA"]')!;
      expect(panel.textContent).toContain('Ajoute le virement.');
      expect(panel.querySelector('sw-unified-diff')).not.toBeNull();
      button(el, 'Appliquer au texte du ticket')!.click();
      ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-text/proposals/p1/accept' })
        .flush(view({ text: 'Texte retouché', syncState: 'LOCAL_AHEAD' }));
      await settle(fixture);
      expect(el.querySelector('[aria-label="Proposition de l’IA"]')).toBeNull();
      expect(el.querySelector('article')?.textContent).toContain('Texte retouché');
      expect(el.textContent).toContain('Texte retouché, pas encore envoyé dans Jira');
      expect(el.querySelector('[role="status"]')?.textContent).toContain('Proposition appliquée');
      expect(changed).toHaveBeenCalled();
    });

    it('rejette la proposition sans rien changer', async () => {
      await open(view());
      void fixture.componentInstance.review('p1');
      ctrl.expectOne('/api/sessions/s1/ticket-text/proposals/p1').flush(proposal);
      await settle(fixture);
      button(el, 'Rejeter')!.click();
      ctrl.expectOne({ method: 'DELETE', url: '/api/sessions/s1/ticket-text/proposals/p1' }).flush(null);
      await settle(fixture);
      expect(el.querySelector('[aria-label="Proposition de l’IA"]')).toBeNull();
      expect(el.querySelector('article')?.textContent).toContain('alertés');
    });

    it('signale une proposition périmée et ne l’applique pas', async () => {
      await open(view());
      void fixture.componentInstance.review('p1');
      ctrl.expectOne('/api/sessions/s1/ticket-text/proposals/p1').flush({ ...proposal, stale: true });
      await settle(fixture);
      expect(el.textContent).toContain('Le texte du ticket a changé depuis cette proposition');
      expect(button(el, 'Appliquer au texte du ticket')!.disabled).toBe(true);
    });
  });
});
