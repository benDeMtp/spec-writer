import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { baseURL, jiraURL, storageStatePath } from './support/env';

const KEY = 'AGD-29';
const SERVER = `${jiraURL}/confluence`;
const FEATURE = `${SERVER}/pages/viewpage.action?pageId=4200`;
const OTHER = `${SERVER}/pages/viewpage.action?pageId=4300`;

/**
 * 029 (quickstart 1 à 6) : la feature d'une story, retrouvée par le lien d'Epic du ticket (Epic d'un
 * autre projet Jira) puis par le lien de l'Epic vers Confluence, montrée sur la story, donnée d'office
 * à l'agent, corrigée ou écartée. Jira et Confluence sont simulés par WireMock, l'IA est rejouée.
 */
test.describe.serial('029 la feature comme contexte', () => {
  let context: BrowserContext;
  let page: Page;
  let wiremock: APIRequestContext;
  let story = '';
  const headers = { Origin: baseURL };

  async function stub(mapping: object): Promise<void> {
    expect((await wiremock.post('/__admin/mappings', { data: mapping })).status()).toBe(201);
  }

  function json(urlPath: string, body: object, priority = 5): object {
    return {
      priority,
      request: { method: 'GET', urlPath },
      response: { status: 200, headers: { 'Content-Type': 'application/json' }, jsonBody: body },
    };
  }

  function confluencePage(id: string, title: string, version: number, html: string): object {
    return json(`/confluence/rest/api/content/${id}`, {
      id,
      type: 'page',
      title,
      version: { number: version, when: '2026-11-28T10:00:00.000+01:00' },
      body: { view: { value: html } },
    }, 1);
  }

  const feature = () => page.getByRole('region', { name: 'Feature de la story' });

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    wiremock = await request.newContext({ baseURL: jiraURL });
    await wiremock.post('/__admin/mappings/reset');
    // le ticket de la story, rattaché par son lien d'Epic à FEAT-12, dans un autre projet Jira
    await stub(json(`/rest/api/2/issue/${KEY}`, {
      key: KEY,
      fields: {
        summary: 'Réserver une salle pour un comité',
        description: 'h2. Besoin\nLes assistantes réservent une salle de réunion pour un comité.',
        updated: '2026-11-30T09:00:00.000+0000',
        issuetype: { name: 'Story', subtask: false },
        customfield_10101: 'FEAT-12',
      },
    }));
    await stub(json('/rest/api/2/field', [
      { id: 'summary', name: 'Summary', schema: { type: 'string', system: 'summary' } },
      { id: 'customfield_10101', name: 'Epic Link', schema: { type: 'any', custom: 'com.pyxis.greenhopper.jira:gh-epic-link' } },
    ]));
    await stub(json('/rest/api/2/issue/FEAT-12', {
      key: 'FEAT-12',
      fields: { summary: 'Réservation de salles', issuetype: { name: 'Epic' }, description: 'Feature métier.' },
    }));
    await stub(json('/rest/api/2/issue/FEAT-12/remotelink', [
      { id: 1, object: { url: FEATURE, title: 'Feature' } },
      { id: 2, object: { url: OTHER, title: 'Annexe' } },
    ]));
    await stub(confluencePage('4200', 'Feature — Réservation de salles', 3,
      '<h2 id="regles">Règles</h2><p>Une réservation de comité s’annule au plus tard 24 heures avant.</p>'));
    await stub(confluencePage('4300', 'Annexe des salles', 1, '<p>Liste des salles.</p>'));

    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: true } });
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    expect((await page.request.put('/api/settings/jira', {
      headers,
      data: { serverUrl: jiraURL, defaultProjectKey: 'AGD', acceptInsecureHttp: true, token: 'e2e-good-token' },
    })).status()).toBe(200);
    expect((await page.request.put('/api/settings/confluence', {
      headers,
      data: { serverUrl: SERVER, acceptInsecureHttp: true, token: 'e2e-confluence-token' },
    })).status()).toBe(200);
    const imported = await page.request.post(`/api/jira/issues/${KEY}/import`, { headers, data: {} });
    expect([200, 201]).toContain(imported.status());
    story = (await imported.json()).id;
  });

  test.afterAll(async () => {
    if (story) {
      await page.request.delete(`/api/sessions/${story}?discussions=delete`, { headers });
    }
    await page.request.delete('/api/settings/confluence', { headers });
    await page.request.delete('/api/settings/jira', { headers });
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: false } });
    await wiremock.post('/__admin/mappings/reset');
    await wiremock.dispose();
    await context.close();
  });

  test('F1 : deux pages possibles, aucune n’est retenue d’office ; un clic choisit', async () => {
    await page.goto(`/sessions/${story}`);
    await expect(feature()).toContainText('plusieurs pages possibles pour l’Epic FEAT-12');
    // rien n'est transmis tant que la personne n'a pas choisi
    const before = await (await page.request.get(`/api/sessions/${story}/feature`)).json();
    expect(before.state).toBe('AMBIGUOUS');
    expect(before.page).toBeNull();
    await expectNoA11yViolations(page);
    await feature().getByRole('button', { name: 'Feature — Réservation de salles' }).click();
    await expect(feature()).toContainText('choisie');
    await expect(feature().getByRole('link', { name: /Feature — Réservation de salles/ })).toHaveAttribute('href', FEATURE);
    // l'Epic du projet des features n'entre pas dans la vue Jira du projet (SC-006)
    const issues = await (await page.request.get('/api/projects/00000000-0000-0000-0000-000000000001/jira-issues?startAt=0&size=50')).text();
    expect(issues).not.toContain('FEAT-12');
  });

  test('F2 : l’agent voit la feature et s’en sert ; sans contexte, elle ne part pas', async () => {
    await page.goto(`/sessions/${story}`);
    await page.locator('#agent-toggle').click();
    const panel = page.locator('#agent-panel');
    await expect(panel.getByTestId('agent-context')).toContainText('feature : Feature — Réservation de salles');
    const composer = panel.getByLabel('Votre question');
    await composer.fill('E2E-FEATURE Quel délai d’annulation ?');
    await composer.press('Enter');
    await expect(panel.locator('li.answer').last()).toContainText('24 heures avant le comité');
    // un tour à la fois : la seconde question attend la fin de la première réponse
    await expect(panel.locator('li.answer').last()).toHaveAttribute('aria-busy', 'false');

    await panel.getByTestId('agent-context').getByRole('button', { name: /^Retirer le contexte/ }).click();
    await expect(panel.getByTestId('agent-context')).toContainText('Sans contexte');
    await composer.fill('E2E-FEATURE Et sans la feature ?');
    await composer.press('Enter');
    await expect(panel.locator('li.answer').last()).toContainText('Je ne trouve pas ce délai');
    await expect(panel.locator('li.answer').last()).toHaveAttribute('aria-busy', 'false');
    await panel.getByTestId('agent-context').getByRole('button', { name: /^Remettre le contexte/ }).click();
    await page.keyboard.press('Escape');
  });

  test('F3 : écarter, recharger, revenir à l’automatique', async () => {
    await page.goto(`/sessions/${story}`);
    await feature().getByRole('button', { name: 'Écarter' }).click();
    await expect(feature()).toContainText('Feature écartée');
    await page.reload();
    await expect(feature()).toContainText('Feature écartée');
    await feature().getByRole('button', { name: 'Revenir à l’automatique' }).click();
    await expect(feature()).toContainText('plusieurs pages possibles');
  });

  test('F4 : une adresse d’un autre serveur est refusée sous le champ', async () => {
    await page.goto(`/sessions/${story}`);
    await feature().getByRole('button', { name: 'Autre page' }).click();
    await feature().getByLabel('Adresse de la page Confluence de la feature').fill('https://ailleurs.example/pages/viewpage.action?pageId=1');
    await feature().getByRole('button', { name: 'Choisir', exact: true }).click();
    await expect(feature().locator('#feature-error')).toContainText('serveur Confluence déclaré');
    await feature().getByLabel('Adresse de la page Confluence de la feature').fill(OTHER);
    await feature().getByRole('button', { name: 'Choisir', exact: true }).click();
    await expect(feature()).toContainText('Annexe des salles');
    await expect(feature()).toContainText('choisie');
    await expectNoA11yViolations(page);
  });
});
