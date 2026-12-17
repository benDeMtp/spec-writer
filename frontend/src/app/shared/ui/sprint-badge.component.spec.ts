import { TestBed } from '@angular/core/testing';
import { SprintBadgeComponent } from './sprint-badge.component';

describe('SprintBadgeComponent (031)', () => {
  function render(sprint: { id: number; name: string } | null | undefined): HTMLElement {
    const fixture = TestBed.createComponent(SprintBadgeComponent);
    fixture.componentRef.setInput('sprint', sprint);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('le badge dit le sprint, y compris aux lecteurs d’écran', () => {
    const el = render({ id: 412, name: 'Sprint 48' });
    const badge = el.querySelector('[data-testid="sprint-badge"]')!;
    expect(badge.textContent?.trim()).toBe('Dans le sprint en cours : Sprint 48');
    expect(badge.getAttribute('title')).toBe('Dans le sprint en cours : Sprint 48');
    expect(el.querySelector('.sw-visually-hidden')?.textContent).toContain('Dans le sprint en cours');
  });

  it('hors sprint, rien n’est rendu', () => {
    expect(render(null).querySelector('[data-testid="sprint-badge"]')).toBeNull();
    expect(render(undefined).querySelector('[data-testid="sprint-badge"]')).toBeNull();
  });
});
