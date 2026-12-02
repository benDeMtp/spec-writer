import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  Type,
  ViewContainerRef,
  afterNextRender,
  effect,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { LaunchTokenService } from './core/launch/launch-token.service';
import { MainNavComponent } from './features/shell/main-nav.component';
import { ProjectNoticeComponent } from './features/shell/project-notice.component';
import { AppEventsService } from './core/events/app-events.service';
import { OnboardingService } from './core/onboarding/onboarding.service';
import { PresentationService } from './core/interviews/presentation';
import { SessionLostComponent } from './features/shell/session-lost.component';
import { AppStoppedComponent } from './features/shell/app-stopped.component';
import { LifecycleStore } from './core/lifecycle/lifecycle.store';
import { ProblemBannerComponent } from './shared/ui/problem-banner.component';

/** Shell : lien d'évitement, navigation, zone principale et bandeau d'erreur (T037, FR-029). */
@Component({
  selector: 'sw-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterOutlet,
    RouterLink,
    ProblemBannerComponent,
    MainNavComponent,
    ProjectNoticeComponent,
    SessionLostComponent,
    AppStoppedComponent,
  ],
  template: `
    @if (lifecycle.state() === 'stopped') {
      <!-- 019 : l'outil est arrêté, seule la consigne de relance -->
      <sw-app-stopped />
    } @else if (launch.state() === 'rejected') {
      <!-- 012 : seule la consigne de relance, sans menu ni pages vides -->
      <sw-session-lost />
    } @else {
      <a class="skip" href="#contenu" (click)="focusMain($event)">Aller au contenu</a>
      <div class="layout" [class.presentation]="presentation.active()">
        @if (!presentation.active()) {
          <header class="rail">
            <a class="brand" routerLink="/">spec-writer</a>
            <!-- 028 : l'agent sur tous les écrans du projet, chargé à part pour garder l'ouverture légère -->
            <ng-container #agentToggle />
            <sw-main-nav />
          </header>
        }
        <main id="contenu" #main tabindex="-1">
          <sw-problem-banner />
          @if (!presentation.active()) {
            <sw-project-notice />
          }
          <router-outlet />
        </main>
      </div>
      <ng-container #agentDock />
    }
  `,
  styles: `
    :host {
      display: block;
      min-height: 100vh;
    }
    .skip {
      position: absolute;
      left: 1rem;
      top: -4rem;
      padding: 0.5rem 1rem;
      background: var(--sw-sheet);
      color: var(--sw-ink);
      border-radius: var(--sw-radius-field);
      z-index: 10;
    }
    .skip:focus {
      top: 1rem;
    }
    .layout {
      display: grid;
      grid-template-columns: 14rem minmax(0, 1fr);
      min-height: 100vh;
    }
    .rail {
      padding: 1.5rem 1rem;
      border-right: 1px solid var(--sw-rule);
    }
    /* 028 : le bouton de l'agent reste visible quand la page défile */
    @media (min-width: 48.01rem) {
      .rail {
        position: sticky;
        top: 0;
        align-self: start;
        box-sizing: border-box;
        height: 100vh;
        overflow-y: auto;
      }
    }
    .brand {
      display: block;
      margin: 0 0 2rem 0.75rem;
      font-family: var(--sw-font-doc);
      font-size: var(--sw-step-1);
      font-weight: 600;
      color: var(--sw-ink);
      text-decoration: none;
    }
    main {
      padding: clamp(1.5rem, 4vw, 3rem);
      /* 028 : place laissée au panneau de l'agent ouvert à droite */
      margin-right: var(--sw-agent-space, 0px);
      outline: none;
    }
    /* 021 : écran de séance partagé, sans rail, en pleine largeur */
    .layout.presentation {
      grid-template-columns: minmax(0, 1fr);
    }
    @media (max-width: 48rem) {
      .layout {
        grid-template-columns: 1fr;
      }
      .rail {
        border-right: none;
        border-bottom: 1px solid var(--sw-rule);
        padding: 1rem;
      }
      .brand {
        margin-bottom: 1rem;
      }
    }
  `,
})
export class App {
  protected readonly launch = inject(LaunchTokenService);
  protected readonly presentation = inject(PresentationService);
  protected readonly lifecycle = inject(LifecycleStore);
  private readonly main = viewChild<ElementRef<HTMLElement>>('main');
  /** 028 : bouton et panneau de l'agent, chargés après l'ouverture pour garder le premier chargement léger. */
  private readonly agentToggle = viewChild('agentToggle', { read: ViewContainerRef });
  private readonly agentDock = viewChild('agentDock', { read: ViewContainerRef });
  private readonly agent = signal<{ toggle: Type<unknown>; dock: Type<unknown> } | null>(null);

  constructor() {
    afterNextRender(() => {
      void import('./features/agent/agent-shell').then((m) =>
        this.agent.set({ toggle: m.AgentToggleComponent, dock: m.AgentDockComponent }),
      );
    });
    // le rail disparaît en présentation de séance : le bouton est recréé à son retour
    effect(() => {
      const agent = this.agent();
      const toggle = this.agentToggle();
      if (agent && toggle && !toggle.length) {
        toggle.createComponent(agent.toggle);
      }
    });
    effect(() => {
      const agent = this.agent();
      const dock = this.agentDock();
      if (agent && dock && !dock.length) {
        dock.createComponent(agent.dock);
      }
    });
    // 017 : sources mises à jour, notifiées par un seul onglet
    inject(AppEventsService).start();
    // 018 : une installation vierge s'ouvre sur l'assistant de premier lancement
    inject(OnboardingService).start(inject(DestroyRef));
    // Gestion du focus : après chaque navigation, le focus va au contenu principal.
    inject(Router)
      .events.pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe((e) => {
        if ((e as NavigationEnd).id > 1) {
          queueMicrotask(() => this.main()?.nativeElement.focus());
        }
      });
  }

  protected focusMain(event: Event): void {
    event.preventDefault();
    this.main()?.nativeElement.focus();
  }
}
