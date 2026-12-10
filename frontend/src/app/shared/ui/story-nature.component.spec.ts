import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { StoryNatureStore } from '../../core/sessions/story-nature.store';
import { StoryNatureComponent } from './story-nature.component';

async function settle(fixture: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }
}

describe('StoryNatureComponent', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<StoryNatureComponent>;
  let el: HTMLElement;
  let confirmAnswer: boolean;
  let confirmations: number;

  beforeEach(() => {
    confirmAnswer = true;
    confirmations = 0;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
        {
          provide: MatDialog,
          useValue: {
            open: () => {
              confirmations++;
              return { afterClosed: () => of(confirmAnswer) };
            },
          },
        },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(StoryNatureComponent);
    fixture.componentRef.setInput('sessionId', 's1');
    el = fixture.nativeElement;
    document.body.appendChild(el);
  });

  afterEach(() => el.remove());

  function item(label: string): HTMLButtonElement {
    return [...document.querySelectorAll<HTMLButtonElement>('[mat-menu-item]')].find((b) =>
      b.textContent?.includes(label),
    )!;
  }

  async function open(): Promise<void> {
    el.querySelector<HTMLButtonElement>('button.menu')!.click();
    await settle(fixture);
  }

  it('en badge, ne montre que « Technique »', async () => {
    fixture.componentRef.setInput('nature', 'FUNCTIONAL');
    await settle(fixture);
    expect(el.querySelector('[data-testid="nature-badge"]')).toBeNull();
    fixture.componentRef.setInput('nature', 'TECHNICAL');
    await settle(fixture);
    expect(el.querySelector('[data-testid="nature-badge"]')?.textContent).toContain('Technique');
  });

  it('en menu, passe la story en technique et l’annonce', async () => {
    fixture.componentRef.setInput('mode', 'menu');
    await settle(fixture);
    expect(el.querySelector('button.menu')?.textContent).toContain('Nature : Fonctionnelle');

    await open();
    item('Technique').click();
    await settle(fixture);
    const put = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/nature' });
    expect(put.request.body).toEqual({ nature: 'TECHNICAL' });
    put.flush({ id: 's1', nature: 'TECHNICAL' });
    await settle(fixture);

    expect(el.querySelector('button.menu')?.textContent).toContain('Nature : Technique');
    expect(el.querySelector('[role="status"]')?.textContent).toContain('La story est maintenant technique.');
    expect(TestBed.inject(StoryNatureStore).changed()).toEqual({ sessionId: 's1', nature: 'TECHNICAL' });
    expect(confirmations).toBe(0);
  });

  it('demande confirmation avant de repasser en fonctionnelle une version sans use case', async () => {
    fixture.componentRef.setInput('mode', 'menu');
    fixture.componentRef.setInput('nature', 'TECHNICAL');
    fixture.componentRef.setInput('withoutUseCases', true);
    await settle(fixture);

    confirmAnswer = false;
    await open();
    item('Fonctionnelle').click();
    await settle(fixture);
    expect(confirmations).toBe(1);
    ctrl.expectNone('/api/sessions/s1/nature');

    confirmAnswer = true;
    await open();
    item('Fonctionnelle').click();
    await settle(fixture);
    ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/nature' }).flush({ id: 's1', nature: 'FUNCTIONAL' });
    await settle(fixture);
    expect(el.querySelector('button.menu')?.textContent).toContain('Nature : Fonctionnelle');
  });

  it('suit la nature changée ailleurs pour la même story', async () => {
    fixture.componentRef.setInput('nature', 'FUNCTIONAL');
    await settle(fixture);
    TestBed.inject(StoryNatureStore).announce('autre', 'TECHNICAL');
    await settle(fixture);
    expect(el.querySelector('[data-testid="nature-badge"]')).toBeNull();
    TestBed.inject(StoryNatureStore).announce('s1', 'TECHNICAL');
    await settle(fixture);
    expect(el.querySelector('[data-testid="nature-badge"]')).not.toBeNull();
  });
});
