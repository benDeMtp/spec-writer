import { expect, test, type BrowserContext, type Page } from '@playwright/test';
import { mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { baseURL, storageStatePath } from './support/env';

const NEED =
  'Les commerciaux planifient leurs rendez-vous clients dans l’agenda partagé des commerciaux et doivent être ' +
  'prévenus des conflits avec les tâches planifiées.';
const DEFAULT_PROJECT = '00000000-0000-0000-0000-000000000001';
const FACT =
  'Lorsqu’une modification de rendez-vous crée un chevauchement avec une tâche planifiée, le commercial est ' +
  'alerté et la tâche planifiée reste prioritaire.';

/** Document joint d'environ 25 000 caractères : le fait n'apparaît qu'en section 10, au-delà de la coupe. */
function longDocument(): string {
  const filler = (n: number) =>
    Array.from({ length: 12 }, (_, i) =>
      `<p>Règle ${n}.${i + 1} : le rendez-vous de type ${n} suit la procédure habituelle de l’agence, ` +
        'sa durée et son lieu sont saisis par le commercial, puis confirmés au client par courriel la veille. ' +
        'Le responsable d’agence consulte le récapitulatif chaque semaine.</p>',
    ).join('');
  let body = '<h1>Règles de gestion des rendez-vous</h1>';
  for (let n = 1; n <= 9; n++) {
    body += `<h2>Règles de type ${n}</h2>${filler(n)}`;
  }
  body += `<h2>Conflits d'agenda</h2><p>${FACT.replace(/’/g, "'")}</p>`;
  return `<html><head><title>Règles des rendez-vous</title></head><body>${body}</body></html>`;
}

/**
 * 025 : un document joint trop long est lu par extraction ciblée (quickstart P1) ; le fait de la
 * fin du document est transmis par son passage, et la version le dit.
 */
test.describe.serial('025 exploration des documents', () => {
  let context: BrowserContext;
  let page: Page;
  let files: string;
  const headers = { Origin: baseURL };

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    await page.request.put('/api/projects/current', { headers, data: { projectId: DEFAULT_PROJECT } });
    files = mkdtempSync(join(tmpdir(), 'spec-writer-exploration-'));
    writeFileSync(join(files, 'Regles rendez-vous.html'), longDocument());
  });

  test.afterAll(async () => {
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: false } });
    await context.close();
  });

  test('025 US1 : document joint trop long lu par extraction ciblée, fait de fin cité', async () => {
    await page.goto('/nouveau');
    await page.getByLabel('Votre besoin').fill(NEED);
    await page.locator('sw-attachments input[type="file"]').setInputFiles(join(files, 'Regles rendez-vous.html'));
    const joined = page.locator('sw-attachments').getByRole('listitem');
    await expect(joined).toContainText('Regles rendez-vous.html');
    await expect(joined).toContainText('trop long : sera lu par extraction ciblée');
    await page.getByRole('button', { name: 'Commencer le questionnaire' }).click();
    await expect(page).toHaveURL(/\/sessions\/[0-9a-f-]{36}$/);

    const card = page.locator('sw-question-card').filter({ hasText: 'Qui doit être alerté' });
    await card.getByRole('option', { name: 'Le commercial' }).click();
    await card.getByRole('button', { name: 'Enregistrer la réponse' }).click();
    await expect(page.getByRole('heading', { name: 'Questionnaire terminé' })).toBeVisible();
    await page.getByRole('button', { name: 'Générer la spécification' }).click();

    await expect(page).toHaveURL(/\/versions\/1$/);
    await expect(page.getByRole('heading', { level: 1, name: "Conflits d'agenda des commerciaux" })).toBeVisible();
    const explored = page.getByRole('region', { name: 'Documents lus par extraction ciblée' });
    await expect(explored).toBeVisible();
    await expect(explored.getByRole('listitem')).toContainText('Règles des rendez-vous');
    await expect(explored.getByRole('listitem')).toContainText('1 passage retenu');
    await expect(explored.getByRole('listitem')).toContainText('lu par modèle de la génération');
    await expect(page.getByText('[document tronqué]')).toHaveCount(0);
    await expectNoA11yViolations(page);
  });
  test('025 US3 : réglage du modèle d’exploration, seuls les modèles qualifiés se choisissent', async () => {
    await page.goto('/configuration');
    const card = page.getByRole('region', { name: 'Exploration des documents' });
    await expect(card).toContainText('Le modèle de la génération lit les documents trop longs.');
    const select = card.getByRole('combobox', { name: 'Modèle d’exploration' });
    await expect(select).toContainText('Modèle de la génération');
    // aucun modèle n'est qualifié dans les E2E : aucun ne se choisit, chacun peut être qualifié sur ce poste
    await select.click();
    await expect(page.getByRole('option', { name: /Grand modèle/ })).toBeDisabled();
    await expect(page.getByRole('option', { name: /Grand modèle/ })).toContainText('non qualifié');
    await page.keyboard.press('Escape');
    await card.getByRole('combobox', { name: 'Modèle à qualifier' }).click();
    await page.getByRole('option', { name: /Grand modèle/ }).click();
    await card.getByRole('button', { name: 'Qualifier ce modèle pour l’exploration' }).click();
    await expect(card).toContainText('requêtes GitHub Copilot');
    await card.getByRole('button', { name: 'Annuler' }).click();
    await expectNoA11yViolations(page);
  });
});
