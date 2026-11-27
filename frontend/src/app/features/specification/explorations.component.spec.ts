import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ExploredDocument } from '../../core/sessions/sessions.model';
import { ExplorationsComponent } from './explorations.component';

const BASE: ExploredDocument = {
  ref: 'joint:Regles.docx',
  title: 'Règles de gestion',
  model: null,
  fallback: 'NOT_SET',
  outcome: 'EXPLORED',
  passages: 3,
  discarded: 1,
  overflow: 0,
  reused: false,
  reusedAt: null,
  failure: null,
};

describe('ExplorationsComponent (025)', () => {
  let fixture: ComponentFixture<ExplorationsComponent>;

  function render(list: ExploredDocument[]): HTMLElement {
    fixture = TestBed.createComponent(ExplorationsComponent);
    fixture.componentRef.setInput('explorations', list);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('n’affiche rien sans document exploré', () => {
    expect(render([]).querySelector('section')).toBeNull();
  });

  it('liste chaque document avec son issue, son modèle et sa réutilisation', () => {
    const el = render([
      BASE,
      {
        ...BASE,
        ref: 'docs:s/b.docx',
        title: 'Cahier',
        model: 'claude-haiku-5.5',
        fallback: null,
        reused: true,
        reusedAt: '2026-11-20T10:00:00Z',
        passages: 1,
        overflow: 2,
      },
      { ...BASE, ref: 'docs:s/c.docx', title: 'Annexe', outcome: 'NOTHING', passages: 0 },
      {
        ...BASE,
        ref: 'docs:s/d.docx',
        title: 'Matrice',
        outcome: 'FAILED',
        passages: 0,
        failure: 'le modèle d’exploration n’a pas répondu',
      },
      { ...BASE, ref: 'docs:s/e.docx', title: 'Charte', fallback: 'UNAVAILABLE' },
    ]);
    const heading = el.querySelector('h2');
    expect(heading?.textContent).toBe('Documents lus par extraction ciblée');
    expect(el.querySelector('section')?.getAttribute('aria-labelledby')).toBe(heading?.id);
    const items = Array.from(el.querySelectorAll('li')).map((li) =>
      li.textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(items[0]).toContain('Règles de gestion — 3 passages retenus');
    expect(items[0]).toContain('lu par modèle de la génération');
    expect(items[1]).toContain('1 passage retenu, 2 au-delà de la place disponible');
    expect(items[1]).toContain('lu par claude-haiku-5.5');
    expect(items[1]).toContain('réutilisée du 20 novembre 2026');
    expect(items[2]).toContain('rien de pertinent trouvé pour cette demande');
    expect(items[3]).toContain(
      'coupé à la fin d’une section : le modèle d’exploration n’a pas répondu',
    );
    expect(items[4]).toContain('le modèle d’exploration choisi n’est plus disponible');
  });
});
