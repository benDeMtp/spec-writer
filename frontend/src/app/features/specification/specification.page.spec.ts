import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { AgentContext } from '../../core/agent/agent-context';
import { AgentPanelStore } from '../../core/agent/agent-panel.store';
import { Router, provideRouter } from '@angular/router';
import { provideMarkdown } from 'ngx-markdown';
import { SessionDetail, Specification } from '../../core/sessions/sessions.model';
import { ConsentGate } from '../../shared/ui/consent-gate.service';
import { LeaveGuard } from '../../core/navigation/leave-guard';
import { ProjectFollower } from '../../core/projects/project-follower';
import { Project } from '../../core/projects/projects.model';
import { ProjectsStore } from '../../core/projects/projects.store';
import { Settings } from '../../core/settings/settings.model';
import { SettingsStore } from '../../core/settings/settings.store';
import { SpecificationPage, perimeterSection } from './specification.page';

const SESSION = {
  id: 's1',
  projectId: 'p0',
  name: 'Avoirs',
  state: 'GENERATED',
  updatedAt: '2026-11-04T08:00:00Z',
  latestVersion: 1,
  jiraKey: null,
  linkedTicket: null,
  origin: 'LOCAL',
  readable: true,
  need: 'Saisir un avoir',
  language: 'fr',
  progress: { answered: 0, skipped: 0, total: 0 },
  currentBatch: [],
  answeredQuestions: [],
  warnings: [],
  implementation: { status: 'DRAFT', implementedAt: null, evolvedFromSessionId: null },
} as SessionDetail;

const ADR = 'http://docs/facturation/adr/adr-005.html';

function useCase(code: string, kind: 'JIRA_ISSUE' | 'DOC_PAGE' | 'ARCH_ELEMENT', ref: string) {
  return {
    code,
    title: `Cas ${code}`,
    actor: 'Gestionnaire',
    goal: 'Émettre un avoir',
    preconditions: [],
    nominalFlow: ['Saisir'],
    alternatives: [],
    source: { kind, questionId: null, excerpt: '', ref },
  };
}

const SPEC: Specification = {
  number: 1,
  origin: 'GENERATED',
  createdAt: '2026-11-04T08:00:00Z',
  title: 'Saisir un avoir',
  summary: 'Résumé',
  details: '',
  useCases: [
    useCase('UC-1', 'JIRA_ISSUE', 'FACT-7'),
    useCase('UC-2', 'DOC_PAGE', ADR),
    useCase('UC-3', 'ARCH_ELEMENT', 'Avoirs'),
    useCase('UC-4', 'DOC_PAGE', 'joint:CR COPIL.pdf'),
  ],
  scenarios: [],
  assumptions: [],
  requirements: [],
  markdown: '# Saisir un avoir',
  adrDeviations: [
    { adrRef: ADR, decision: 'Les avoirs passent par Kafka', deviation: 'Appel direct demandé' },
  ],
  architecture: {
    modules: [
      { name: 'Avoirs', scope: 'PROJECT' },
      { name: 'Référentiel client', scope: 'COMMON' },
    ],
    exchanges: [
      { source: 'Avoirs', destination: 'Comptabilité', kind: 'INDIRECT', via: 'avoirs-emis' },
      { source: 'Avoirs', destination: 'Référentiel client', kind: 'MISSING', via: null },
    ],
    deploymentFacts: [
      { kind: 'NOT_DEPLOYED', element: 'Avoirs', other: null },
      { kind: 'CROSS_INFRASTRUCTURE', element: 'Avoirs', other: 'Comptabilité' },
    ],
  },
  links: { 'FACT-7': 'http://jira/browse/FACT-7', [ADR]: ADR },
};

describe('SpecificationPage, connaissance du projet (T116)', () => {
  let ctrl: HttpTestingController;
  let fixture: ComponentFixture<SpecificationPage>;
  let el: HTMLElement;

  async function open(session: SessionDetail, versions: { number: number }[], spec: Specification = SPEC): Promise<void> {
    fixture = TestBed.createComponent(SpecificationPage);
    fixture.componentRef.setInput('id', 's1');
    fixture.componentRef.setInput('n', '1');
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1/versions/1').flush(spec);
    ctrl.expectOne('/api/sessions/s1').flush(session);
    ctrl.expectOne('/api/sessions/s1/versions').flush(versions);
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideMarkdown(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    ctrl = TestBed.inject(HttpTestingController);
  });

  const text = (node: Element) => (node.textContent ?? '').replace(/\s+/g, ' ');

  function section(id: string): HTMLElement {
    return el.querySelector(`section[aria-labelledby="${id}"]`)!;
  }

  it('sans clé Jira pour son projet, la création de ticket mène aux réglages du projet (012)', async () => {
    TestBed.inject(SettingsStore).settings.set({
      copilot: {},
      jira: { enabled: true, tokenSet: true, defaultProjectKey: null },
    } as unknown as Settings);
    TestBed.inject(ProjectsStore).projects.set([{ id: 'p0', name: 'Aurora', effectiveJiraProjectKey: null } as Project]);
    await open(SESSION, [{ number: 1 }]);
    const hint = el.querySelector('#jira-missing')!;
    expect(text(hint)).toContain('renseignez la clé Jira du projet');
    expect(hint.querySelector('a')?.getAttribute('href')).toBe('/projet/reglages#jira');

    TestBed.inject(SettingsStore).settings.set({ copilot: {}, jira: null } as unknown as Settings);
    fixture.detectChanges();
    expect(text(el.querySelector('#jira-missing')!)).toContain('le serveur et le jeton Jira');
    expect(el.querySelector('#jira-missing a')?.getAttribute('href')).toBe('/configuration');
  });

  it('030 : une story technique sans use case montre ses cas d’acceptation, sans rubrique vide', async () => {
    const technical: Specification = {
      ...SPEC,
      useCases: [],
      adrDeviations: [],
      scenarios: [
        {
          code: 'SC-00-01',
          useCaseCode: null,
          title: 'Déploiement vérifié',
          kind: 'NOMINAL',
          asA: 'équipe de livraison',
          given: [],
          when: ['je fusionne sur la branche principale'],
          then: ['le module est déployé'],
          assumption: false,
        },
      ],
    };
    await open({ ...SESSION, nature: 'TECHNICAL' } as SessionDetail, [{ number: 1 }], technical);

    expect(section('use-cases')).toBeNull();
    expect(section('scenarios')).toBeNull();
    expect(text(section('acceptance'))).toContain('Cas d\'acceptation');
    expect(text(section('acceptance'))).toContain('Déploiement vérifié');
    expect(text(el.querySelector('sw-story-nature')!)).toContain('Nature : Technique');
  });

  it('035 : ticket lié modifié dans Jira : bandeau avec le diff, « Je les intègre moi-même »', async () => {
    const linked = {
      ...SESSION,
      jiraKey: 'AUR-7',
      linkedTicket: { issueKey: 'AUR-7', issueUrl: 'u', syncState: 'IN_SYNC', linkedVersionNumber: 1 },
    } as SessionDetail;
    await open(linked, [{ number: 1 }]);
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-change/check' }).flush({
      issueKey: 'AUR-7', pending: true, changedAt: '2026-12-18T10:00:00Z', referenceKnown: true,
      diff: '--- Référence\n+++ Jira\n@@ -1 +1 @@\n-ancien\n+nouvelle règle', jiraText: '# x', localAhead: false,
    });
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    expect(text(el.querySelector('#ticket-change-title')!)).toContain('Le ticket AUR-7 a changé dans Jira');
    expect(text(el.querySelector('sw-unified-diff')!)).toContain('nouvelle règle');
    const integrate = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Je les intègre'))!;
    expect(Array.from(el.querySelectorAll('sw-ticket-change-banner button')).map((b) => b.textContent?.trim()))
      .toContain('Reprendre la version Jira');
    integrate.click();
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/ticket-change/integrate' }).flush({
      issueKey: 'AUR-7', pending: false, changedAt: null, referenceKnown: true, diff: null, jiraText: null,
      localAhead: false,
    });
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/sessions/s1').flush(linked);
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    expect(el.querySelector('#ticket-change-title')).toBeNull();
  });

  it('dit que la story liée a été supprimée dans Jira (024)', async () => {
    await open({ ...SESSION, lostJiraIssueKey: 'AUR-12' } as SessionDetail, [{ number: 1 }]);
    const lost = el.querySelector('.ticket.lost')!;
    expect(text(lost)).toContain('La story AUR-12 a été supprimée dans Jira');
    expect(text(lost)).toContain('envoyer de nouveau vers Jira');
  });

  it('« Relire » démarre une relecture ; une relecture en cours se reprend (021)', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    await open(SESSION, [{ number: 1 }]);
    ctrl.expectOne('/api/sessions/s1/interviews').flush([]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    const points = SPEC.assumptions.length + (SPEC.sourceDeviations?.length ?? 0);
    const button = () =>
      Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.trim().startsWith('Relire'));
    expect(button()?.textContent?.trim()).toBe(points ? `Relire (${points})` : 'Relire');
    button()!.click();
    const start = ctrl.expectOne('/api/sessions/s1/interviews');
    expect(start.request.method).toBe('POST');
    start.flush({ id: 'i9' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    expect(navigate).toHaveBeenCalledWith(['/seances', 'i9']);
  });

  it('les séances passées et leur compte rendu (021, FR-012)', async () => {
    await open(SESSION, [{ number: 1 }]);
    ctrl.expectOne('/api/sessions/s1/interviews').flush([
      {
        id: 'i2',
        state: 'FINISHED',
        participants: ['Julie M.'],
        createdAt: '2026-11-20T09:00:00Z',
        startedAt: '2026-11-20T09:00:00Z',
        finishedAt: '2026-11-20T10:00:00Z',
        specifications: [],
        points: 3,
      },
    ]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    const block = section('interviews-title');
    expect(text(block)).toContain('avec Julie M.');
    expect(text(block)).toContain('3 points');
    expect(block.querySelector('a')?.getAttribute('href')).toBe('/seances/i2/recapitulatif');
  });

  it('sources à mettre à jour : état, surimpression dans les écarts, « Marquer comme reporté » (021, US6)', async () => {
    fixture = TestBed.createComponent(SpecificationPage);
    fixture.componentRef.setInput('id', 's1');
    fixture.componentRef.setInput('n', '1');
    el = fixture.nativeElement;
    fixture.detectChanges();
    const page = 'https://wiki/pages/viewpage.action?pageId=103';
    ctrl.expectOne('/api/sessions/s1/versions/1').flush({
      ...SPEC,
      sourceDeviations: [
        {
          code: 'EC-01',
          reference: { ref: page, origin: 'CONFLUENCE', title: 'Notes de frais', updatedAt: null },
          interpretation: { ref: 'docs:x/Demande.docx', origin: 'DOCUMENTS', title: 'Demande', updatedAt: null },
          difference: '500 contre 1 000 euros.',
        },
      ],
    });
    ctrl.expectOne('/api/sessions/s1').flush(SESSION);
    ctrl.expectOne('/api/sessions/s1/versions').flush([]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/sessions/s1/interviews').flush([]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    ctrl.expectOne('/api/sessions/s1/source-updates').flush([
      {
        id: 'u1',
        source: { kind: 'DOC_PAGE', ref: page, title: 'Notes de frais', link: page },
        text: 'Plafond à 1 000 euros.',
        state: 'SOURCE_CHANGED',
        interviewId: 'i1',
        decidedAt: '2026-11-20T10:00:00Z',
      },
    ]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();

    const block = section('source-updates-title');
    expect(text(block)).toContain('Notes de frais');
    expect(text(block)).toContain('Source modifiée, à vérifier');
    expect(text(block)).toContain('Plafond à 1 000 euros.');
    expect(text(section('source-deviations'))).toContain('Décision prise en séance, à reporter dans la source.');
    const close = Array.from(block.querySelectorAll<HTMLButtonElement>('button')).find(
      (b) => b.textContent?.trim() === 'Marquer comme reporté',
    )!;
    expect(close.getAttribute('aria-label')).toBe('Marquer comme reporté dans « Notes de frais »');
    close.click();
    ctrl.expectOne({ method: 'POST', url: '/api/sessions/s1/source-updates/u1/close' }).flush(null);
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    expect(section('source-updates-title')).toBeNull();
  });

  it('une relecture en cours : « Reprendre la relecture » (021)', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    await open(SESSION, [{ number: 1 }]);
    ctrl.expectOne('/api/sessions/s1/interviews').flush([
      { id: 'i3', state: 'IN_PROGRESS', participants: [], createdAt: '2026-11-20T09:00:00Z', startedAt: null, finishedAt: null, specifications: [], points: 0 },
    ]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    const resume = Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find(
      (b) => b.textContent?.trim() === 'Reprendre la relecture',
    )!;
    resume.click();
    await new Promise((resolve) => setTimeout(resolve, 0));
    expect(navigate).toHaveBeenCalledWith(['/seances', 'i3']);
  });

  it('une spécification d’un autre projet rend ce projet courant (012)', async () => {
    const follow = vi.spyOn(TestBed.inject(ProjectFollower), 'follow').mockResolvedValue();
    await open(SESSION, [{ number: 1 }]);
    expect(follow).toHaveBeenCalledWith('p0');
  });

  it('cite les tickets, ADR et éléments avec leur lien', async () => {
    await open(SESSION, []);
    const sources = Array.from(el.querySelectorAll('dd.source'));
    expect(sources[0].textContent).toContain('Ticket');
    expect(sources[0].querySelector('a')?.getAttribute('href')).toBe('http://jira/browse/FACT-7');
    expect(sources[1].textContent).toContain('ADR');
    expect(sources[1].querySelector('a')?.textContent).toContain('adr-005');
    expect(sources[1].querySelector('a')?.getAttribute('href')).toBe(ADR);
    expect(sources[2].textContent).toContain("Élément d'architecture");
    expect(sources[2].textContent).toContain('Avoirs');
    expect(sources[2].querySelector('a')).toBeNull();
    // document joint (009) : cité par son nom, sans lien
    expect(text(sources[3])).toContain('Document joint CR COPIL.pdf');
    expect(sources[3].querySelector('a')).toBeNull();
  });

  it('documents joints de la session : liste, ajout désactivé sur une feature implémentée', async () => {
    await open(implemented, [{ number: 1 }]);
    ctrl
      .expectOne('/api/sessions/s1/attachments')
      .flush([{ id: 'a1', title: 'CR COPIL', fileName: 'CR COPIL.pdf', format: 'PDF', chars: 12 }]);
    await settle();
    const attachments = el.querySelector('sw-attachments')!;
    expect(attachments.textContent).toContain('CR COPIL.pdf');
    expect(button('Joindre un document').disabled).toBe(true);
    expect(
      (attachments.querySelector('button[aria-label="Retirer CR COPIL"]') as HTMLButtonElement)
        .disabled,
    ).toBe(true);
  });

  it('s’ouvre sur l’énoncé de story, l’hypothèse marquée, et le découpage proposé (015)', async () => {
    fixture = TestBed.createComponent(SpecificationPage);
    fixture.componentRef.setInput('id', 's1');
    fixture.componentRef.setInput('n', '1');
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1/versions/1').flush({
      ...SPEC,
      story: {
        role: 'gestionnaire',
        capability: 'saisir un avoir',
        benefit: 'rembourser le client',
        assumed: ['BENEFIT'],
      },
      splitProposal: ['Saisir un avoir', 'Annuler un avoir'],
    });
    ctrl.expectOne('/api/sessions/s1').flush(SESSION);
    ctrl.expectOne('/api/sessions/s1/versions').flush([]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
    const story = el.querySelector('[data-testid="story"]')!;
    expect(text(story).trim()).toBe(
      'En tant que gestionnaire, je veux saisir un avoir, afin de rembourser le client (hypothèse).',
    );
    expect(story.compareDocumentPosition(section('summary')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    const split = section('split');
    expect(split.querySelector('h2')?.textContent).toBe('Découpage proposé');
    expect(Array.from(split.querySelectorAll('li')).map((li) => li.textContent)).toEqual([
      'Saisir un avoir',
      'Annuler un avoir',
    ]);
  });

  it('affiche les écarts entre sources après les écarts aux ADR, avec source, date et lien (016)', async () => {
    fixture = TestBed.createComponent(SpecificationPage);
    fixture.componentRef.setInput('id', 's1');
    fixture.componentRef.setInput('n', '1');
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1/versions/1').flush({
      ...SPEC,
      links: { ...(SPEC.links ?? {}), 'https://wiki/pages/viewpage.action?pageId=103': 'https://wiki/pages/viewpage.action?pageId=103' },
      sourceDeviations: [
        {
          reference: { ref: 'docs:x/Demande.docx', origin: 'DOCUMENTS', title: 'Demande remboursement', updatedAt: '2026-09-12T08:00:00Z' },
          interpretation: {
            ref: 'https://wiki/pages/viewpage.action?pageId=103',
            origin: 'CONFLUENCE',
            title: 'Notes de frais',
            updatedAt: null,
          },
          difference: 'La demande plafonne à 500 euros, la page à 1 000 euros.',
        },
      ],
    });
    ctrl.expectOne('/api/sessions/s1').flush(SESSION);
    ctrl.expectOne('/api/sessions/s1/versions').flush([]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();

    const deviations = section('source-deviations');
    expect(deviations.querySelector('h2')?.textContent).toBe('Écarts entre sources');
    expect(text(deviations)).toContain('Demande remboursement (SharePoint, 12 septembre 2026)');
    expect(text(deviations)).toContain('(Confluence, date inconnue)');
    expect(text(deviations)).toContain('La demande plafonne à 500 euros, la page à 1 000 euros.');
    expect(deviations.querySelector<HTMLAnchorElement>('a')!.href).toBe('https://wiki/pages/viewpage.action?pageId=103');
    expect(section('deviations').compareDocumentPosition(deviations) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('affiche les points ouverts après les hypothèses, avec responsable et échéance (021)', async () => {
    fixture = TestBed.createComponent(SpecificationPage);
    fixture.componentRef.setInput('id', 's1');
    fixture.componentRef.setInput('n', '1');
    el = fixture.nativeElement;
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1/versions/1').flush({
      ...SPEC,
      openQuestions: [
        { code: 'Q-01', question: 'Qui valide en l’absence du manager ?', owner: 'Paul D.', due: '2026-11-27', anchor: null },
        { code: 'Q-02', question: 'Quel plafond ?', owner: null, due: null, anchor: null },
      ],
    });
    ctrl.expectOne('/api/sessions/s1').flush(SESSION);
    ctrl.expectOne('/api/sessions/s1/versions').flush([]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();

    const open = section('open-questions');
    expect(open.querySelector('h2')?.textContent).toBe('Points ouverts');
    const items = [...open.querySelectorAll('li')].map(text);
    expect(items[0]).toContain('Q-01 Qui valide en l’absence du manager ? (responsable : Paul D., échéance : 27/11/2026)');
    expect(items[1]).not.toContain('(');
    expect(section('assumptions').compareDocumentPosition(open) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('chaque point affiche son élément, avec un lien qui y mène (021, US4)', async () => {
    fixture = TestBed.createComponent(SpecificationPage);
    fixture.componentRef.setInput('id', 's1');
    fixture.componentRef.setInput('n', '1');
    el = fixture.nativeElement;
    document.body.appendChild(el);
    fixture.detectChanges();
    ctrl.expectOne('/api/sessions/s1/versions/1').flush({
      ...SPEC,
      assumptions: [
        {
          code: 'H-01',
          statement: 'Le montant est TTC.',
          origin: 'TOOL_INFERENCE',
          questionId: null,
          anchor: { element: SPEC.useCases[0].code, step: 1, alternative: false },
        },
        { code: 'H-02', statement: 'Sans rattachement.', origin: 'TOOL_INFERENCE', questionId: null, anchor: null },
      ],
    });
    ctrl.expectOne('/api/sessions/s1').flush(SESSION);
    ctrl.expectOne('/api/sessions/s1/versions').flush([]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();

    const items = section('assumptions').querySelectorAll('li');
    const link = items[0].querySelector<HTMLAnchorElement>('a.element')!;
    expect(link.textContent?.trim()).toBe(`${SPEC.useCases[0].code}, étape 1`);
    expect(link.getAttribute('href')).toBe(`#${SPEC.useCases[0].code}-etape-1`);
    expect(items[1].querySelector('a.element')).toBeNull();
    link.click();
    expect(document.activeElement?.id).toBe(`${SPEC.useCases[0].code}-etape-1`);
    el.remove();
  });

  it('sans point ouvert, pas de rubrique (021)', async () => {
    await open(SESSION, []);
    expect(section('open-questions')).toBeNull();
  });

  it('sans écart entre sources, pas de rubrique (016)', async () => {
    await open(SESSION, []);
    expect(section('source-deviations')).toBeNull();
  });

  it('en-tête compact : deux actions principales, le reste dans « Autres actions », crayon pour renommer', async () => {
    await open(SESSION, []);
    const actions = Array.from(el.querySelectorAll<HTMLElement>('.actions > button')).map((b) => b.textContent?.trim());
    expect(actions).toEqual(["Discuter avec l'IA", 'Relire', 'Autres actions ▾']);
    expect(document.querySelector('.cdk-overlay-container')?.textContent ?? '').not.toContain('Supprimer cette version');
    const rename = el.querySelector<HTMLButtonElement>('button.rename-action')!;
    expect(rename.getAttribute('aria-label')).toBe('Renommer la spécification ' + SESSION.name);
    expect(rename.getAttribute('title')).toBe('Renommer');
    expect(rename.querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    expect(button('Supprimer cette version').classList).toContain('danger');
  });

  it('026 : « Retour au questionnaire » pour un ticket importé dont la rédaction est passée par les questions', async () => {
    const back = () =>
      Array.from(document.querySelectorAll('a')).find((a) => a.textContent?.trim() === 'Retour au questionnaire');
    const menu = () => {
      Array.from(document.querySelectorAll<HTMLButtonElement>('button'))
        .find((b) => b.textContent?.trim().startsWith('Autres actions'))!
        .click();
      fixture.detectChanges();
    };
    await open({ ...SESSION, origin: 'JIRA_IMPORT', progress: { answered: 0, skipped: 0, total: 0 } }, []);
    menu();
    expect(back()).toBeUndefined();
  });

  it('026 : un ticket importé puis questionné garde son questionnaire', async () => {
    await open({ ...SESSION, origin: 'JIRA_IMPORT', progress: { answered: 1, skipped: 1, total: 2 } }, []);
    Array.from(document.querySelectorAll<HTMLButtonElement>('button'))
      .find((b) => b.textContent?.trim().startsWith('Autres actions'))!
      .click();
    fixture.detectChanges();
    expect(
      Array.from(document.querySelectorAll('a')).some((a) => a.textContent?.trim() === 'Retour au questionnaire'),
    ).toBe(true);
  });

  it('renomme la spécification depuis son écran', async () => {
    await open(SESSION, []);
    button('Renommer').click();
    fixture.detectChanges();
    const input = el.querySelector('form.rename input') as HTMLInputElement;
    expect(input.value).toBe(SESSION.name);
    input.value = 'Avoirs clients';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    (el.querySelector('form.rename button[type="submit"]') as HTMLButtonElement).click();
    const req = ctrl.expectOne('/api/sessions/s1');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ name: 'Avoirs clients' });
    req.flush({ ...SESSION, name: 'Avoirs clients' });
    await settle();
    expect(el.querySelector('form.rename')).toBeNull();
    expect(text(el.querySelector('.meta')!)).toContain('Avoirs clients');
  });

  it('sans énoncé de story (versions antérieures), ni énoncé ni découpage', async () => {
    await open(SESSION, []);
    expect(el.querySelector('[data-testid="story"]')).toBeNull();
    expect(section('split')).toBeNull();
  });

  it('affiche les rubriques Architecture, Écarts aux ADR et Efforts supplémentaires', async () => {
    await open(SESSION, []);
    const architecture = section('architecture');
    expect(text(architecture)).toContain('Avoirs (propre au projet)');
    expect(text(architecture)).toContain('Référentiel client (commun)');
    expect(text(architecture)).toContain('Avoirs → Comptabilité : flux existant, via avoirs-emis');
    expect(architecture.querySelector('strong')?.textContent).toBe('flux manquant, à créer');

    const deviations = section('deviations');
    expect(deviations.querySelector('h2')?.textContent).toBe('Écarts aux ADR');
    expect(deviations.querySelector('a')?.getAttribute('href')).toBe(ADR);
    expect(text(deviations)).toContain('Les avoirs passent par Kafka');
    expect(text(deviations)).toContain('Appel direct demandé');

    const efforts = section('efforts');
    expect(efforts.querySelector('h2')?.textContent).toBe('Efforts supplémentaires (déploiement)');
    expect(text(efforts)).toContain('Avoirs : aucune instance en production, à déployer');
    expect(text(efforts)).toContain('Avoirs → Comptabilité : traverse des infrastructures');
  });

  /**
   * Bouton par son texte, ou par le début de son nom accessible (bouton icône « Renommer ») ; les
   * actions secondaires sont dans le menu « Autres actions », ouvert au besoin.
   */
  function button(label: string): HTMLButtonElement {
    const find = () =>
      Array.from(document.querySelectorAll('button')).find(
        (b) => b.textContent?.trim() === label || b.getAttribute('aria-label')?.startsWith(label + ' '),
      );
    let found = find();
    if (!found) {
      const more = Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
        b.textContent?.trim().startsWith('Autres actions'),
      );
      more?.click();
      fixture.detectChanges();
      found = find();
    }
    return found!;
  }

  /** Bouton de la boîte de confirmation ouverte : « Supprimer la spécification » existe aussi sur la page. */
  function confirmButton(label: string): HTMLButtonElement {
    return Array.from(document.querySelectorAll('mat-dialog-container button')).find(
      (b) => b.textContent?.trim() === label,
    ) as HTMLButtonElement;
  }

  async function settle(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const linked = {
    ...SESSION,
    linkedTicket: {
      issueKey: 'FACT-20',
      issueUrl: 'http://jira/browse/FACT-20',
      syncState: 'IN_SYNC',
      linkedVersionNumber: 1,
    },
  } as SessionDetail;

  it('028 : « Discuter avec l’IA » ouvre le panneau de l’agent sur la story, la proposition revient au document', async () => {
    await open(SESSION, [{ number: 1 }, { number: 2 }]);
    const agent = TestBed.inject(AgentPanelStore);
    const context = TestBed.inject(AgentContext);
    // la version affichée est le contexte de l'agent, et accueille la discussion de sa story
    expect(context.ref()).toEqual({ kind: 'VERSION', sessionId: 's1', version: 1 });
    expect(agent.host()).toMatchObject({ sessionId: 's1', displayedVersion: 1, reviewing: false });
    expect(agent.host()!.internalLink!('/sessions/s1/versions/1#nulle-part')).toBe(false);

    const navigateTo = vi.spyOn(TestBed.inject(Router), 'navigate');
    const discuss = button("Discuter avec l'IA");
    expect(discuss.getAttribute('aria-controls')).toBe('agent-panel');
    expect(discuss.getAttribute('aria-expanded')).toBe('false');
    discuss.click();
    await settle();
    ctrl.match((r) => r.url.endsWith('/discussion') || r.url.endsWith('/screen-context') || r.url.includes('/conversations'))
      .forEach((r) => r.flush(null, { status: 204, statusText: 'No Content' }));
    await settle();
    expect(agent.open()).toBe(true);
    expect(agent.story()).toBe('s1');
    expect(discuss.getAttribute('aria-expanded')).toBe('true');
    // le panneau ouvert est dans l'adresse : un rechargement le rouvre
    expect(navigateTo.mock.calls[0][1]?.queryParams).toEqual({ discussion: 1, edit: null, tour: null });

    // la proposition rédigée dans le panneau se relit à côté du document
    agent.proposal.set({ proposalId: 'p1', baseVersion: 2, proposed: SPEC, unifiedDiff: '' });
    await settle();
    expect(agent.proposal()).toBeNull();
    expect(agent.host()?.reviewing).toBe(true);
    fixture.componentInstance['discussionProposal'].set(null);

    discuss.click();
    await settle();
    expect(agent.open()).toBe(false);
    expect(navigateTo.mock.calls.at(-1)![1]?.queryParams).toEqual({ discussion: null, edit: null, tour: null });
  });

  it('une proposition en attente n’est pas quittée sans confirmation', async () => {
    await open(SESSION, [{ number: 1 }]);
    expect(await fixture.componentInstance.canLeave()).toBe(true);

    fixture.componentInstance['discussionProposal'].set({
      proposalId: 'p1',
      baseVersion: 1,
      proposed: SPEC,
      unifiedDiff: '',
    });
    await settle();
    // 012 : le sélecteur de projet passe par la même vérification que la garde de la route
    const leaving = TestBed.inject(LeaveGuard).confirm();
    await settle();
    expect(document.querySelector('mat-dialog-container')?.textContent).toContain(
      'Quitter sans appliquer la proposition ?',
    );
    confirmButton('Annuler').click();
    expect(await leaving).toBe(false);
  });

  it("supprime une version après une confirmation qui la nomme et prévient que Jira n'est pas modifié", async () => {
    await open(linked, [{ number: 1 }, { number: 3 }]);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    button('Supprimer cette version').click();
    await settle();
    const dialog = document.querySelector('mat-dialog-container')!;
    expect(dialog.textContent).toContain('Supprimer la version 1 ?');
    expect(dialog.textContent).toContain(
      'La version 1 de « Avoirs » sera supprimée définitivement.',
    );
    expect(dialog.textContent).toContain(
      "Elle est liée au ticket FACT-20 : Jira n'est pas modifié.",
    );

    // annuler ne supprime rien
    confirmButton('Annuler').click();
    await settle();
    ctrl.expectNone({ method: 'DELETE' });

    button('Supprimer cette version').click();
    await settle();
    confirmButton('Supprimer la version').click();
    await settle();
    ctrl.expectOne({ method: 'DELETE', url: '/api/sessions/s1/versions/1' }).flush(null);
    await settle();
    expect(navigate).toHaveBeenCalledWith(['/sessions', 's1', 'versions', '3']);
    expect(el.querySelector('.announce')?.textContent).toContain(
      "Version 1 supprimée. Jira n'a pas été modifié.",
    );
  });

  it('la dernière version supprimée ramène au questionnaire ; la spécification entière à la liste', async () => {
    await open(SESSION, [{ number: 1 }]);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    button('Supprimer cette version').click();
    await settle();
    expect(document.querySelector('mat-dialog-container')?.textContent).toContain(
      'Le besoin et les réponses sont gardés',
    );
    confirmButton('Supprimer la version').click();
    await settle();
    ctrl.expectOne({ method: 'DELETE', url: '/api/sessions/s1/versions/1' }).flush(null);
    await settle();
    expect(navigate).toHaveBeenCalledWith(['/sessions', 's1']);

    button('Supprimer la spécification').click();
    await settle();
    ctrl.expectOne('/api/sessions/s1/discussions/count').flush({ count: 1 });
    await settle();
    const dialog = document.querySelector('mat-dialog-container')!;
    expect(dialog.textContent).toContain(
      '« Avoirs », ses réponses et sa version seront supprimés définitivement. Elle a une discussion avec l’IA.',
    );
    // 011 : la case est cochée par défaut ; décochée, la discussion est gardée
    const keep = dialog.querySelector<HTMLInputElement>('input[type="checkbox"]')!;
    expect(keep.checked).toBe(true);
    expect(dialog.textContent).toContain('Supprimer aussi ses discussions');
    keep.click();
    await settle();
    confirmButton('Supprimer la spécification').click();
    await settle();
    ctrl.expectOne({ method: 'DELETE', url: '/api/sessions/s1?discussions=keep' }).flush(null);
    await settle();
    expect(navigate).toHaveBeenCalledWith(['/stories']);
  });

  const implemented = {
    ...SESSION,
    implementation: {
      status: 'IMPLEMENTED',
      implementedAt: '2026-11-02T10:00:00Z',
      evolvedFromSessionId: null,
    },
  } as SessionDetail;

  it('implémentée : actions verrouillées avec leur raison, et « Créer une évolution »', async () => {
    vi.spyOn(TestBed.inject(ConsentGate), 'ensure').mockResolvedValue(true);
    await open(implemented, [{ number: 1 }]);
    const reason = el.querySelector('#locked-reason')!;
    // le mois dépend de la locale du test
    expect(text(reason)).toMatch(
      /Implémentée le 2 \S+ 2026 : cette spécification est verrouillée\./,
    );
    // 028 : une story implémentée accepte encore des questions, mais n'accueille pas la proposition
    expect(button("Discuter avec l'IA").disabled).toBe(false);
    expect(TestBed.inject(AgentPanelStore).host()).toBeNull();
    for (const label of ['Créer un ticket Jira', 'Supprimer cette version']) {
      expect(button(label).disabled).toBe(true);
      expect(button(label).getAttribute('aria-describedby')).toBe('locked-reason');
    }
    expect(button('Supprimer la spécification').disabled).toBe(false);

    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    button('Créer une évolution').click();
    await settle();
    ctrl
      .expectOne({ method: 'POST', url: '/api/sessions/s1/evolutions' })
      .flush({ ...SESSION, id: 's2' });
    await settle();
    expect(navigate).toHaveBeenCalledWith(['/sessions', 's2']);
  });

  it('quitter « implémentée » demande une confirmation qui rappelle la date', async () => {
    await open(implemented, [{ number: 1 }]);
    (el.querySelector('.mat-mdc-select-trigger') as HTMLElement).click();
    await settle();
    (
      Array.from(document.querySelectorAll('mat-option')).find((o) =>
        o.textContent?.includes('En cours'),
      ) as HTMLElement
    ).click();
    await settle();
    const dialog = document.querySelector('mat-dialog-container')!;
    expect(dialog.textContent).toContain('Rétablir un statut antérieur ?');
    expect(dialog.textContent).toContain('a été implémentée le 2 novembre 2026');
    confirmButton('Rétablir').click();
    await settle();
    const req = ctrl.expectOne({ method: 'PUT', url: '/api/sessions/s1/status' });
    expect(req.request.body).toEqual({ status: 'IN_PROGRESS', confirmUnlock: true });
    req.flush({ status: 'IN_PROGRESS', implementedAt: null, evolvedFromSessionId: null });
    await settle();
    expect(el.querySelector('#locked-reason')).toBeNull();
    expect(button("Discuter avec l'IA").disabled).toBe(false);
    expect(el.querySelector('.announce')?.textContent).toContain('Statut : En cours.');
  });
});

describe('perimeterSection', () => {
  it('extrait la rubrique « Modules touchés » rendue par l’outil, jusqu’à la rubrique suivante', () => {
    const markdown = [
      '# Suspension',
      '## Architecture',
      '',
      '- Contrats/Facturation API',
      '## Modules touchés',
      '',
      '### Impactés',
      '',
      '- **facturation** (rv/modules/facturation)',
      '## Écarts aux ADR',
      '',
      '- adr-005',
    ].join('\n');
    expect(perimeterSection(markdown)).toEqual({
      title: 'Modules touchés',
      body: '### Impactés\n\n- **facturation** (rv/modules/facturation)',
    });
    expect(perimeterSection('# T\n## Affected modules\n\n### To check\n')?.body).toBe('### To check');
    expect(perimeterSection('# T\n## Architecture\n')).toBeNull();
    expect(perimeterSection(null)).toBeNull();
  });
});
