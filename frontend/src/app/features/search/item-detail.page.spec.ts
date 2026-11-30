import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideMarkdown } from 'ngx-markdown';
import { Project } from '../../core/projects/projects.model';
import { ProjectsStore } from '../../core/projects/projects.store';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { ItemDetailPage } from './item-detail.page';

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

async function open(ensure: (...services: string[]) => Promise<boolean>) {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      provideHttpClient(),
      provideHttpClientTesting(),
      provideMarkdown(),
      { provide: ConsentGate, useValue: { ensure } },
    ],
  });
  const ctrl = TestBed.inject(HttpTestingController);
  TestBed.inject(ProjectsStore).current.set({ id: 'p1', name: 'Aurora' } as Project);
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(ItemDetailPage);
  fixture.componentRef.setInput('key', 'FACT-7');
  await settle(fixture);
  ctrl.expectOne('/api/jira/issues/FACT-7').flush({
    key: 'FACT-7',
    summary: 'Émettre un avoir',
    updated: '2026-11-10T09:00:00Z',
    url: 'https://jira.example/browse/FACT-7',
    descriptionMarkdown: 'Le service Avoirs émet l’avoir.',
  });
  await settle(fixture);
  const el: HTMLElement = fixture.nativeElement;
  const buttons = () => Array.from(el.querySelectorAll('button')).map((b) => b.textContent?.trim());
  const importer = () => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === 'Importer')!;
  return { ctrl, navigate, fixture, el, buttons, importer };
}

describe('ItemDetailPage (026)', () => {
  it('un seul bouton « Importer » : le ticket entre tel quel, avec le seul consentement Jira, puis la story s’ouvre', async () => {
    const ensure = vi.fn(async () => true);
    const { ctrl, navigate, fixture, el, buttons, importer } = await open(ensure);
    // 012 : le projet de destination est annoncé avant l'action
    expect(el.querySelector('.destination')?.textContent).toBe('La story sera ajoutée au projet Aurora.');
    expect(buttons()).toEqual(['Importer']);

    importer().click();
    await settle(fixture);
    expect(ensure).toHaveBeenCalledWith('JIRA');
    ctrl
      .expectOne({ method: 'POST', url: '/api/jira/issues/FACT-7/import' })
      .flush({ id: 's1', latestVersion: null, written: false, warnings: ['Label non posé'] });
    await settle(fixture);

    expect(navigate).toHaveBeenCalledWith(['/sessions', 's1'], { state: { warnings: ['Label non posé'] } });
  });

  it('un ticket déjà lié à une story rédigée ouvre sa dernière version', async () => {
    const { ctrl, navigate, fixture, importer } = await open(async () => true);
    importer().click();
    await settle(fixture);
    ctrl
      .expectOne({ method: 'POST', url: '/api/jira/issues/FACT-7/import' })
      .flush({ id: 's1', latestVersion: 2, written: true, warnings: [] });
    await settle(fixture);
    expect(navigate).toHaveBeenCalledWith(['/sessions', 's1', 'versions', '2'], { state: { warnings: [] } });
  });

  it('sans consentement Jira, rien n’est importé', async () => {
    const { ctrl, fixture, importer } = await open(async () => false);
    importer().click();
    await settle(fixture);
    ctrl.expectNone('/api/jira/issues/FACT-7/import');
  });
});
