import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TechnicalIssueTypesComponent } from './technical-issue-types.component';

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

describe('TechnicalIssueTypesComponent', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<TechnicalIssueTypesComponent>;
  let el: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    ctrl = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TechnicalIssueTypesComponent);
    fixture.componentRef.setInput('projectId', 'p1');
    el = fixture.nativeElement;
  });

  afterEach(() => ctrl.verify());

  function save(): void {
    [...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Enregistrer'))!.click();
  }

  it('coche les types de l’instance Jira et les enregistre', async () => {
    await settle(fixture);
    ctrl
      .expectOne('/api/projects/p1/technical-issue-types')
      .flush({ issueTypes: ['Spike'], available: ['Story', 'Bug', 'Tâche technique', 'Spike'] });
    await settle(fixture);

    expect(el.querySelector('legend')?.textContent).toContain('Types de ticket Jira importés comme stories techniques');
    const boxes = [...el.querySelectorAll<HTMLInputElement>('input[type="checkbox"]')];
    expect(boxes).toHaveLength(4);
    expect(boxes[3].checked).toBe(true);
    boxes[2].click();
    await settle(fixture);
    save();
    await settle(fixture);
    const put = ctrl.expectOne({ method: 'PUT', url: '/api/projects/p1/technical-issue-types' });
    expect(put.request.body).toEqual({ issueTypes: ['Spike', 'Tâche technique'] });
    put.flush({ issueTypes: ['Spike', 'Tâche technique'], available: ['Story', 'Bug', 'Tâche technique', 'Spike'] });
    await settle(fixture);
    expect(el.querySelector('[role="status"]')?.textContent).toContain('Types enregistrés : Spike, Tâche technique.');
  });

  it('avant la lecture du réglage, rien ne se saisit : la lecture n’écrase pas une saisie', async () => {
    await settle(fixture);
    expect(el.querySelector<HTMLInputElement>('#sw-technical-types')!.disabled).toBe(true);
    expect([...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Enregistrer'))!.disabled).toBe(true);
    ctrl.expectOne('/api/projects/p1/technical-issue-types').flush({ issueTypes: ['Spike'], available: [] });
    await settle(fixture);
    const input = el.querySelector<HTMLInputElement>('#sw-technical-types')!;
    expect(input.disabled).toBe(false);
    expect(input.value).toBe('Spike');
  });

  it('sans Jira, la saisie est libre ; un refus s’affiche dans la rubrique', async () => {
    await settle(fixture);
    ctrl.expectOne('/api/projects/p1/technical-issue-types').flush({ issueTypes: [], available: [] });
    await settle(fixture);

    const input = el.querySelector<HTMLInputElement>('#sw-technical-types')!;
    input.value = 'Spike, Tâche technique , ';
    input.dispatchEvent(new Event('input'));
    save();
    await settle(fixture);
    const put = ctrl.expectOne({ method: 'PUT', url: '/api/projects/p1/technical-issue-types' });
    expect(put.request.body).toEqual({ issueTypes: ['Spike', 'Tâche technique'] });
    put.flush(
      { code: 'VALIDATION_FAILED', userMessage: '20 types de ticket au plus.' },
      { status: 422, statusText: 'Unprocessable' },
    );
    await settle(fixture);
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('20 types de ticket au plus.');
  });
});
