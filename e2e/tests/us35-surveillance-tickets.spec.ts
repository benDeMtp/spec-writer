import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { baseURL, jiraURL, stateDir, storageStatePath } from './support/env';

const DEFAULT_PROJECT = '00000000-0000-0000-0000-000000000001';
const JSON_HEADERS = { 'Content-Type': 'application/json' };
const TEXT = 'h2. Besoin\nLe commercial relance automatiquement les devis expirés depuis plus de trente jours.';

/**
 * 035 (quickstart 1 à 5, 7) : un ticket en travail est relu toutes les 2 s en `%e2e`. Son texte
 * change dans le simulateur : bandeau avec le diff, étape de l'accueil, confirmation avant de
 * rédiger ; « Je les intègre moi-même » retire l'alerte ; l'agent qui l'avait lu doit le relire.
 * Le conflit à l'envoi (quickstart 6) est couvert par us6 V13.
 */
test.describe.serial('035 surveillance des tickets en travail', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let direct: APIRequestContext;
  let projectId = '';
  let story = '';
  let agentAccess = false;
  let minute = 0;
  const headers = { Origin: baseURL };
  let agent: Record<string, string> = {};
  const mappings = new Map<string, string>();

  /** Crée ou remplace le stub nommé, pour faire changer le ticket dans le simulateur. */
  async function put(name: string, mapping: object): Promise<void> {
    const id = mappings.get(name);
    if (id) {
      const replaced = await jira.put(`/__admin/mappings/${id}`, { data: mapping });
      expect(replaced.status()).toBe(200);
      return;
    }
    const created = await jira.post('/__admin/mappings', { data: mapping });
    expect(created.status()).toBe(201);
    mappings.set(name, (await created.json()).id);
  }

  /** Ticket WAT-1 dans Jira : texte, statut, et une date de modification qui avance à chaque appel. */
  async function ticket(description: string, status = 'À faire'): Promise<void> {
    minute++;
    const updated = new Date(Date.UTC(2026, 11, 18, 9, minute)).toISOString().replace('Z', '+0000');
    const issue = {
      key: 'WAT-1',
      fields: {
        summary: 'Relances des devis',
        description,
        status: { name: status, statusCategory: { key: 'new' } },
        issuetype: { name: 'Story' },
        updated,
      },
    };
    await put('issue', {
      request: { method: 'GET', urlPath: '/rest/api/2/issue/WAT-1' },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: issue },
    });
    await put('search', {
      request: {
        method: 'GET',
        urlPath: '/rest/api/2/search',
        queryParameters: { jql: { matches: 'project = WAT AND key in .*' } },
      },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { startAt: 0, maxResults: 50, total: 1, issues: [issue] } },
    });
  }

  const banner = () => page.getByRole('region', { name: /Le ticket WAT-1 a changé dans Jira/ });

  test.beforeAll(async ({ browser }) => {
    test.setTimeout(120_000);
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
    await put('project', {
      request: { method: 'GET', urlPath: '/rest/api/2/project/WAT' },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { key: 'WAT' } },
    });
    await ticket(TEXT);
    const created = await page.request.post('/api/projects', {
      headers,
      data: { name: 'Surveillance des tickets', jiraProjectKey: 'WAT' },
    });
    expect(created.status()).toBe(201);
    projectId = (await created.json()).id;
    await page.request.put('/api/projects/current', { headers, data: { projectId } });
    const imported = await page.request.post('/api/jira/issues/WAT-1/import', { headers });
    expect(imported.status()).toBe(201);
    story = (await imported.json()).id;

    agentAccess = (await (await page.request.get('/api/settings/agent-access')).json()).enabled;
    await page.request.put('/api/settings/agent-access', { headers, data: { enabled: true } });
    const dataDir = readFileSync(join(stateDir, 'data-dir'), 'utf8').trim();
    const secret = JSON.parse(readFileSync(join(dataDir, 'agent-endpoint.json'), 'utf8')).secret as string;
    // comme la passerelle MCP : sans cookie ni Origin
    agent = { Authorization: `Bearer ${secret}`, 'X-Agent-Name': 'E2E 035' };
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

  test('1, 7 : le texte change dans Jira : bandeau avec le diff, étape de l’accueil', async () => {
    await page.goto(`/sessions/${story}`);
    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
    await expect(banner()).toHaveCount(0);

    await ticket(`${TEXT}\nUne copie part au directeur commercial.`);
    await expect(banner()).toBeVisible({ timeout: 10_000 });
    await expect(banner().getByRole('region', { name: 'Changements dans Jira depuis le dernier échange' })).toContainText(
      'Une copie part au directeur commercial.',
    );
    await expectNoA11yViolations(page);

    await page.goto('/');
    await expect(page.getByText('Ticket modifié dans Jira').first()).toBeVisible();
  });

  test('4 : rédiger sur un ticket modifié demande confirmation', async () => {
    await page.goto(`/sessions/${story}`);
    await expect(banner()).toBeVisible();
    await page.getByRole('button', { name: 'Rédiger la spécification' }).click();
    const confirm = page.getByRole('dialog', { name: 'Le ticket WAT-1 a changé dans Jira' });
    await expect(confirm.getByRole('button', { name: 'Générer quand même' })).toBeVisible();
    // axe après l'animation d'ouverture du dialogue
    await expect(page.locator('.mat-mdc-dialog-container').last()).toHaveClass(/mdc-dialog--open/);
    await expect(page.locator('.mat-mdc-dialog-container').last()).not.toHaveClass(/mdc-dialog--opening/);
    await expectNoA11yViolations(page);
    await confirm.getByRole('button', { name: 'Voir les changements' }).click();
    await expect(confirm).toHaveCount(0);
    await expect(banner()).toBeVisible();
  });

  test('3, 2 : « Je les intègre moi-même » retire l’alerte ; un statut seul ne la remet pas, un texte si', async () => {
    await page.goto(`/sessions/${story}`);
    await banner().getByRole('button', { name: 'Je les intègre moi-même' }).click();
    await expect(banner()).toHaveCount(0);

    await ticket(`${TEXT}\nUne copie part au directeur commercial.`, 'En revue');
    // plusieurs cycles de surveillance passent
    await page.waitForTimeout(5_000);
    await page.reload();
    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
    await expect(banner()).toHaveCount(0);

    await ticket(`${TEXT}\nUne copie part au directeur commercial et au client.`, 'En revue');
    await expect(banner()).toBeVisible({ timeout: 10_000 });
    const diff = banner().getByRole('region', { name: 'Changements dans Jira depuis le dernier échange' });
    await expect(diff).toContainText('et au client');
    await banner().getByRole('button', { name: 'Je les intègre moi-même' }).click();
    await expect(banner()).toHaveCount(0);
  });

  test('5 : l’agent qui a lu le ticket doit le relire après un changement', async () => {
    const a = { ...agent, 'X-Agent-Connection': 'e2e-035-A' };
    const read = await direct.get('/api/agent/features/WAT-1', { headers: a });
    expect(read.status()).toBe(200);
    expect((await read.json()).ticketChanged).toBe(false);

    await ticket(`${TEXT}\nLa relance part à J+45.`, 'En revue');
    const refused = await direct.post('/api/agent/features/WAT-1/tasks/WAT-1/start', { headers: a });
    expect(refused.status()).toBe(409);
    const problem = await refused.json();
    expect(problem).toMatchObject({ code: 'TICKET_CHANGED', issueKey: 'WAT-1' });
    expect(problem.jiraDiff).toContain('La relance part à J+45.');

    const reread = await direct.get('/api/agent/features/WAT-1', { headers: a });
    expect(await reread.json()).toMatchObject({ ticketChanged: true });
    const again = await direct.post('/api/agent/features/WAT-1/tasks/WAT-1/start', { headers: a });
    expect((await again.json()).code).not.toBe('TICKET_CHANGED');
  });
});
