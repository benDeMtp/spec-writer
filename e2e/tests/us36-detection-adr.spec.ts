import { expect, test, type BrowserContext, type Page } from '@playwright/test';
import { join } from 'node:path';
import { expectNoA11yViolations } from './support/a11y';
import { baseURL, jiraURL, storageStatePath } from './support/env';

const DEFAULT_PROJECT = '00000000-0000-0000-0000-000000000001';
const SITE = `${jiraURL}/antora-adr/`;
/** Racine de sources avec un dossier d'ADR (docs/adr), son index, son modèle et du code jamais lu. */
const ROOT = join(process.cwd(), 'fixtures', 'sources', 'adr-demo');

/**
 * Feature 036 (issue #46) : ADR reconnu à sa forme hors du menu des ADR, ADR versionnés dans une
 * racine de sources, et même ADR de la documentation et des sources réuni (quickstart 1 à 6).
 */
test.describe.serial('US36 détection complète des ADR', () => {
  let context: BrowserContext;
  let page: Page;
  let projectId = '';
  const headers = { Origin: baseURL };

  async function idle(): Promise<void> {
    await expect
      .poll(async () => {
        const r = await page.request.get(`/api/projects/${projectId}/indexations/current`);
        return r.status() === 404 ? 'NONE' : (await r.json()).status;
      }, { timeout: 60_000 })
      .not.toBe('RUNNING');
  }

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    const created = await page.request.post('/api/projects', { headers, data: { name: 'Détection des ADR' } });
    expect(created.status()).toBe(201);
    projectId = (await created.json()).id;
    await page.request.put('/api/projects/current', { headers, data: { projectId } });
    expect((await page.request.post(`/api/projects/${projectId}/doc-sources`, { headers, data: { kind: 'URL', location: SITE } })).status()).toBe(201);
    expect((await page.request.post(`/api/projects/${projectId}/source-roots`, { headers, data: { location: ROOT } })).status()).toBe(201);
    await idle();
  });

  test.afterAll(async () => {
    await page.request.put('/api/projects/current', { headers, data: { projectId: DEFAULT_PROJECT } });
    await page.request.delete(`/api/projects/${projectId}?sessions=DELETE`, { headers });
    await context.close();
  });

  test('forme, sources du code et doublon réuni sur la page des ADR', async () => {
    test.setTimeout(120_000);
    await page.goto('/projet/connaissance');
    await page.getByRole('button', { name: 'Réindexer des sources…' }).click();
    const choice = page.getByRole('group', { name: 'Sources à réindexer' });
    await expect(choice.getByRole('checkbox', { name: 'Sources du code (ADR)' })).toBeVisible();
    await expectNoA11yViolations(page);
    await choice.getByRole('checkbox', { name: `Documentation : ${SITE}` }).check();
    await choice.getByRole('checkbox', { name: 'Sources du code (ADR)' }).check();
    await choice.getByRole('button', { name: 'Réindexer la sélection' }).click();
    await expect(page.locator('.reindexed')).toContainText('Sources du code (ADR)', { timeout: 60_000 });

    // ADR-3 de la documentation et 0003 des sources réunis ; 0004 des sources ; la page construite
    // comme un ADR sous « Conception » ; ni la FAQ, ni l'index, ni le modèle du dossier d'ADR
    const k = await (await page.request.get(`/api/projects/${projectId}/knowledge`)).json();
    expect(k.adrs).toBe(3);
    await expect(page.locator('.counts')).toContainText('3 ADR');
    await page.locator('.counts').getByRole('link', { name: '3 ADR' }).click();
    const rows = page.locator('tbody tr');
    await expect(rows).toHaveCount(3);
    await expect(rows.nth(0)).toContainText('ADR-3 Choix du cache');
    await expect(rows.nth(0)).toContainText('Aussi dans les sources : adr-demo/docs/adr/0003-choix-du-cache.md');
    await expect(rows.nth(1)).toContainText('Format des dates');
    await expect(rows.nth(1)).toContainText('Sources du code : adr-demo/docs/adr/0004-format-des-dates.md');
    await expect(rows.nth(1).getByRole('link')).toHaveCount(0);
    await expect(rows.nth(2)).toContainText('Choix du mode de persistance');
    await expect(rows.nth(2)).toContainText('Accepté');
    await expect(page.locator('tbody')).not.toContainText('Questions fréquentes');
    await expect(page.locator('tbody')).not.toContainText("Décisions d'architecture");
    await expectNoA11yViolations(page);
  });
});
