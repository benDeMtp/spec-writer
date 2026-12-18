import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { baseURL, jiraURL, stateDir, storageStatePath } from './support/env';

const KEY = 'AGD-33';
const NAME = 'Relances des devis expirés';
const SCENARIO = 'statut-agd-33';
const LOCAL_NEED =
  'Les assistantes doivent pouvoir réserver une salle de réunion pour un comité de direction, et voir les salles libres.';

/** Statut Jira du ticket simulé, selon l'état du scénario WireMock. */
const STATES: Record<string, [string, string]> = {
  Started: ['À faire', 'new'],
  revue: ['En revue', 'indeterminate'],
  fini: ['Terminé', 'done'],
  recette: ['En recette', 'indeterminate'],
};

/**
 * 033 : le statut d'une story liée suit son ticket Jira. Il est relu à l'ouverture de la page,
 * changé par une transition, refusé sans transition ; le brouillon reste aux stories non liées ; la
 * correspondance des statuts se règle par projet ; un agent change le statut par Jira (quickstart).
 */
test.describe.serial('033 statuts reliés à Jira', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let story = '';
  let local = '';
  let projectId = '';
  const headers = { Origin: baseURL };

  async function chooseStatus(label: string): Promise<void> {
    await page.getByRole('combobox', { name: "Statut d'implémentation" }).click();
    await page.getByRole('listbox').getByRole('option', { name: label, exact: true }).click();
    await expect(page.getByRole('listbox')).toHaveCount(0);
  }

  async function options(): Promise<string[]> {
    await page.getByRole('combobox', { name: "Statut d'implémentation" }).click();
    const panel = page.locator('.mat-mdc-select-panel');
    const labels = (await panel.getByRole('option').allTextContents()).map((t) => t.trim());
    await page.keyboard.press('Escape');
    await expect(panel).toHaveCount(0);
    return labels;
  }

  async function ticketState(state: string): Promise<void> {
    const r = await jira.put(`/__admin/scenarios/${SCENARIO}/state`, { data: { state } });
    expect(r.status()).toBe(200);
  }

  /** Transition qui mène au statut d'un état du scénario. */
  function transition(id: string, state: string) {
    return {
      scenarioName: SCENARIO,
      newScenarioState: state,
      request: {
        method: 'POST',
        urlPath: `/rest/api/2/issue/${KEY}/transitions`,
        bodyPatterns: [{ matchesJsonPath: `$[?(@.transition.id == '${id}')]` }],
      },
      response: { status: 204 },
    };
  }

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    jira = await request.newContext({ baseURL: jiraURL });
    await jira.post('/__admin/mappings/reset');
    for (const [state, [name, category]] of Object.entries(STATES)) {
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
              { id: '21', name: 'Relire', to: { name: 'En revue', statusCategory: { key: 'indeterminate' } } },
              { id: '31', name: 'Terminer', to: { name: 'Terminé', statusCategory: { key: 'done' } } },
              { id: '11', name: 'Rouvrir', to: { name: 'À faire', statusCategory: { key: 'new' } } },
            ],
          },
        },
      },
    });
    await jira.post('/__admin/mappings', { data: transition('21', 'revue') });
    await jira.post('/__admin/mappings', { data: transition('31', 'fini') });
    await jira.post('/__admin/mappings', { data: transition('11', 'Started') });
    await ensureCopilotConnected(page.request);
    // la story locale naît avant que Jira soit réglé : sinon sa création synchronise Jira et laisse
    // des tickets dans l'index du projet par défaut (tickets proches des parcours suivants)
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    const created = await page.request.post('/api/sessions', { headers, data: { need: LOCAL_NEED } });
    expect(created.status()).toBe(201);
    local = (await created.json()).id;
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: true } });
    const saved = await page.request.put('/api/settings/jira', {
      headers,
      data: { serverUrl: jiraURL, defaultProjectKey: 'AGD', acceptInsecureHttp: true, token: 'e2e-good-token' },
    });
    expect(saved.status()).toBe(200);
    const imported = await page.request.post(`/api/jira/issues/${KEY}/import`, { headers, data: {} });
    expect(imported.status()).toBe(201);
    const body = await imported.json();
    story = body.id;
    projectId = body.projectId;
  });

  test.afterAll(async () => {
    for (const id of [story, local]) {
      if (id) {
        await page.request.delete(`/api/sessions/${id}`, { headers });
      }
    }
    if (projectId) {
      await page.request.delete(`/api/projects/${projectId}/status-mapping`, { headers });
    }
    await page.request.delete('/api/settings/jira', { headers });
    await jira.post('/__admin/mappings/reset');
    await jira.dispose();
    await context.close();
  });

  test('1 : le statut de la story est celui du ticket, relu à l’ouverture', async () => {
    await page.goto(`/sessions/${story}`);
    const status = page.getByRole('combobox', { name: "Statut d'implémentation" });
    await expect(status).toContainText('Prête à implémenter');
    await expect(page.locator('sw-implementation-status .tracker')).toHaveText('Jira : À faire');

    await ticketState('revue');
    await page.reload();
    await expect(page.locator('sw-implementation-status .tracker')).toHaveText('Jira : En revue');
    await expect(status).toContainText('En cours');
    await expectNoA11yViolations(page);
  });

  test('2 : choisir « Implémentée » fait la transition dans Jira et verrouille la story', async () => {
    await page.goto(`/sessions/${story}`);
    await expect(page.locator('sw-implementation-status .tracker')).toHaveText('Jira : En revue');
    await chooseStatus('Implémentée');
    await expect(page.getByRole('status').filter({ hasText: 'Statut : Implémentée.' })).toBeVisible();
    await expect(page.locator('sw-implementation-status .tracker')).toHaveText('Jira : Terminé');
    await expect(page.getByRole('button', { name: 'Rédiger la spécification' })).toBeDisabled();
    const sent = await (await jira.post('/__admin/requests/count', {
      data: { method: 'POST', urlPath: `/rest/api/2/issue/${KEY}/transitions` },
    })).json();
    expect(sent.count).toBe(1);

    await chooseStatus('Prête à implémenter');
    await page.getByRole('dialog', { name: 'Rétablir un statut antérieur ?' })
      .getByRole('button', { name: 'Rétablir' })
      .click();
    await expect(page.getByRole('status').filter({ hasText: 'Statut : Prête à implémenter.' })).toBeVisible();
    await expect(page.locator('sw-implementation-status .tracker')).toHaveText('Jira : À faire');
  });

  test('3 : sans transition offerte par Jira, rien ne change', async () => {
    const empty = await (await jira.post('/__admin/mappings', {
      data: {
        priority: 1,
        request: { method: 'GET', urlPath: `/rest/api/2/issue/${KEY}/transitions` },
        response: { status: 200, headers: { 'Content-Type': 'application/json' }, jsonBody: { transitions: [] } },
      },
    })).json();
    try {
      await page.goto(`/sessions/${story}`);
      await chooseStatus('En cours');
      await expect(page.getByRole('alert').filter({ hasText: 'aucune transition' })).toBeVisible();
      await expect(page.getByRole('combobox', { name: "Statut d'implémentation" })).toContainText(
        'Prête à implémenter',
      );
    } finally {
      await jira.delete(`/__admin/mappings/${empty.id}`);
    }
  });

  test('4 : une story liée ne revient pas en brouillon ; une story locale reste en brouillon', async () => {
    await page.goto(`/sessions/${story}`);
    expect(await options()).toEqual(['Prête à implémenter', 'En cours', 'Implémentée']);

    await page.goto(`/sessions/${local}`);
    expect(await options()).toEqual(['Brouillon', 'Prête à implémenter : créer le ticket Jira']);
    await expect(page.getByText('Rédigez d’abord une version, ou importez un ticket')).toBeVisible();
    const refused = await page.request.put(`/api/sessions/${local}/status`, { headers, data: { status: 'READY' } });
    expect(refused.status()).toBe(409);
    expect((await refused.json()).code).toBe('TICKET_REQUIRED');
  });

  test('5 : « En recette » associé à « Implémentée » rend la story implémentée', async () => {
    await ticketState('recette');
    await page.goto('/projet/reglages');
    const section = page.getByRole('region', { name: 'Statuts de la story dans Jira' });
    await expect(section).toBeVisible();
    const saved = await page.request.put(`/api/projects/${projectId}/status-mapping`, {
      headers,
      data: { ready: [], inProgress: [], implemented: ['En recette'] },
    });
    expect(saved.status()).toBe(200);
    await page.reload();
    await expect(section.locator('select[name="implemented-target"]')).toHaveValue('En recette');
    await expectNoA11yViolations(page);

    await page.goto(`/sessions/${story}`);
    await expect(page.locator('sw-implementation-status .tracker')).toHaveText('Jira : En recette');
    await expect(page.getByRole('combobox', { name: "Statut d'implémentation" })).toContainText('Implémentée');
    await page.request.delete(`/api/projects/${projectId}/status-mapping`, { headers });
    await ticketState('Started');
  });

  test('6 : un agent change le statut d’une feature liée par une transition Jira', async () => {
    await page.request.post(`/api/sessions/${story}/status/refresh`, { headers });
    const before = await (await page.request.get('/api/settings/agent-access')).json();
    await page.request.put('/api/settings/agent-access', { headers, data: { enabled: true } });
    const direct = await request.newContext({ baseURL });
    try {
      const dataDir = readFileSync(join(stateDir, 'data-dir'), 'utf8').trim();
      const secret = JSON.parse(readFileSync(join(dataDir, 'agent-endpoint.json'), 'utf8')).secret as string;
      // comme la passerelle MCP : sans cookie ni Origin
      const agent = { Authorization: `Bearer ${secret}`, 'X-Agent-Name': 'E2E 033' };
      const feature = await direct.get(`/api/agent/features/${story}`, { headers: agent });
      expect(feature.status()).toBe(200);
      expect(await feature.json()).toMatchObject({ status: 'READY', trackerStatus: 'À faire' });

      const moved = await direct.put(`/api/agent/features/${story}/status`, {
        headers: agent,
        data: { status: 'IN_PROGRESS' },
      });
      expect(moved.status()).toBe(200);
      expect(await moved.json()).toMatchObject({ status: 'IN_PROGRESS', story: null });
      const read = await (await direct.get(`/api/agent/features/${story}`, { headers: agent })).json();
      expect(read.trackerStatus).toBe('En revue');
    } finally {
      await direct.dispose();
      await page.request.put('/api/settings/agent-access', { headers, data: { enabled: before.enabled } });
    }
  });
});
