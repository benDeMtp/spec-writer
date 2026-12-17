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
      description: `h2. Besoin\nL'équipe suit ${summary.toLowerCase()} pendant le sprint.`,
      status: { name: category === 'done' ? 'Terminé' : 'À faire', statusCategory: { key: category } },
      issuetype: { name: 'Story' },
      updated,
    },
  };
}

/**
 * 031 (quickstart 1 à 4) : les stories du sprint en cours, lues par l'API Agile de Jira à la
 * synchronisation. Rubrique « Sprint en cours » de l'accueil, filtre et badge des deux onglets de la
 * page Stories, absence de sprint et Jira sans sprints. Projet Jira `SPR` simulé ici : le tableau 7,
 * le sprint 412 avec SPR-1, SPR-2 et SPR-3 (terminé) ; SPR-4 hors sprint.
 */
test.describe.serial('031 sprint en cours', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let projectId = '';
  const headers = { Origin: baseURL };

  async function stub(mapping: object, priority = 1): Promise<void> {
    const created = await jira.post('/__admin/mappings', { data: { priority, ...mapping } });
    expect(created.status()).toBe(201);
  }

  function activeSprints(values: object[]) {
    return {
      request: { method: 'GET', urlPath: '/rest/agile/1.0/board/7/sprint', queryParameters: { state: { equalTo: 'active' } } },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { maxResults: 50, startAt: 0, isLast: true, values } },
    };
  }

  /**
   * Synchronisation Jira du projet par l'API (l'étape sprints en fait partie), relancée jusqu'à ce que
   * la rubrique de l'accueil ait le résultat attendu.
   */
  async function resync(outcome: string, sprints: number): Promise<void> {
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
      expect(view.outcome).toBe(outcome);
      expect(view.sprints).toHaveLength(sprints);
    }).toPass({ timeout: 150_000 });
  }

  const sprintSection = () => page.getByRole('region', { name: 'Sprint en cours' });

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    jira = await request.newContext({ baseURL: jiraURL });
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
      request: { method: 'GET', urlPath: '/rest/api/2/project/SPR' },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { key: 'SPR' } },
    });
    const now = Date.now();
    const at = (minutes: number) => new Date(now - minutes * 60_000).toISOString().replace('Z', '+0000');
    const all = [
      issue('SPR-1', 'Relances automatiques', at(30)),
      issue('SPR-2', 'Tableau des relances', at(20)),
      issue('SPR-3', 'Export des relances', at(10), 'done'),
      issue('SPR-4', 'Archivage', at(5)),
    ];
    await stub({
      request: {
        method: 'GET',
        urlPath: '/rest/api/2/search',
        queryParameters: { jql: { matches: 'project = SPR( AND .*)? ORDER BY (updated|key) ASC' } },
      },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: { startAt: 0, maxResults: 200, total: 4, issues: all } },
    });
    await stub({
      request: { method: 'GET', urlPath: '/rest/api/2/issue/SPR-2' },
      response: { status: 200, headers: JSON_HEADERS, jsonBody: all[1] },
    });
    await stub({
      request: { method: 'GET', urlPath: '/rest/agile/1.0/board', queryParameters: { projectKeyOrId: { equalTo: 'SPR' } } },
      response: {
        status: 200,
        headers: JSON_HEADERS,
        jsonBody: { maxResults: 50, startAt: 0, isLast: true, values: [{ id: 7, name: 'SPR board', type: 'scrum' }] },
      },
    });
    await stub(
      activeSprints([
        { id: 412, name: 'Sprint 48', state: 'active', startDate: '2026-12-08T09:00:00.000+01:00', endDate: '2026-12-19T17:00:00.000+01:00' },
      ]),
    );
    await stub({
      request: { method: 'GET', urlPath: '/rest/agile/1.0/board/7/sprint/412/issue' },
      response: {
        status: 200,
        headers: JSON_HEADERS,
        jsonBody: { startAt: 0, maxResults: 100, total: 3, issues: [{ key: 'SPR-1' }, { key: 'SPR-2' }, { key: 'SPR-3' }] },
      },
    });
    const created = await page.request.post('/api/projects', { headers, data: { name: 'Relances', jiraProjectKey: 'SPR' } });
    expect(created.status()).toBe(201);
    projectId = (await created.json()).id;
    await page.request.put('/api/projects/current', { headers, data: { projectId } });
  });

  test.afterAll(async () => {
    await page.request.put('/api/projects/current', { headers, data: { projectId: DEFAULT_PROJECT } });
    await page.request.delete(`/api/projects/${projectId}?sessions=DELETE`, { headers });
    await page.request.delete('/api/settings/jira', { headers });
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: false } });
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    await jira.post('/__admin/mappings/reset');
    await jira.dispose();
    await context.close();
  });

  test('1 : l’accueil liste le sprint, à importer, à rédiger, puis les terminés ; hors sprint absent', async () => {
    test.setTimeout(180_000);
    await resync('AVAILABLE', 1);
    await page.goto('/');
    const section = sprintSection();
    await expect(section.getByRole('heading', { level: 3 })).toContainText('Sprint 48');
    await expect(section.getByRole('heading', { level: 3 })).toContainText('fin le 19 décembre');
    await expect(section.getByRole('listitem')).toHaveCount(3);
    await expect(section).not.toContainText('SPR-4');
    await expect(section).toContainText('Lu le');
    await expectNoA11yViolations(page);

    // SPR-2 importé depuis la rubrique : la story n'est pas encore rédigée
    await section.getByRole('button', { name: 'Importer SPR-2' }).click();
    await expect(page).toHaveURL(/\/sessions\/[0-9a-f-]{36}$/);
    await page.goto('/');
    const items = sprintSection().getByRole('listitem');
    await expect(items.getByRole('link', { name: /^SPR-\d+$/ })).toHaveText(['SPR-1', 'SPR-2', 'SPR-3']);
    await expect(items.nth(0).getByRole('button', { name: 'Importer SPR-1' })).toBeVisible();
    await expect(items.nth(1).getByRole('link', { name: /^Rédiger la spécification/ })).toBeVisible();
    await expect(items.nth(2).getByRole('button')).toHaveCount(0);
    await expect(items.nth(2).getByRole('link')).toHaveCount(1);
    await expectNoA11yViolations(page);
  });

  test('2 : le filtre « Sprint en cours » vaut pour les deux onglets et survit au rechargement', async () => {
    await page.goto('/stories/tickets');
    const filters = page.getByRole('group', { name: 'Filtres' });
    await filters.getByRole('checkbox', { name: 'Afficher les tickets terminés' }).check();
    const rows = page.locator('tbody tr:not(.subtask)');
    await expect(rows).toHaveCount(4);
    await filters.getByRole('checkbox', { name: 'Sprint en cours' }).check();
    await expect(rows).toHaveCount(3);
    await expect(rows.filter({ hasText: 'SPR-4' })).toHaveCount(0);
    await expect(rows.first().getByTestId('sprint-badge')).toContainText('Sprint 48');
    await expectNoA11yViolations(page);

    await page.getByRole('tab', { name: 'Stories' }).click();
    await expect(page.getByRole('checkbox', { name: 'Sprint en cours' })).toBeChecked();
    const stories = page.locator('ul.sessions > li');
    await expect(stories).toHaveCount(1);
    await expect(stories.first().getByTestId('sprint-badge')).toContainText('Sprint 48');
    await expectNoA11yViolations(page);

    await page.reload();
    await expect(page.getByRole('checkbox', { name: 'Sprint en cours' })).toBeChecked();
    await expect(stories).toHaveCount(1);
    await page.getByRole('checkbox', { name: 'Sprint en cours' }).uncheck();
  });

  test('5 : l’agent lit le sprint en cours et en cite les tickets (US3)', async () => {
    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    await page.goto('/');
    const ask = page.getByRole('search', { name: "Demander à l'agent" });
    await ask.getByLabel("Demander à l'agent…").fill('E2E-SPRINT Que reste-t-il à faire dans le sprint en cours ?');
    await ask.getByRole('button', { name: 'Envoyer' }).click();
    const panel = page.locator('#agent-panel');
    const answer = panel.locator('li.answer').first();
    await expect(answer).toContainText('il reste à l\'importer', { timeout: 60_000 });
    await expect(answer).toContainText('Sprint en cours');
    const sources = answer.getByRole('list', { name: 'Sources de la réponse' });
    await expect(sources).toContainText('SPR-1');
    await expect(sources).toContainText('SPR-2');
    await expectNoA11yViolations(page);
    await page.getByRole('button', { name: 'Fermer l’agent' }).click();
  });

  test('3 : sans sprint actif, l’accueil le dit et la case est désactivée avec son explication', async () => {
    test.setTimeout(180_000);
    await stub(activeSprints([]), 0);
    await resync('AVAILABLE', 0);
    await page.goto('/stories/tickets');
    await expect(page.getByRole('checkbox', { name: 'Sprint en cours' })).toBeDisabled();
    await expect(page.getByText("Aucun sprint n'est en cours.")).toBeVisible();
    await page.goto('/');
    await expect(sprintSection()).toContainText("Aucun sprint n'est en cours pour ce projet.");
    await expectNoA11yViolations(page);
  });

  test('4 : un Jira sans Jira Software est signalé sans erreur', async () => {
    test.setTimeout(180_000);
    await stub({ request: { method: 'GET', urlPath: '/rest/agile/1.0/board' }, response: { status: 404 } }, 0);
    await resync('NO_AGILE', 0);
    await page.goto('/');
    await expect(sprintSection()).toContainText('Votre Jira ne gère pas les sprints.');
    await expect(page.getByRole('alert')).toHaveCount(0);
  });
});
