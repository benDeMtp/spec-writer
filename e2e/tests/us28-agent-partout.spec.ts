import { expect, test, type BrowserContext, type Page } from '@playwright/test';
import { expectNoA11yViolations } from './support/a11y';
import { ensureCopilotConnected } from './support/copilot';
import { baseURL, storageStatePath } from './support/env';

const DEFAULT_PROJECT = '00000000-0000-0000-0000-000000000001';
/** Même besoin que us14 : questions et spécification rejouées par les mêmes entrées. */
const NEED =
  'Les assistantes doivent pouvoir réserver une salle de réunion pour un comité, et voir les salles libres du jour.';

/**
 * 028 (quickstart 1 à 4, 8, 9) : l'agent sur tous les écrans du projet, dans un panneau qui reste
 * ouvert d'une page à l'autre et sait ce que l'écran montre. L'IA est rejouée (entrées 28-panneau).
 */
test.describe.serial('028 agent sur tous les écrans', () => {
  let context: BrowserContext;
  let page: Page;
  let sessionId = '';
  let storyName = '';
  const headers = { Origin: baseURL };

  const toggle = () => page.locator('#agent-toggle');
  const panel = () => page.locator('#agent-panel');
  const composer = () => panel().getByLabel('Votre question');
  const contextLine = () => panel().getByTestId('agent-context');

  test.beforeAll(async ({ browser }) => {
    context = await browser.newContext({ baseURL, storageState: storageStatePath });
    page = await context.newPage();
    await ensureCopilotConnected(page.request);
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: true } });
    await page.request.put('/api/projects/current', { headers, data: { projectId: DEFAULT_PROJECT } });
    let session = await (await page.request.post('/api/sessions', { headers, data: { need: NEED } })).json();
    sessionId = session.id;
    while (session.currentBatch.length) {
      const q = session.currentBatch[0];
      session = await (
        await page.request.put(`/api/sessions/${sessionId}/questions/${q.id}/answer`, {
          headers,
          data: { value: q.defaultValue ?? q.suggestions[0] ?? 'Oui' },
        })
      ).json();
    }
    expect((await page.request.post(`/api/sessions/${sessionId}/versions`, { headers })).status()).toBe(201);
    // un nom à elle : us14 part du même besoin, et garde des conversations de story détachées
    storyName = `Agent partout E2E ${Date.now()}`;
    expect((await page.request.patch(`/api/sessions/${sessionId}`, { headers, data: { name: storyName } })).status()).toBe(200);
  });

  test.afterAll(async () => {
    await page.request.delete(`/api/sessions/${sessionId}?discussions=delete`, { headers });
    for (const c of await (await page.request.get(`/api/projects/${DEFAULT_PROJECT}/conversations`)).json()) {
      if ((c.name as string).includes('E2E-PANNEAU') || (c.name as string).startsWith('Story : ')) {
        await page.request.delete(`/api/conversations/${c.id}`, { headers });
      }
    }
    await page.request.put('/api/consents/COPILOT', { headers, data: { granted: false } });
    await context.close();
  });

  test('A1 : le panneau s’ouvre à côté de la version, qui reste lisible, et l’agent voit cette version', async () => {
    await page.goto(`/sessions/${sessionId}/versions/1`);
    await expect(toggle()).toHaveAttribute('aria-expanded', 'false');
    await toggle().click();
    await expect(toggle()).toHaveAttribute('aria-expanded', 'true');
    await expect(panel()).toBeVisible();
    await expect(contextLine()).toContainText(`L’agent voit : ${storyName}, v1`);
    // le document reste à gauche du panneau, sans être recouvert
    const doc = (await page.getByRole('heading', { level: 1 }).boundingBox())!;
    const side = (await panel().boundingBox())!;
    expect(doc.x + doc.width).toBeLessThanOrEqual(side.x + 1);
    await expect(composer()).toBeFocused();
    await expectNoA11yViolations(page);
  });

  test('A2 : la question part avec la version affichée, et en garde la trace', async () => {
    await composer().fill('E2E-PANNEAU Que dit cette version ?');
    await composer().press('Enter');
    await expect(panel().locator('li.question').last().locator('.seen')).toContainText(`${storyName}, v1`);
    await expect(panel().locator('li.answer').last()).toContainText('salle de réunion');
    const conversation = await (await page.request.get(`/api/sessions/${sessionId}/discussion`)).json();
    const detail = await (await page.request.get(`/api/conversations/${conversation.conversationId}`)).json();
    expect(detail.name).toBe(`Story : ${storyName}`);
    expect(detail.messages[0].context).toEqual({ kind: 'VERSION', ref: `${sessionId}@v1`, label: `${storyName}, v1`, withdrawn: false });
  });

  test('A3 : le panneau reste ouvert d’une page à l’autre, et après rechargement', async () => {
    await page.getByRole('navigation', { name: 'Navigation principale' }).getByRole('link', { name: 'Stories' }).click();
    await expect(page).toHaveURL(/\/stories$/);
    await expect(panel()).toBeVisible();
    await expect(panel().locator('li.answer').last()).toContainText('salle de réunion');
    // écran sans objet : l'agent ne voit que le projet
    await expect(contextLine()).toContainText('L’agent voit : projet');
    await page.reload();
    await expect(panel()).toBeVisible();
    // Échap ferme le panneau et rend le focus au bouton
    await composer().focus();
    await page.keyboard.press('Escape');
    await expect(panel()).toHaveCount(0);
    await expect(toggle()).toBeFocused();
  });

  test('A4 : le contexte se retire pour une question qui n’a rien à voir', async () => {
    await page.goto(`/sessions/${sessionId}/versions/1`);
    await toggle().click();
    await expect(contextLine()).toContainText(`${storyName}, v1`);
    await contextLine().getByRole('button', { name: `Retirer le contexte ${storyName}, v1` }).click();
    await expect(contextLine()).toContainText('Sans contexte');
    await composer().fill('E2E-PANNEAU Et en général ?');
    await composer().press('Enter');
    await expect(panel().locator('li.answer').last()).toContainText('connaissance du projet');
    await expect(panel().locator('li.question').last().locator('.seen')).toHaveCount(0);
    await contextLine().getByRole('button', { name: /^Remettre le contexte/ }).click();
    await expect(contextLine()).toContainText('L’agent voit :');
  });

  test('A5 : la conversation de la story se retrouve dans l’historique, puis en plein écran', async () => {
    await page.goto('/');
    await expect(panel()).toBeVisible();
    await panel().getByRole('button', { name: 'Nouvelle conversation' }).click();
    await panel().getByRole('button', { name: 'Historique' }).click();
    const history = panel().locator('#agent-history');
    await expect(history.locator('.about').filter({ hasText: `Story : ${storyName}` })).toHaveCount(1);
    await history.getByRole('link', { name: `Story : ${storyName}` }).click();
    await expect(page).toHaveURL(/\/$/);
    await expect(panel().locator('li.question')).toHaveCount(2);

    await panel().getByRole('button', { name: 'Agrandir' }).click();
    await expect(page).toHaveURL(/\/conversations\/[0-9a-f-]{36}$/);
    await expect(page.locator('#agent-toggle')).toHaveCount(0);
    await expect(page.locator('li.question')).toHaveCount(2);
    await page.getByRole('button', { name: 'Réduire' }).click();
    await expect(page).toHaveURL(/\/$/);
    await expect(panel()).toBeVisible();
    await expect(panel().locator('li.question')).toHaveCount(2);
  });

  test('A6 : fenêtre étroite, le panneau passe par-dessus l’écran', async () => {
    await page.setViewportSize({ width: 900, height: 900 });
    await expect(page.getByRole('dialog', { name: /Story|Conversation|Agent/ })).toBeVisible();
    await expectNoA11yViolations(page);
    await page.keyboard.press('Escape');
    await expect(panel()).toHaveCount(0);
    await page.setViewportSize({ width: 1280, height: 900 });
  });
});
