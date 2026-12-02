import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { StoriesPage } from './stories.page';

@Component({ template: '<p class="list">Liste</p>' })
class List {}
@Component({ template: '<p class="tickets">Tickets</p>' })
class Tickets {}

describe('StoriesPage (027)', () => {
  it('titre, nouvelle story et deux onglets qui suivent l’adresse', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          {
            path: 'stories',
            component: StoriesPage,
            children: [
              { path: '', pathMatch: 'full', component: List },
              { path: 'tickets', component: Tickets },
            ],
          },
        ]),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/stories');
    harness.detectChanges();
    const el: HTMLElement = harness.routeNativeElement!;
    expect(el.querySelector('h1')?.textContent).toContain('Stories');
    expect(el.querySelector('a[href="/nouveau"]')?.textContent?.trim()).toBe('Nouvelle story');
    const tabs = Array.from(el.querySelectorAll<HTMLAnchorElement>('nav a'));
    expect(tabs.map((a) => a.textContent?.trim())).toEqual(['Stories', 'Tickets Jira']);
    expect(tabs.map((a) => a.getAttribute('href'))).toEqual(['/stories', '/stories/tickets']);
    expect(tabs[0].getAttribute('aria-selected')).toBe('true');

    expect(el.querySelector('.list')).toBeTruthy();
    await harness.navigateByUrl('/stories/tickets');
    harness.detectChanges();
    await harness.fixture.whenStable();
    harness.detectChanges();
    expect(el.querySelector('.tickets')).toBeTruthy();
    expect(tabs[1].getAttribute('aria-selected')).toBe('true');
    expect(tabs[0].getAttribute('aria-selected')).toBe('false');
  });
});
