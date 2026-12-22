import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, request, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { baseURL, jiraURL, stateDir, storageStatePath } from './support/env';

const KEY = 'RET-1';
const ISSUE = `/rest/api/2/issue/${KEY}`;
const SUMMARY = 'Paiement du panier en ligne';
const JSON_HEADERS = { 'Content-Type': 'application/json' };

/**
 * 037 (quickstart 1 à 8) : le texte d'un ticket repris tel quel se retouche sans rédiger de
 * spécification : par la discussion avec l'IA (proposition relue par diff), à la main, en séance de
 * relecture par passages ; il s'envoie dans Jira (conflit et reprise de la version Jira) et les
 * agents le lisent avec `localChanges`. Le LLM est rejoué (`37a`, `37b`, `89`, `90`).
 */
test.describe.serial('037 retouche du texte d’un ticket', () => {
  let context: BrowserContext;
  let page: Page;
  let jira: APIRequestContext;
  let direct: APIRequestContext;
  let story = '';
  let interview = '';
  let agentAccess = false;
  let minute = 0;
  let agent: Record<string, string> = {};
  const headers = { Origin: baseURL };
  const mappings = new Map<string, string>();

  /** Crée ou remplace le stub nommé. */
  async function put(name: string, mapping: object): Promise<void> {
    const id = mappings.get(name);
    if (id) {
      expect((await jira.put(`/__admin/mappings/${id}`, { data: mapping })).status()).toBe(200);
      return;
    }
    const created = await jira.post('/__admin/mappings', { data: mapping });
    expect(created.status()).toBe(201);
    mappings.set(name, (await created.json()).id);
  }

  /** Ticket RET-1 dans Jira, avec une date de modification qui avance à chaque appel. */
  async function ticket(description: string): Promise<void> {
    minute++;
    const updated = new Date(Date.UTC(2026, 11, 21, 9, minute)).toISOString().replace('Z', '+0000');
    await put('issue', {
      request: { method: 'GET', urlPath: ISSUE },
      response: {
        status: 200,
        headers: JSON_HEADERS,
        jsonBody: {
          key: KEY,
          fields: {
            summary: SUMMARY,
            description,
            status: { name: 'À faire', statusCategory: { key: 'new' } },
            issuetype: { name: 'Story' },
            updated,
          },
        },
      },
    });
  }

  /** Descriptions envoyées dans Jira par un PUT. */
  async function sent(): Promise<string[]> {
    const found = await jira.post('/__admin/requests/find', { data: { method: 'PUT', url: ISSUE } });
    return ((await found.json()).requests as { body: string }[]).map((r) => JSON.parse(r.body).fields.description);
  }

  const ticketText = () => page.getByRole('article', { name: 'Texte du ticket' });
  const ahead = () => page.getByText('Texte retouché, pas encore envoyé dans Jira.');
  const panel = () => page.locator('sw-discussion-panel');
  const proposal = () => page.getByRole('region', { name: 'Proposition de l’IA' });

  async function feature(): Promise<{ markdown: string; localChanges: boolean; written: boolean }> {
    const read = await direct.get(`/api/agent/features/${story}`, { headers: agent });
    expect(read.status()).toBe(200);
    return read.json();
  }

  async function dialogOpen(): Promise<void> {
    await expect(page.locator('.mat-mdc-dialog-container').last()).toHaveClass(/mdc-dialog--open/);
    await expect(page.locator('.mat-mdc-dialog-container').last()).not.toHaveClass(/mdc-dialog--opening/);
  }

  test.beforeAll(async ({ browser }) => {
    test.setTimeout(120_000);
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    jira = await request.newContext({ baseURL: jiraURL });
    direct = await request.newContext({ baseURL });
    await jira.post('/__admin/mappings/reset');
    await jira.post('/__admin/requests/reset');
    await ticket('h2. Besoin\nLes clients paient leur panier en ligne par carte bancaire. E2E-RETOUCHE');
    await put('write', { request: { method: 'PUT', urlPath: ISSUE }, response: { status: 204 } });
    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: true } });
    const saved = await page.request.put('/api/settings/jira', {
      headers,
      data: { serverUrl: jiraURL, defaultProjectKey: 'RET', acceptInsecureHttp: true, token: 'e2e-good-token' },
    });
    expect(saved.status()).toBe(200);

    agentAccess = (await (await page.request.get('/api/settings/agent-access')).json()).enabled;
    await page.request.put('/api/settings/agent-access', { headers, data: { enabled: true } });
    const dataDir = readFileSync(join(stateDir, 'data-dir'), 'utf8').trim();
    const secret = JSON.parse(readFileSync(join(dataDir, 'agent-endpoint.json'), 'utf8')).secret as string;
    // comme la passerelle MCP : sans cookie ni Origin
    agent = { Authorization: `Bearer ${secret}`, 'X-Agent-Name': 'E2E 037' };
  });

  test.afterAll(async () => {
    if (interview) {
      await page.request.delete(`/api/interviews/${interview}`, { headers });
    }
    if (story) {
      await page.request.delete(`/api/sessions/${story}`, { headers });
    }
    const project = (await (await page.request.get('/api/projects/current')).json()).id;
    for (const c of await (await page.request.get(`/api/projects/${project}/conversations`)).json()) {
      if ((c.name as string).includes(SUMMARY)) {
        await page.request.delete(`/api/conversations/${c.id}`, { headers });
      }
    }
    await page.request.put('/api/settings/agent-access', { headers, data: { enabled: agentAccess } });
    await page.request.delete('/api/settings/jira', { headers });
    await page.request.put('/api/consents/JIRA', { headers, data: { granted: false } });
    await jira.post('/__admin/mappings/reset');
    await jira.dispose();
    await direct.dispose();
    await context.close();
  });

  test('1, 2 : la discussion propose une retouche du texte, relue par diff puis appliquée', async () => {
    const imported = await page.request.post(`/api/jira/issues/${KEY}/import`, { headers, data: {} });
    expect(imported.status()).toBe(201);
    story = (await imported.json()).id;

    await page.goto(`/sessions/${story}`);
    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
    await expect(ticketText()).toContainText('par carte bancaire');
    await expect(ahead()).toHaveCount(0);

    await page.getByRole('button', { name: "Discuter avec l'IA" }).click();
    const composer = panel().getByLabel('Votre question');
    await composer.fill('E2E-RETOUCHE Ajoutons le paiement par virement.');
    await composer.press('Enter');
    await expect(panel().locator('li.answer')).toHaveCount(1);
    await expect(panel().locator('li.answer').last().locator('.note')).not.toBeEmpty();

    await panel().getByRole('button', { name: 'Proposer une retouche du texte' }).click();
    const picker = panel().getByRole('group', { name: 'Changements à intégrer' });
    await expect(picker.getByRole('checkbox', { name: /Ajouter le paiement par virement immédiat/ })).toBeChecked();
    await picker.getByRole('button', { name: 'Rédiger la retouche' }).click();

    await expect(proposal()).toBeVisible({ timeout: 15_000 });
    await expect(proposal()).toContainText('Ajoute le paiement par virement immédiat.');
    await expect(proposal()).toContainText('ou par virement immédiat');
    await expectNoA11yViolations(page);
    await proposal().getByRole('button', { name: 'Appliquer au texte du ticket' }).click();

    await expect(proposal()).toHaveCount(0);
    await expect(ticketText()).toContainText('ou par virement immédiat');
    await expect(ahead()).toBeVisible();
    // la story reste pas encore rédigée
    await expect(page.getByRole('heading', { name: 'Pas encore de spécification rédigée' })).toBeVisible();
  });

  test('3, 7 : retouche à la main, historique, et l’agent lit le texte retouché', async () => {
    await page.goto(`/sessions/${story}`);
    await page.getByRole('button', { name: 'Modifier le texte' }).click();
    const editor = page.getByRole('textbox', { name: 'Texte du ticket' });
    await expect(editor).toHaveValue(/ou par virement immédiat/);
    await editor.fill((await editor.inputValue()).replace('en ligne', 'sur le site'));
    await expectNoA11yViolations(page);
    await page.getByRole('button', { name: 'Enregistrer' }).click();

    await expect(ticketText()).toContainText('sur le site');
    await page.getByText(/^Historique des retouches \(2\)$/).click();
    await expect(page.getByText(/— saisie$/)).toBeVisible();
    await expect(page.getByText(/— proposition de l’IA$/)).toBeVisible();

    const read = await feature();
    expect(read.markdown).toContain('sur le site');
    expect(read.localChanges).toBe(true);
    expect(read.written).toBe(false);
  });

  test('4 : « Envoyer vers Jira » écrit la description convertie ; la mention disparaît', async () => {
    await page.goto(`/sessions/${story}`);
    await page.getByRole('button', { name: 'Envoyer vers Jira' }).click();
    await expect(ahead()).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Envoyer vers Jira' })).toHaveCount(0);
    const descriptions = await sent();
    expect(descriptions).toHaveLength(1);
    expect(descriptions[0]).toContain('h2. Besoin');
    expect(descriptions[0]).toContain('sur le site par carte bancaire ou par virement immédiat');
    expect((await feature()).localChanges).toBe(false);
  });

  test('5 : ticket modifié dans Jira : conflit à l’envoi, puis reprise de la version Jira', async () => {
    await ticket(
      'h2. Besoin\nLes clients paient leur panier en ligne. E2E-RETOUCHE\nh2. Règles\nPaiement par carte uniquement.',
    );
    await page.goto(`/sessions/${story}`);
    await page.getByRole('button', { name: 'Modifier le texte' }).click();
    const editor = page.getByRole('textbox', { name: 'Texte du ticket' });
    await editor.fill(`${await editor.inputValue()}\n\nLe ticket de caisse est envoyé par courriel.`);
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(ahead()).toBeVisible();

    await page.getByRole('button', { name: 'Envoyer vers Jira' }).click();
    const conflict = page.getByRole('dialog', { name: 'Le ticket a été modifié dans Jira' });
    await expect(conflict.getByRole('region', { name: 'Ce qui a changé dans Jira' })).toContainText(
      'Paiement par carte uniquement.',
    );
    await expect(conflict.getByRole('button', { name: 'Écraser avec ma version' })).toBeVisible();
    await expect(conflict.getByRole('button', { name: 'Je les intègre moi-même' })).toHaveCount(0);
    await dialogOpen();
    await expectNoA11yViolations(page);
    await conflict.getByRole('button', { name: 'Reprendre la version Jira' }).click();
    await expect(conflict).toHaveCount(0);
    expect(await sent()).toHaveLength(1);

    // les retouches pas encore envoyées seraient perdues : confirmation
    const confirm = page.getByRole('alert').filter({ hasText: 'Vos retouches pas encore envoyées seront abandonnées' });
    await confirm.getByRole('button', { name: 'Reprendre la version Jira' }).click();
    await expect(ticketText()).toContainText('Paiement par carte uniquement.');
    await expect(ticketText()).not.toContainText('ticket de caisse');
    await expect(ahead()).toHaveCount(0);
    expect(await sent()).toHaveLength(1);
  });

  test('6 : séance de relecture par passages, compte rendu, révision du texte', async () => {
    await page.goto('/stories');
    await expect(page.getByRole('checkbox', { name: new RegExp(`Sélectionner « .*${SUMMARY}.* » pour une séance`) }))
      .toBeVisible();

    const created = await page.request.post('/api/interviews', {
      headers,
      data: { specs: [{ sessionId: story, excluded: [] }], participants: ['Julie M.'] },
    });
    expect(created.status()).toBe(201);
    interview = (await created.json()).id;
    const started = await page.request.post(`/api/interviews/${interview}/start`, { headers, data: {} });
    expect(started.status()).toBe(200);

    await page.goto(`/seances/${interview}`);
    const rules = page.getByRole('region', { name: 'Passage 2 — Règles' });
    await expect(rules).toContainText('Paiement par carte uniquement.');
    await expect(page.getByRole('region', { name: 'Passage 1 — Besoin' })).toBeVisible();
    await expectNoA11yViolations(page);

    const point = await page.request.post(`/api/interviews/${interview}/points`, {
      headers,
      data: {
        sessionId: story,
        anchor: { element: 'P-02', alternative: false },
        origin: 'REMARK',
        text: 'E2E-SEANCE Le virement immédiat est accepté aussi.',
        outcome: 'CHANGE',
      },
    });
    expect(point.status()).toBe(201);
    expect((await page.request.post(`/api/interviews/${interview}/finish`, { headers })).status()).toBe(200);

    await page.goto(`/seances/${interview}/recapitulatif`);
    await expect(page.getByRole('heading', { name: 'Récapitulatif de la séance' })).toBeVisible();
    await expect(page.locator('section[aria-labelledby="report-title"]')).toContainText('Passage 2 — Règles');
    await expectNoA11yViolations(page);
    await page.getByRole('button', { name: /^Réviser le texte du ticket/ }).click();

    await expect(page).toHaveURL(new RegExp(`/sessions/${story}`));
    await expect(proposal()).toBeVisible({ timeout: 15_000 });
    await expect(proposal()).toContainText('comme décidé en séance');
    await proposal().getByRole('button', { name: 'Appliquer au texte du ticket' }).click();
    await expect(ticketText()).toContainText('Paiement par carte ou par virement immédiat.');
    await expect(ahead()).toBeVisible();
  });

  test('8 : aucune spécification n’a été rédigée', async () => {
    const read = await feature();
    expect(read.written).toBe(false);
    expect(read.localChanges).toBe(true);
    expect(read.markdown).toContain('E2E-SEANCE');
    const versions = await page.request.get(`/api/sessions/${story}/versions`);
    if (versions.status() === 200) {
      expect(await versions.json()).toHaveLength(0);
    }
  });
});
