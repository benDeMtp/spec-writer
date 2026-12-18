import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { baseURL, jiraURL, stateDir, storageStatePath } from './support/env';

const DEFAULT_PROJECT = '00000000-0000-0000-0000-000000000001';
const JSON_HEADERS = { 'Content-Type': 'application/json' };
const SCENARIO = 'statut-tsi-2';

interface Feature {
  id: string;
  source: string;
  key: string | null;
  status: string;
  sprint: string | null;
  written: boolean;
}

/** Ticket Jira au format de /rest/api/2/search, avec son parent s'il en a un. */
function issue(key: string, summary: string, updated: string, options: { category?: string; parent?: string } = {}) {
  const category = options.category ?? 'new';
  return {
    key,
    fields: {
      summary,
      description: `h2. Besoin\nLe commercial suit ${summary.toLowerCase()} depuis la fiche du client, sans ressaisie.`,
      status: {
        name: category === 'done' ? 'Terminé' : category === 'indeterminate' ? 'En cours' : 'À faire',
        statusCategory: { key: category },
      },
      issuetype: { name: options.parent ? 'Sous-tâche' : 'Story' },
      updated,
      ...(options.parent ? { parent: { key: options.parent } } : {}),
    },
  };
}

/**
 * 034 (quickstart 1 à 7) : les tickets du projet Jira `TSI` sont servis aux agents sans import.
 * TSI-1 est dans le sprint actif, TSI-2 hors sprint et plus récent, TSI-3 terminé, TSI-4 sous-tâche
 * de TSI-1. Une écriture d'agent sur TSI-2 l'importe tel quel ; « Traiter » importe TSI-1.
 */
test.describe.serial('034 tickets servis aux agents sans import', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let direct: APIRequestContext;
  let projectId = '';
  let agentAccess = false;
  const headers = { Origin: baseURL };
  let agent: Record<string, string> = {};

  async function stub(mapping: object, priority = 1): Promise<void> {
    const created = await jira.post('/__admin/mappings', { data: { priority, ...mapping } });
    expect(created.status()).toBe(201);
  }

  async function features(sprint = false): Promise<Feature[]> {
    const r = await direct.get(`/api/agent/projects/${projectId}/features${sprint ? '?sprint=true' : ''}`, {
      headers: agent,
    });
    expect(r.status()).toBe(200);
    return r.json();
  }

  /** Stories du projet courant, celui du test. */
  async function stories(): Promise<number> {
    const r = await page.request.get('/api/sessions');
    expect(r.status()).toBe(200);
    return ((await r.json()) as unknown[]).length;
  }

  test.beforeAll(async ({ browser }) => {
    test.setTimeout(180_000);
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    jira = await request.newContext({ baseURL: jiraURL });
    direct = await request.newContext({ baseURL });
    await jira.post('/__admin/mappings/reset');
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: true } });
    // l'import tel quel n'appelle pas le modèle
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: false } });
    const saved = await page.request.put('/api/settings/jira', {
      headers,
      data: { serverUrl: jiraURL, defaultProjectKey: 'PROJ', acceptInsecureHttp: true, token: 'e2e-good-token' },
    });
    expect(saved.status()).toBe(200);
    await stub({
      request: { method: 'GET', urlPath: '/rest/api/2/project/TSI' },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { key: 'TSI' } },
    });
    const now = Date.now();
    const at = (minutes: number) => new Date(now - minutes * 60_000).toISOString().replace('Z', '+0000');
    const all = [
      issue('TSI-1', 'Relances automatiques', at(40)),
      issue('TSI-2', 'Tableau des relances', at(5)),
      issue('TSI-3', 'Export des relances', at(10), { category: 'done' }),
      issue('TSI-4', 'Gabarit du courriel', at(20), { parent: 'TSI-1' }),
    ];
    await stub({
      request: {
        method: 'GET',
        urlPath: '/rest/api/2/search',
        queryParameters: { jql: { matches: 'project = TSI( AND .*)? ORDER BY (updated|key) ASC' } },
      },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { startAt: 0, maxResults: 200, total: 4, issues: all } },
    });
    await stub({
      request: { method: 'GET', urlPath: '/rest/api/2/issue/TSI-1' },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: all[0] },
    });
    // TSI-2 passe « En cours » par la transition 21
    for (const [state, category] of [['Started', 'new'], ['en cours', 'indeterminate']]) {
      await stub({
        scenarioName: SCENARIO,
        requiredScenarioState: state,
        request: { method: 'GET', urlPath: '/rest/api/2/issue/TSI-2' },
        response: {
          status: 200,
          headers: JSON_HEADERS,
          jsonBody: issue('TSI-2', 'Tableau des relances', at(5), { category }),
        },
      });
    }
    await stub({
      request: { method: 'GET', urlPath: '/rest/api/2/issue/TSI-2/transitions' },
      response: {
        status: 200,
        headers: JSON_HEADERS,
        jsonBody: {
          transitions: [{ id: '21', name: 'Commencer', to: { name: 'En cours', statusCategory: { key: 'indeterminate' } } }],
        },
      },
    });
    await stub({
      scenarioName: SCENARIO,
      newScenarioState: 'en cours',
      request: { method: 'POST', urlPath: '/rest/api/2/issue/TSI-2/transitions' },
      response: { status: 204 },
    });
    await stub({
      request: { method: 'GET', urlPath: '/rest/agile/1.0/board', queryParameters: { projectKeyOrId: { equalTo: 'TSI' } } },
      response: {
        status: 200,
        headers: JSON_HEADERS,
        jsonBody: { maxResults: 50, startAt: 0, isLast: true, values: [{ id: 34, name: 'TSI board', type: 'scrum' }] },
      },
    });
    await stub({
      request: { method: 'GET', urlPath: '/rest/agile/1.0/board/34/sprint', queryParameters: { state: { equalTo: 'active' } } },
      response: {
        status: 200,
        headers: JSON_HEADERS,
        jsonBody: {
          maxResults: 50,
          startAt: 0,
          isLast: true,
          values: [{ id: 434, name: 'Sprint 34', state: 'active', startDate: '2026-12-08T09:00:00.000+01:00' }],
        },
      },
    });
    await stub({
      request: { method: 'GET', urlPath: '/rest/agile/1.0/board/34/sprint/434/issue' },
      response: {
        status: 200,
        headers: JSON_HEADERS,
        jsonBody: { startAt: 0, maxResults: 100, total: 2, issues: [{ key: 'TSI-1' }, { key: 'TSI-4' }] },
      },
    });
    const created = await page.request.post('/api/projects', {
      headers,
      data: { name: 'Tickets sans import', jiraProjectKey: 'TSI' },
    });
    expect(created.status()).toBe(201);
    projectId = (await created.json()).id;
    await page.request.put('/api/projects/current', { headers, data: { projectId } });

    // synchronisation Jira du projet, sprints compris
    await expect(async () => {
      const started = await page.request.post(`/api/projects/${projectId}/indexations`, {
        headers,
        data: { mode: 'INCREMENTAL', sources: ['JIRA'] },
      });
      expect([202, 409]).toContain(started.status());
      await expect
        .poll(
          async () => {
            const r = await page.request.get(`/api/projects/${projectId}/indexations/current`);
            return r.status() === 404 ? 'NONE' : (await r.json()).status;
          },
          { timeout: 60_000 },
        )
        .not.toBe('RUNNING');
      const view = await (await page.request.get(`/api/projects/${projectId}/sprint`)).json();
      expect(view.outcome).toBe('AVAILABLE');
    }).toPass({ timeout: 150_000 });

    agentAccess = (await (await page.request.get('/api/settings/agent-access')).json()).enabled;
    await page.request.put('/api/settings/agent-access', { headers, data: { enabled: true } });
    const dataDir = readFileSync(join(stateDir, 'data-dir'), 'utf8').trim();
    const secret = JSON.parse(readFileSync(join(dataDir, 'agent-endpoint.json'), 'utf8')).secret as string;
    // comme la passerelle MCP : sans cookie ni Origin
    agent = { Authorization: `Bearer ${secret}`, 'X-Agent-Name': 'E2E 034' };
  });

  test.afterAll(async () => {
    await page.request.put('/api/settings/agent-access', { headers, data: { enabled: agentAccess } });
    await page.request.put('/api/projects/current', { headers, data: { projectId: DEFAULT_PROJECT } });
    await page.request.delete(`/api/projects/${projectId}?sessions=DELETE`, { headers });
    await page.request.delete('/api/settings/jira', { headers });
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: false } });
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    await jira.post('/__admin/mappings/reset');
    await jira.dispose();
    await direct.dispose();
    await context.close();
  });

  test('1, 3, 6 : tickets non repris listés, le sprint d’abord ; terminé et sous-tâche absents', async () => {
    const listed = await features();
    expect(listed.map((f) => f.id)).toEqual(['TSI-1', 'TSI-2']);
    expect(listed[0]).toMatchObject({ source: 'TICKET', key: 'TSI-1', status: 'READY', sprint: 'Sprint 34', written: false });
    expect(listed[1]).toMatchObject({ source: 'TICKET', key: 'TSI-2', sprint: null });
    expect((await features(true)).map((f) => f.id)).toEqual(['TSI-1']);
    expect(await stories()).toBe(0);
  });

  test('2 : lecture d’un ticket par sa clé, texte relu dans Jira, rien de créé', async () => {
    const read = await direct.get('/api/agent/features/TSI-2', { headers: agent });
    expect(read.status()).toBe(200);
    const content = await read.json();
    expect(content).toMatchObject({ id: 'TSI-2', source: 'TICKET', written: false, version: 0 });
    expect(content.markdown).toContain('# Tableau des relances');
    expect(content.markdown).toContain('depuis la fiche du client');
    const refused = await direct.get('/api/agent/features/TSI-3', { headers: agent });
    expect(refused.status()).toBe(404);
    expect(await stories()).toBe(0);
  });

  test('4, 5 : la première écriture importe le ticket une seule fois, puis la clé désigne la story', async () => {
    const moved = await direct.put('/api/agent/features/TSI-2/status', { headers: agent, data: { status: 'IN_PROGRESS' } });
    expect(moved.status()).toBe(200);
    const story = (await moved.json()).id as string;
    expect(await moved.json()).toMatchObject({ status: 'IN_PROGRESS' });
    const transitions = await jira.post('/__admin/requests/count', {
      data: { method: 'POST', urlPath: '/rest/api/2/issue/TSI-2/transitions' },
    });
    expect((await transitions.json()).count).toBe(1);

    const again = await direct.put('/api/agent/features/TSI-2/status', { headers: agent, data: { status: 'IN_PROGRESS' } });
    expect(again.status()).toBe(200);
    expect((await again.json()).id).toBe(story);
    expect(await stories()).toBe(1);

    const byKey = await (await direct.get('/api/agent/features/TSI-2', { headers: agent })).json();
    const byId = await (await direct.get(`/api/agent/features/${story}`, { headers: agent })).json();
    expect(byKey).toMatchObject({ id: story, source: 'STORY' });
    expect(byKey.markdown).toBe(byId.markdown);
    const listed = await features();
    expect(listed.filter((f) => f.key === 'TSI-2').map((f) => f.source)).toEqual(['STORY']);
  });

  test('7 : « Traiter » dans l’onglet Tickets importe tel quel et ouvre la story', async () => {
    await page.goto('/stories/tickets');
    const row = page.locator('tbody tr:not(.subtask)').filter({ hasText: 'TSI-1' });
    await expect(row.getByRole('link', { name: 'Voir le ticket' })).toHaveAttribute('href', '/jira/TSI-1');
    await expectNoA11yViolations(page);
    await row.getByRole('button', { name: 'Traiter TSI-1' }).click();
    await expect(page).toHaveURL(/\/sessions\/[0-9a-f-]{36}$/);
    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
    await expectNoA11yViolations(page);
  });
});
