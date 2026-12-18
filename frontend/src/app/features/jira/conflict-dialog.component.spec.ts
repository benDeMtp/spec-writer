import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { provideMarkdown } from 'ngx-markdown';
import { JiraConflict } from '../../core/jira/jira.model';
import { ConflictDialogComponent } from './conflict-dialog.component';

const CONFLICT: JiraConflict = {
  code: 'JIRA_CONFLICT',
  userMessage: 'm',
  jiraDescriptionMarkdown: '# Relances\n\nAjout : copie au directeur',
  localMarkdown: '# Relances locales',
  jiraUpdated: '2026-12-18T10:00:00Z',
  jiraDiff: '--- Référence\n+++ Jira\n@@ -1,1 +1,2 @@\n # Relances\n+Ajout : copie au directeur',
  referenceKnown: true,
};

describe('ConflictDialogComponent (035)', () => {
  function render(data: JiraConflict) {
    TestBed.configureTestingModule({
      providers: [
        provideMarkdown(),
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: { close: vi.fn() } },
      ],
    });
    const fixture = TestBed.createComponent(ConflictDialogComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('le diff Jira, votre version repliée, trois choix sans fusion par l’IA', () => {
    const el = render(CONFLICT);
    expect(el.querySelector('sw-unified-diff')?.textContent).toContain('Ajout : copie au directeur');
    const details = el.querySelector('details')!;
    expect(details.open).toBe(false);
    expect(details.querySelector('summary')?.textContent).toContain('Votre version');
    const labels = Array.from(el.querySelectorAll('button')).map((b) => b.textContent?.trim());
    expect(labels).toEqual([
      'Annuler',
      'Reprendre la version Jira',
      'Je les intègre moi-même',
      'Écraser avec ma version',
    ]);
    expect(el.textContent).not.toContain("Fusionner avec l'IA");
  });

  it('référence inconnue : la version Jira entière', () => {
    const el = render({ ...CONFLICT, jiraDiff: null, referenceKnown: false });
    expect(el.querySelector('sw-unified-diff')).toBeNull();
    expect(el.textContent).toContain("Le texte de départ n'est pas connu");
  });
});
