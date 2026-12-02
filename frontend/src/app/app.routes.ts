import { inject } from '@angular/core';
import { Routes } from '@angular/router';
import { followProjectGuard } from './core/navigation/follow-project.guard';
import { LeaveGuard } from './core/navigation/leave-guard';
import { copilotRequiredGuard } from './core/settings/copilot-required.guard';

/** Pages du bloc « Projet » : le titre de l'onglet nomme le projet courant (012). */
const PROJECT = { scope: 'project' };

/** Une route chargée à la demande par dossier de features/ (tâche T037). */
export const routes: Routes = [
  // 027 : l'outil s'ouvre sur l'accueil « où j'en suis » ; la conversation a sa propre adresse
  {
    path: '',
    pathMatch: 'full',
    title: 'Accueil',
    data: PROJECT,
    loadComponent: () => import('./features/home/home.page').then((m) => m.HomePage),
  },
  {
    path: 'conversation',
    title: 'Conversation',
    data: PROJECT,
    loadComponent: () => import('./features/conversation/conversation.page').then((m) => m.ConversationPage),
  },
  {
    path: 'conversations/:cid',
    title: 'Conversation',
    data: PROJECT,
    loadComponent: () => import('./features/conversation/conversation.page').then((m) => m.ConversationPage),
  },
  // la recherche est dans la liste des stories (010, US5) ; l'ancienne adresse y mène
  { path: 'recherche', redirectTo: 'stories' },
  // 027 : la vue Jira est un onglet de la page Stories
  { path: 'jira', pathMatch: 'full', redirectTo: 'stories/tickets' },
  {
    path: 'jira/:key',
    title: 'Ticket Jira',
    data: PROJECT,
    loadComponent: () => import('./features/search/item-detail.page').then((m) => m.ItemDetailPage),
  },
  { path: 'nouveau', title: 'Nouvelle story', data: PROJECT, canActivate: [copilotRequiredGuard], loadComponent: () => import('./features/need/need.page').then((m) => m.NeedPage) },
  {
    path: 'sessions/:id',
    title: 'Questionnaire',
    data: PROJECT,
    loadComponent: () => import('./features/questionnaire/questionnaire.page').then((m) => m.QuestionnairePage),
  },
  {
    path: 'sessions/:id/versions/:n',
    title: 'Spécification',
    data: PROJECT,
    loadComponent: () => import('./features/specification/specification.page').then((m) => m.SpecificationPage),
    // 011 : une rédaction ou une proposition en attente n'est pas quittée sans confirmation
    canDeactivate: [() => inject(LeaveGuard).confirm()],
  },
  // 021 : séance avec les sachants, en présentation (sans menu ni notification)
  {
    path: 'seances/:id',
    title: 'Séance',
    data: { presentation: true },
    loadComponent: () => import('./features/interview/interview.page').then((m) => m.InterviewPage),
  },
  {
    path: 'seances/:id/preparation',
    title: 'Préparer la séance',
    loadComponent: () =>
      import('./features/interview/interview-preparation.page').then((m) => m.InterviewPreparationPage),
  },
  {
    path: 'seances/:id/recapitulatif',
    title: 'Récapitulatif de la séance',
    loadComponent: () => import('./features/interview/interview-recap.page').then((m) => m.InterviewRecapPage),
  },
  // 027 : une seule liste des stories, à deux onglets ; l'ancienne adresse y mène
  { path: 'sessions', pathMatch: 'full', redirectTo: 'stories' },
  {
    path: 'stories',
    data: PROJECT,
    loadComponent: () => import('./features/stories/stories.page').then((m) => m.StoriesPage),
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Stories',
        data: PROJECT,
        loadComponent: () => import('./features/stories/stories-list.page').then((m) => m.StoriesListPage),
      },
      {
        path: 'tickets',
        title: 'Tickets Jira',
        data: PROJECT,
        loadComponent: () => import('./features/jira-issues/jira-issues.page').then((m) => m.JiraIssuesPage),
      },
    ],
  },
  {
    path: 'projet/reglages',
    title: 'Réglages du projet',
    data: PROJECT,
    loadComponent: () => import('./features/project-settings/project-settings.page').then((m) => m.ProjectSettingsPage),
    canDeactivate: [() => inject(LeaveGuard).confirm()],
  },
  {
    path: 'projet/connaissance/adr',
    title: 'ADR',
    data: PROJECT,
    loadComponent: () => import('./features/project-knowledge/adrs.page').then((m) => m.AdrsPage),
  },
  {
    path: 'projet/connaissance',
    title: 'Connaissance du projet',
    data: PROJECT,
    loadComponent: () => import('./features/project-knowledge/project-knowledge.page').then((m) => m.ProjectKnowledgePage),
  },
  // anciennes adresses (002 à 011) : le projet devient courant, puis la page équivalente s'ouvre
  { path: 'projets/:id/contexte/adr', canActivate: [followProjectGuard('/projet/connaissance/adr')], children: [] },
  { path: 'projets/:id/contexte', canActivate: [followProjectGuard('/projet/connaissance')], children: [] },
  { path: 'projets', title: 'Projets', loadComponent: () => import('./features/projects/projects.page').then((m) => m.ProjectsPage) },
  { path: 'journal', title: 'Journal', loadComponent: () => import('./features/journal/journal.page').then((m) => m.JournalPage) },
  // 018 : assistant de premier lancement, une étape par adresse
  { path: 'premiers-pas', pathMatch: 'full', redirectTo: 'premiers-pas/accueil' },
  {
    path: 'premiers-pas/:etape',
    title: 'Premiers pas',
    loadComponent: () => import('./features/onboarding/onboarding.page').then((m) => m.OnboardingPage),
  },
  { path: 'configuration', title: 'Configuration', loadComponent: () => import('./features/settings/settings.page').then((m) => m.SettingsPage) },
  { path: '**', redirectTo: '' },
];
