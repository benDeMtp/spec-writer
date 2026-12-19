import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { ProblemStore } from '../../core/http/problem.store';
import { ProblemBannerComponent } from './problem-banner.component';

describe('ProblemBannerComponent', () => {
  function render(action: 'OPEN_SETTINGS' | 'OPEN_PROJECT_SETTINGS'): { el: HTMLElement; navigate: ReturnType<typeof vi.spyOn> } {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    TestBed.inject(ProblemStore).show({ code: 'X', userMessage: 'Message', action });
    const fixture = TestBed.createComponent(ProblemBannerComponent);
    fixture.detectChanges();
    return { el: fixture.nativeElement, navigate };
  }

  it('la clé Jira manquante mène aux réglages du projet, sur le champ de la clé', () => {
    const { el, navigate } = render('OPEN_PROJECT_SETTINGS');
    const action = el.querySelector<HTMLButtonElement>('button')!;
    expect(action.textContent?.trim()).toBe('Ouvrir les réglages du projet');
    action.click();
    expect(navigate).toHaveBeenCalledWith('/projet/reglages#jira');
  });

  it('le serveur ou le jeton mènent à la configuration', () => {
    const { el, navigate } = render('OPEN_SETTINGS');
    const action = el.querySelector<HTMLButtonElement>('button')!;
    expect(action.textContent?.trim()).toBe('Ouvrir la configuration');
    action.click();
    expect(navigate).toHaveBeenCalledWith('/configuration');
  });

  it('#45 : une erreur apparue hors de vue est amenée à l’écran et reçoit le focus', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(ProblemBannerComponent);
    fixture.detectChanges();
    const banner = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.banner')!;
    const scroll = vi.fn();
    banner.scrollIntoView = scroll;
    vi.spyOn(banner, 'getBoundingClientRect').mockReturnValue({ top: -600, bottom: -540 } as DOMRect);
    TestBed.inject(ProblemStore).show({ code: 'X', userMessage: 'Chemin introuvable', action: 'EDIT_INPUT' });
    fixture.detectChanges();
    await fixture.whenStable();
    expect(scroll).toHaveBeenCalled();
    expect(document.activeElement).toBe(banner);
  });

  it('#45 : une erreur déjà visible ne déplace ni la page ni le focus', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(ProblemBannerComponent);
    fixture.detectChanges();
    const banner = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.banner')!;
    const scroll = vi.fn();
    banner.scrollIntoView = scroll;
    vi.spyOn(banner, 'getBoundingClientRect').mockReturnValue({ top: 10, bottom: 70 } as DOMRect);
    TestBed.inject(ProblemStore).show({ code: 'X', userMessage: 'Chemin introuvable', action: 'EDIT_INPUT' });
    fixture.detectChanges();
    await fixture.whenStable();
    expect(scroll).not.toHaveBeenCalled();
    expect(document.activeElement).not.toBe(banner);
  });
});
