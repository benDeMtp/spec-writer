import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { proposeThroughDiscussion } from './support/discussion';
import { baseURL, jiraURL, storageStatePath } from './support/env';

const TECH_NEED =
  'E2E-TECH Migrer le déploiement continu des modules de Jenkins vers GitLab CI et le chart Helm commun, ' +
  'en gardant les mêmes environnements de recette et de production.';
const RETRAIT_NEED =
  'E2E-RETRAIT L’équipe de livraison doit pouvoir suivre l’état des déploiements de chaque module, ' +
  'pour réagir vite quand un déploiement échoue en recette.';
const KEY = 'MIG-12';

/**
 * 030 : story fonctionnelle ou technique (quickstart 1 à 5). La suite de l'outil sur une story
 * technique (quickstart 6) est couverte par `TaskResourceIT` : export, aperçu Jira, tâches, séance.
 */
test.describe.serial('030 story technique', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let technical = '';
  let functional = '';
  let imported = '';
  const headers = { Origin: baseURL };

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    jira = await request.newContext({ baseURL: jiraURL });
    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
  });

  test.afterAll(async () => {
    for (const id of [technical, functional, imported].filter(Boolean)) {
      await page.request.delete(`/api/sessions/${id}`, { headers });
    }
    await page.request.delete('/api/settings/jira', { headers });
    await jira.post('/__admin/mappings/reset');
    await jira.dispose();
    await context.close();
  });

  async function generate(need: string, nature: 'Fonctionnelle' | 'Technique'): Promise<string> {
    await page.goto('/nouveau');
    await page.getByLabel('Votre besoin').fill(need);
    const natures = page.getByRole('group', { name: 'Nature de la story' });
    await expect(natures.getByRole('radio', { name: 'Fonctionnelle' })).toBeChecked();
    await natures.getByRole('radio', { name: nature }).check();
    await page.getByRole('button', { name: 'Commencer le questionnaire' }).click();
    await expect(page).toHaveURL(/\/sessions\/[0-9a-f-]{36}$/);
    const id = new URL(page.url()).pathname.split('/').pop()!;
    await page.getByRole('button', { name: 'Générer la spécification' }).click();
    await expect(page).toHaveURL(/\/versions\/1$/);
    return id;
  }

  test('Q1 : une story technique est rédigée sans use case, avec ses cas d’acceptation', async () => {
    await page.goto('/nouveau');
    await expect(page.getByRole('group', { name: 'Nature de la story' })).toBeVisible();
    await expectNoA11yViolations(page);

    technical = await generate(TECH_NEED, 'Technique');
    await expect(page.getByRole('heading', { level: 1, name: 'Migration de la CD vers GitLab CI' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Use cases' })).toHaveCount(0);
    await expect(page.getByRole('heading', { name: 'Scénarios', exact: true })).toHaveCount(0);
    const acceptance = page.getByRole('region', { name: 'Cas d\'acceptation' });
    await expect(acceptance).toContainText('Déploiement par le chart commun');
    await expect(page.getByRole('button', { name: /^Nature : Technique/ })).toBeVisible();
    await expectNoA11yViolations(page);

    await page.goto('/stories');
    const item = page.locator('li').filter({ hasText: 'Migration de la CD vers GitLab CI' });
    await expect(item.getByTestId('nature-badge')).toHaveText('Technique');
    await page.getByLabel('Nature').selectOption('FUNCTIONAL');
    await expect(item).toHaveCount(0);
    await page.getByLabel('Nature').selectOption('TECHNICAL');
    await expect(item).toBeVisible();
  });

  test('Q1 bis (US3) : une révision ajoute deux cas d’acceptation à la story technique', async () => {
    const { proposalId } = await proposeThroughDiscussion(
      page.request,
      headers,
      technical,
      'E2E-DISCUSSION E2E-ACCEPTATION Ajoute les cas de la suppression des jobs et du retour arrière.',
    );
    const applied = await page.request.post(`/api/sessions/${technical}/ai-edits/${proposalId}/accept`, { headers });
    expect(applied.status(), await applied.text()).toBe(201);
    await page.goto(`/sessions/${technical}/versions/2`);
    const acceptance = page.getByRole('region', { name: 'Cas d\'acceptation' });
    await expect(acceptance).toContainText('Anciens jobs supprimés');
    await expect(acceptance).toContainText('Retour arrière');
    await expect(page.getByRole('heading', { name: 'Use cases' })).toHaveCount(0);
  });

  test('Q2 et Q3 : une story fonctionnelle refuse de perdre ses use cases, puis passe en technique', async () => {
    functional = await generate(RETRAIT_NEED, 'Fonctionnelle');
    await expect(page.getByRole('heading', { level: 3, name: /UC-01/ }).first()).toBeVisible();

    await page.getByRole('button', { name: "Discuter avec l'IA" }).click();
    const panel = page.locator('sw-discussion-panel');
    const composer = panel.getByLabel('Votre question');
    await composer.fill('E2E-RETRAIT Retire les use cases, les scénarios et le « En tant que… ».');
    await composer.press('Enter');
    await expect(panel.locator('li.answer').last().locator('.note')).toContainText(
      'sans use case, scénario ni énoncé de story',
    );

    await panel.getByRole('button', { name: 'Proposer une nouvelle version' }).click();
    await panel.getByRole('group', { name: 'Changements à intégrer' })
      .getByRole('button', { name: 'Rédiger la version' }).click();
    const problem = panel.getByTestId('discussion-problem');
    await expect(problem).toContainText('Une story fonctionnelle garde au moins un use case', { timeout: 30_000 });
    await expectNoA11yViolations(page);

    await problem.getByRole('button', { name: 'Passer en story technique' }).click();
    await expect(problem).toContainText('La story est maintenant technique. Réessayez la rédaction.');
    await expect(page.getByRole('button', { name: /^Nature : Technique/ })).toBeVisible();
    await problem.getByRole('button', { name: 'Réessayer' }).click();

    const review = page.locator('sw-proposal-review');
    await expect(page.getByRole('heading', { name: 'Nouvelle version proposée' })).toBeFocused();
    await review.getByRole('button', { name: 'Appliquer' }).click();
    await expect(page).toHaveURL(new RegExp(`/sessions/${functional}/versions/2`));
    await expect(page.getByRole('heading', { name: 'Use cases' })).toHaveCount(0);
  });

  test('Q4 : repasser en fonctionnelle demande confirmation, les versions restent', async () => {
    await page.goto(`/sessions/${functional}/versions/2`);
    await page.getByRole('button', { name: /^Nature : Technique/ }).click();
    await page.getByRole('menuitem', { name: 'Fonctionnelle' }).click();
    const confirm = page.getByRole('dialog', { name: 'Passer en story fonctionnelle ?' });
    await expect(confirm).toContainText('La prochaine version devra contenir des use cases');
    // l'animation d'ouverture terminée, les couleurs sont les couleurs finales
    await expect(page.locator('.mat-mdc-dialog-container')).toHaveClass(/mdc-dialog--open/);
    await expect(page.locator('.mat-mdc-dialog-container')).not.toHaveClass(/mdc-dialog--opening/);
    await expectNoA11yViolations(page);
    await confirm.getByRole('button', { name: 'Confirmer' }).click();
    await expect(page.getByRole('button', { name: /^Nature : Fonctionnelle/ })).toBeVisible();
    await expect(page.getByRole('status').filter({ hasText: 'La story est maintenant fonctionnelle' })).toHaveCount(1);
    const versions = await (await page.request.get(`/api/sessions/${functional}/versions`)).json();
    expect(versions).toHaveLength(2);
  });

  test('Q5 : un ticket d’un type technique réglé pour le projet est importé en story technique', async () => {
    await jira.post('/__admin/mappings/reset');
    await jira.post('/__admin/mappings', {
      data: {
        request: { method: 'GET', urlPath: `/rest/api/2/issue/${KEY}` },
        response: {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
          jsonBody: {
            key: KEY,
            fields: {
              summary: 'Monter la version de Java des modules',
              description: 'Passer les modules en Java 25.',
              updated: '2026-12-01T09:00:00.000+0000',
              issuetype: { name: 'Tâche technique' },
            },
          },
        },
      },
    });
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: true } });
    const saved = await page.request.put('/api/settings/jira', {
      headers,
      data: { serverUrl: jiraURL, defaultProjectKey: 'MIG', acceptInsecureHttp: true, token: 'e2e-good-token' },
    });
    expect(saved.status()).toBe(200);

    await page.goto('/projet/reglages');
    const section = page.getByRole('region', { name: 'Stories techniques' });
    await section.getByLabel('Types, séparés par des virgules').fill('Tâche technique, Spike');
    await section.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(section.getByRole('status')).not.toBeEmpty();
    await expectNoA11yViolations(page);

    await page.goto(`/jira/${KEY}`);
    await page.getByRole('button', { name: 'Importer' }).click();
    await expect(page).toHaveURL(/\/sessions\/[^/]+$/);
    imported = new URL(page.url()).pathname.split('/').pop()!;
    const story = await (await page.request.get(`/api/sessions/${imported}`)).json();
    expect(story.nature).toBe('TECHNICAL');
  });
});
