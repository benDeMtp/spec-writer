import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { baseURL, jiraURL, storageStatePath } from './support/env';

const KEY = 'AGD-7';

/**
 * 026 : un ticket Jira importé tel quel (quickstart P1, P2) : sans consentement Copilot ni appel au
 * modèle, la story s'ouvre avec le texte du ticket et apparaît « Pas encore rédigée » dans la liste.
 */
test.describe.serial('026 import tel quel', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let story = '';
  const headers = { Origin: baseURL };

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    jira = await request.newContext({ baseURL: jiraURL });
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
              summary: 'Conflits d’agenda des commerciaux',
              description:
                'h2. Besoin\nLes commerciaux sont alertés quand un rendez-vous chevauche une tâche planifiée.\n||Cas||Alerte||\n|Chevauchement|Oui|',
              updated: '2026-11-30T09:00:00.000+0000',
            },
          },
        },
      },
    });
    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: true } });
    // l'import tel quel n'a pas besoin de Copilot
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: false } });
    const saved = await page.request.put('/api/settings/jira', {
      headers,
      data: { serverUrl: jiraURL, defaultProjectKey: 'AGD', acceptInsecureHttp: true, token: 'e2e-good-token' },
    });
    expect(saved.status()).toBe(200);
  });

  test.afterAll(async () => {
    if (story) {
      await page.request.delete(`/api/sessions/${story}`, { headers });
    }
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    await page.request.delete('/api/settings/jira', { headers });
    await jira.post('/__admin/mappings/reset');
    await jira.dispose();
    await context.close();
  });

  test('026 US1 : « Importer » reprend le ticket tel quel, sans Copilot', async () => {
    await page.goto(`/jira/${KEY}`);
    await expect(page.getByText('La story sera ajoutée au projet')).toBeVisible();
    await page.getByRole('button', { name: 'Importer' }).click();
    await expect(page).toHaveURL(/\/sessions\/[^/]+$/);
    story = new URL(page.url()).pathname.split('/').pop()!;

    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
    const text = page.getByRole('article', { name: 'Texte du ticket' });
    await expect(text).toContainText('chevauche une tâche planifiée');
    await expect(text.getByRole('table')).toBeVisible();
    await expect(page.getByRole('link', { name: new RegExp(KEY) })).toHaveAttribute('href', /browse\/AGD-7$/);
    await expect(page.getByRole('button', { name: 'Rédiger la spécification' })).toBeVisible();
    await expectNoA11yViolations(page);

    // un second import mène à la même story
    const again = await page.request.post(`/api/jira/issues/${KEY}/import`, { headers, data: {} });
    expect(again.status()).toBe(200);
    expect((await again.json()).id).toBe(story);
  });

  test('026 US2 : la story est « Pas encore rédigée » dans la liste des spécifications', async () => {
    await page.goto('/sessions');
    const item = page.locator('li').filter({ hasText: 'Conflits d’agenda des commerciaux' });
    await expect(item).toContainText('Pas encore rédigée');
    await item.getByRole('link', { name: 'Reprendre' }).click();
    await expect(page).toHaveURL(new RegExp(`/sessions/${story}$`));
    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
    await expectNoA11yViolations(page);
  });
});
