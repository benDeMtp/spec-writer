import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { baseURL, jiraURL, stateDir, storageStatePath } from './support/env';

const KEY = 'AGD-32';
const NAME = 'Relances des devis expirés';
const SCENARIO = 'statut-agd-32';

/**
 * 032 : une story importée telle quelle, sans version, change de statut depuis sa page. Implémentée,
 * elle est verrouillée et dite « Terminée » ; en sortir se confirme (quickstart).
 */
test.describe.serial('032 statut d’une story pas encore rédigée', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let story = '';
  const headers = { Origin: baseURL };

  async function chooseStatus(label: string): Promise<void> {
    await page.getByRole('combobox', { name: "Statut d'implémentation" }).click();
    await page.getByRole('listbox').getByRole('option', { name: label, exact: true }).click();
    await expect(page.getByRole('listbox')).toHaveCount(0);
  }

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    jira = await request.newContext({ baseURL: jiraURL });
    await jira.post('/__admin/mappings/reset');
    // 033 : la story liée suit le statut de son ticket, changé par transition
    const states: Record<string, [string, string]> = { Started: ['À faire', 'new'], fini: ['Terminé', 'done'] };
    for (const [state, [name, category]] of Object.entries(states)) {
      await jira.post('/__admin/mappings', {
        data: {
          scenarioName: SCENARIO,
          requiredScenarioState: state,
          request: { method: 'GET', urlPath: `/rest/api/2/issue/${KEY}` },
          response: {
            status: 200,
            headers: { 'Content-Type': 'application/json' },
            jsonBody: {
              key: KEY,
              fields: {
                summary: NAME,
                description: 'Les commerciaux relancent les devis expirés depuis plus de 30 jours.',
                updated: '2026-12-01T09:00:00.000+0000',
                status: { name, statusCategory: { key: category } },
              },
            },
          },
        },
      });
    }
    await jira.post('/__admin/mappings', {
      data: {
        request: { method: 'GET', urlPath: `/rest/api/2/issue/${KEY}/transitions` },
        response: {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
          jsonBody: {
            transitions: [
              { id: '31', name: 'Terminer', to: { name: 'Terminé', statusCategory: { key: 'done' } } },
              { id: '11', name: 'Rouvrir', to: { name: 'À faire', statusCategory: { key: 'new' } } },
            ],
          },
        },
      },
    });
    for (const [id, state] of [['31', 'fini'], ['11', 'Started']]) {
      await jira.post('/__admin/mappings', {
        data: {
          scenarioName: SCENARIO,
          newScenarioState: state,
          request: {
            method: 'POST',
            urlPath: `/rest/api/2/issue/${KEY}/transitions`,
            bodyPatterns: [{ matchesJsonPath: `$[?(@.transition.id == '${id}')]` }],
          },
          response: { status: 204 },
        },
      });
    }
    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: true } });
    const saved = await page.request.put('/api/settings/jira', {
      headers,
      data: { serverUrl: jiraURL, defaultProjectKey: 'AGD', acceptInsecureHttp: true, token: 'e2e-good-token' },
    });
    expect(saved.status()).toBe(200);
    const imported = await page.request.post(`/api/jira/issues/${KEY}/import`, { headers, data: {} });
    expect(imported.status()).toBe(201);
    story = (await imported.json()).id;
  });

  test.afterAll(async () => {
    if (story) {
      await page.request.delete(`/api/sessions/${story}`, { headers });
    }
    await page.request.delete('/api/settings/jira', { headers });
    await jira.post('/__admin/mappings/reset');
    await jira.dispose();
    await context.close();
  });

  test('P1 : « Implémentée » depuis la page de la story verrouille sa rédaction', async () => {
    await page.goto(`/sessions/${story}`);
    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
    const status = page.getByRole('combobox', { name: "Statut d'implémentation" });
    // 033 : liée à Jira, la story a le statut de son ticket (« À faire »)
    await expect(status).toContainText('Prête à implémenter');
    await expect(page.getByRole('button', { name: 'Rédiger la spécification' })).toBeEnabled();

    await chooseStatus('Implémentée');
    await expect(page.getByRole('status').filter({ hasText: 'Statut : Implémentée.' })).toBeVisible();
    await expect(page.locator('#locked-reason')).toContainText('cette spécification est implémentée');
    await expect(page.getByRole('button', { name: 'Rédiger la spécification' })).toBeDisabled();
    await expectNoA11yViolations(page);

    // le serveur refuse aussi la rédaction (FR-004)
    const refused = await page.request.post(`/api/sessions/${story}/questioning`, { headers, data: {} });
    expect(refused.status()).toBe(409);
    expect((await refused.json()).code).toBe('SPECIFICATION_LOCKED');
  });

  test('P2 : la story implémentée est dite « Terminée » et quitte les stories en cours', async () => {
    await page.goto('/');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Accueil');
    await expect(page.getByRole('region', { name: 'Stories en cours' })).not.toContainText(NAME);

    await page.goto('/stories');
    await page.getByLabel('Étape').selectOption({ label: 'Terminées' });
    await expect(page.locator('ul.sessions > li').filter({ hasText: NAME })).toHaveCount(1);
  });

  test('P3 : quitter « Implémentée » se confirme, et la rédaction revient', async () => {
    await page.goto(`/sessions/${story}`);
    await chooseStatus('Prête à implémenter');
    const dialog = page.getByRole('dialog', { name: 'Rétablir un statut antérieur ?' });
    await expect(dialog).toContainText('a été implémentée le');
    await dialog.getByRole('button', { name: 'Annuler' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(page.getByRole('combobox', { name: "Statut d'implémentation" })).toContainText('Implémentée');
    await expect(page.getByRole('button', { name: 'Rédiger la spécification' })).toBeDisabled();

    await chooseStatus('Prête à implémenter');
    await page.getByRole('dialog', { name: 'Rétablir un statut antérieur ?' })
      .getByRole('button', { name: 'Rétablir' })
      .click();
    await expect(page.getByRole('status').filter({ hasText: 'Statut : Prête à implémenter.' })).toBeVisible();
    await expect(page.locator('#locked-reason')).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Rédiger la spécification' })).toBeEnabled();
  });

  test('P4 : prête, la story sans version est servie aux agents de code (MCP)', async () => {
    const before = await (await page.request.get('/api/settings/agent-access')).json();
    await page.request.put('/api/settings/agent-access', { headers, data: { enabled: true } });
    try {
      const dataDir = readFileSync(join(stateDir, 'data-dir'), 'utf8').trim();
      const secret = JSON.parse(readFileSync(join(dataDir, 'agent-endpoint.json'), 'utf8')).secret as string;
      // comme la passerelle MCP : sans cookie ni Origin, que l'API des agents refuse
      const agent = { Authorization: `Bearer ${secret}`, 'X-Agent-Name': 'E2E 032' };
      const direct = await request.newContext({ baseURL });
      const projectId = (await (await page.request.get(`/api/sessions/${story}`)).json()).projectId;

      const listed = await direct.get(`/api/agent/projects/${projectId}/features`, { headers: agent });
      expect(listed.status()).toBe(200);
      const feature = (await listed.json()).find((f: { id: string }) => f.id === story);
      expect(feature).toMatchObject({ title: NAME, status: 'READY', latestVersion: 0, written: false });

      const content = await direct.get(`/api/agent/features/${story}`, { headers: agent });
      expect(content.status()).toBe(200);
      expect(JSON.stringify(await content.json())).toContain('relancent les devis expirés');
      await direct.dispose();
    } finally {
      await page.request.put('/api/settings/agent-access', { headers, data: { enabled: before.enabled } });
    }
  });
});
