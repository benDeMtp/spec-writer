import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TicketChange } from '../../core/jira/jira.model';
import { TicketChangeBannerComponent } from './ticket-change-banner.component';

const CHANGE: TicketChange = {
  issueKey: 'WAT-1',
  pending: true,
  changedAt: '2026-12-18T10:00:00Z',
  referenceKnown: true,
  diff: '--- Référence\n+++ Jira\n@@ -1,1 +1,2 @@\n # Relances\n+Ajout : copie au directeur',
  jiraText: '# Relances\nAjout : copie au directeur',
  localAhead: false,
};

@Component({
  imports: [TicketChangeBannerComponent],
  template: `<sw-ticket-change-banner
    [change]="change()"
    [written]="written()"
    (take)="taken = taken + 1"
    (integrate)="integrated = integrated + 1"
  />`,
})
class HostComponent {
  readonly change = signal(CHANGE);
  readonly written = signal(false);
  taken = 0;
  integrated = 0;
}

describe('TicketChangeBannerComponent', () => {
  function render(change: TicketChange = CHANGE, written = false) {
    const fixture = TestBed.createComponent(HostComponent);
    fixture.componentInstance.change.set(change);
    fixture.componentInstance.written.set(written);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  it('région nommée, clé, date et diff', () => {
    const { el } = render();
    const region = el.querySelector('[role="region"][aria-labelledby="ticket-change-title"]')!;
    expect(region.querySelector('h2')?.textContent).toContain('Le ticket WAT-1 a changé dans Jira');
    expect(region.textContent).toContain('2026');
    expect(el.querySelector('sw-unified-diff')?.textContent).toContain('Ajout : copie au directeur');
  });

  it('référence inconnue : le texte Jira entier', () => {
    const { el } = render({ ...CHANGE, referenceKnown: false, diff: null });
    expect(el.querySelector('sw-unified-diff')).toBeNull();
    expect(el.textContent).toContain("Le texte de départ n'est pas connu");
    expect(el.querySelector('pre')?.textContent).toContain('copie au directeur');
  });

  it('modifications locales à envoyer : dit', () => {
    const { el } = render({ ...CHANGE, localAhead: true });
    expect(el.textContent).toContain('Vos modifications locales ne sont pas encore envoyées');
  });

  it('actions émises, libellé selon la rédaction', () => {
    const { fixture, el } = render();
    const buttons = Array.from(el.querySelectorAll('button'));
    expect(buttons.map((b) => b.textContent?.trim())).toEqual(['Reprendre le texte Jira', 'Je les intègre moi-même']);
    buttons[0].click();
    buttons[1].click();
    expect(fixture.componentInstance.taken).toBe(1);
    expect(fixture.componentInstance.integrated).toBe(1);

    const written = render(CHANGE, true);
    expect(written.el.querySelector('button')?.textContent).toContain('Reprendre la version Jira');
  });
});
