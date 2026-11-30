import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { baseURL, jiraURL, storageStatePath } from './support/env';

const DEFAULT_PROJECT = '00000000-0000-0000-0000-000000000001';
const JSON_HEADERS = { 'Content-Type': 'application/json' };

/** Ticket Jira au format de /rest/api/2/search. */
function issue(key: string, summary: string, updated: string, category = 'new') {
  return {
    key,
    fields: {
      summary,
      description: `h2. Besoin\nLes commerciaux suivent ${summary.toLowerCase()} depuis leur tableau de bord.`,
      status: { name: category === 'done' ? 'Terminé' : 'À faire', statusCategory: { key: category } },
      issuetype: { name: 'Story' },
      updated,
    },
  };
}

/**
 * 027 (quickstart P1 à P4) : l'outil s'ouvre sur l'accueil « où j'en suis » : les stories en cours
 * avec leur action suivante, les tickets Jira arrivés à reprendre, une question à l'agent ; la
 * page Stories réunit la liste et la vue Jira en deux onglets. Projet Jira `ACC` simulé ici.
 */
test.describe.serial('027 accueil et stories', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let projectId = '';
  const headers = { Origin: baseURL };

  async function stub(mapping: object): Promise<void> {
    const created = await jira.post('/__admin/mappings', { data: { priority: 1, ...mapping } });
    expect(created.status()).toBe(201);
  }

  const home = () => ({
    stories: page.getByRole('region', { name: 'Stories en cours' }),
    tickets: page.getByRole('region', { name: 'Tickets arrivés' }),
  });

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    jira = await request.newContext({ baseURL: jiraURL });
    await jira.post('/__admin/mappings/reset');
    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: true } });
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    const saved = await page.request.put('/api/settings/jira', {
      headers,
      data: { serverUrl: jiraURL, defaultProjectKey: 'PROJ', acceptInsecureHttp: true, token: 'e2e-good-token' },
    });
    expect(saved.status()).toBe(200);
    await stub({
      request: { method: 'GET', urlPath: '/rest/api/2/project/ACC' },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { key: 'ACC' } },
    });
    const now = Date.now();
    const at = (minutes: number) => new Date(now - minutes * 60_000).toISOString().replace('Z', '+0000');
    const all = [
      issue('ACC-1', 'Relances clients', at(30)),
      issue('ACC-2', 'Objectifs mensuels', at(5)),
      issue('ACC-3', 'Ancien export', at(60), 'done'),
    ];
    await stub({
      request: {
        method: 'GET',
        urlPath: '/rest/api/2/search',
        queryParameters: { jql: { matches: 'project = ACC( AND .*)? ORDER BY (updated|key) ASC' } },
      },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { startAt: 0, maxResults: 200, total: 3, issues: all } },
    });
    await stub({
      request: { method: 'GET', urlPath: '/rest/api/2/issue/ACC-2' },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { ...all[1], fields: { ...all[1].fields } } },
    });
    const created = await page.request.post('/api/projects', { headers, data: { name: 'Équipe commerciale', jiraProjectKey: 'ACC' } });
    expect(created.status()).toBe(201);
    projectId = (await created.json()).id;
    await page.request.put('/api/projects/current', { headers, data: { projectId } });
  });

  test.afterAll(async () => {
    await page.request.put('/api/projects/current', { headers, data: { projectId: DEFAULT_PROJECT } });
    await page.request.delete(`/api/projects/${projectId}?sessions=DELETE`, { headers });
    await page.request.delete('/api/settings/jira', { headers });
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: false } });
    await jira.post('/__admin/mappings/reset');
    await jira.dispose();
    await context.close();
  });

  test('P4 : page Stories à deux onglets, anciennes adresses redirigées ; la vue Jira se synchronise', async () => {
    test.setTimeout(180_000);
    await page.goto('/jira');
    await expect(page).toHaveURL(/\/stories\/tickets$/);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(/^Stories\s*· Équipe commerciale$/);
    await expect(page.getByRole('tab', { name: 'Tickets Jira', selected: true })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Resynchroniser Jira' })).toBeEnabled({ timeout: 120_000 });
    await page.getByRole('button', { name: 'Resynchroniser Jira' }).click();
    await expect(page.getByRole('button', { name: 'Resynchroniser Jira' })).toBeEnabled({ timeout: 120_000 });
    await expect(page.getByRole('navigation', { name: 'Pages de tickets' })).toContainText('sur 2');
    await expectNoA11yViolations(page);

    await page.goto('/sessions');
    await expect(page).toHaveURL(/\/stories$/);
    await expect(page.getByRole('tab', { name: 'Stories', selected: true })).toBeVisible();
    await expect(page.getByText("Aucune story pour l'instant.")).toBeVisible();
    await expectNoA11yViolations(page);
  });

  test('P2 : l’accueil montre les tickets arrivés ; « Importer » en fait une story sans le modèle', async () => {
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: false } });
    await page.goto('/');
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(/^Accueil\s*· Équipe commerciale$/);
    await expect(home().stories).toContainText('Aucune story en cours.');
    // les terminés sont écartés ; le plus récemment mis à jour en tête
    await expect(home().tickets.getByRole('listitem')).toHaveCount(2);
    await expect(home().tickets.getByRole('listitem').first()).toContainText('ACC-2 · Objectifs mensuels');
    await expect(home().tickets.getByRole('link', { name: '2 tickets à reprendre' })).toHaveAttribute(
      'href',
      '/stories/tickets',
    );
    await expectNoA11yViolations(page);

    await home().tickets.getByRole('button', { name: 'Importer ACC-2' }).click();
    await expect(page).toHaveURL(/\/sessions\/[0-9a-f-]{36}$/);
    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
  });

  test('P1 : la story importée est en cours, avec son action suivante ; le ticket a quitté les arrivés', async () => {
    await page.getByRole('navigation', { name: 'Navigation principale' }).getByRole('link', { name: 'Accueil' }).click();
    const item = home().stories.getByRole('listitem').filter({ hasText: 'Objectifs mensuels' });
    await expect(item).toContainText('ACC-2');
    await expect(item).toContainText('Pas encore rédigée');
    await expect(home().tickets.getByRole('listitem')).toHaveCount(1);
    await expect(home().tickets).toContainText('ACC-1');
    await expect(home().tickets.getByRole('link', { name: '1 ticket à reprendre' })).toBeVisible();
    await expectNoA11yViolations(page);

    await item.getByRole('link', { name: /^Rédiger la spécification/ }).click();
    await expect(page).toHaveURL(/\/sessions\/[0-9a-f-]{36}$/);
    await expect(page.getByRole('button', { name: 'Rédiger la spécification' })).toBeVisible();

    // la page Stories la liste une fois, filtrable par étape
    await page.goto('/stories');
    await expect(page.locator('ul.sessions > li')).toHaveCount(1);
    await page.getByLabel('Étape').selectOption({ label: 'Terminées' });
    await expect(page.locator('ul.sessions > li')).toHaveCount(0);
    await page.getByLabel('Étape').selectOption({ label: 'Pas encore rédigées' });
    await expect(page.locator('ul.sessions > li')).toHaveCount(1);
  });

  test('P3 : une question posée depuis l’accueil part dans le panneau de l’agent, l’accueil reste (028)', async () => {
    await page.goto('/');
    const ask = page.getByRole('search', { name: "Demander à l'agent" });
    await ask.getByLabel("Demander à l'agent…").fill('E2E-ACCUEIL Où en est la story ACC-2 ?');
    await ask.getByRole('button', { name: 'Envoyer' }).click();
    const panel = page.locator('#agent-panel');
    await expect(panel.locator('.question').first()).toContainText('E2E-ACCUEIL Où en est la story ACC-2 ?');
    await expect(panel.locator('li.answer').first()).toContainText("sa spécification n'est pas encore rédigée");
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole('heading', { level: 1 })).toContainText('Accueil');
    await expect(page.getByRole('button', { name: 'Fermer l’agent' })).toHaveAttribute('aria-expanded', 'true');
  });
});
