import { expect, test } from './fixture-test';
import { randomUUID } from 'node:crypto';

test.use({ viewport: { width: 320, height: 800 }, reducedMotion: 'reduce' });

test('skip links move keyboard focus without changing the route', async ({ page }) => {
  for (const [route, mainId] of [['Home', 'landing-content'], ['Discover%20jobs', 'workspace-content']]) {
    await page.goto(`/#${route}`);
    const main = page.locator(`main#${mainId}`);
    await expect(main).toBeVisible();
    const skip = page.getByRole('link', { name: 'Skip to content' });
    await skip.focus();
    await skip.press('Enter');
    await expect(main).toBeFocused();
    await expect(page).toHaveURL(new RegExp(`#${route}$`));
  }
});

test('the mobile Home menu fits the viewport and Escape returns focus to its toggle', async ({ page }) => {
  await page.goto('/#Home');
  const menu = page.getByRole('navigation', { name: 'Product navigation' }).locator('details');
  const toggle = menu.locator('summary');
  await toggle.press('Enter');
  const firstAction = menu.getByRole('button', { name: 'Home', exact: true });
  await expect(firstAction).toBeVisible();
  const bounds = await menu.locator('div').boundingBox();
  expect(bounds?.x).toBeGreaterThanOrEqual(0);
  expect(bounds!.x + bounds!.width).toBeLessThanOrEqual(320);
  await firstAction.press('Escape');
  await expect(firstAction).toBeHidden();
  await expect(toggle).toBeFocused();
});

test('expanded Discovery filters fit a narrow screen and clearing search restores focus', async ({ page }) => {
  await page.goto('/#Discover%20jobs');
  await page.getByRole('button', { name: /Show filters/i }).click();
  const filters = page.locator('#discovery-filters');
  await expect(filters).toBeVisible();
  await expect.poll(() => filters.evaluate(panel => panel.scrollWidth <= panel.clientWidth)).toBe(true);
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth)).toBe(320);

  const keyword = page.locator('.search-box').getByRole('combobox');
  expect((await keyword.boundingBox())?.height).toBeGreaterThanOrEqual(40);
  await keyword.fill('Backend');
  await page.getByRole('button', { name: 'Clear search' }).click();
  await expect(keyword).toHaveValue('');
  await expect(keyword).toBeFocused();
});

test('a populated application list fits the tablet workspace', async ({ page, request }) => {
  const api = (process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
  const password = 'Tracker-Layout-Fixture1';
  const registration = await request.post(`${api}/auth/register`, {
    data: { email: `tracker-layout-${randomUUID()}@example.test`, name: 'Tracker layout fixture', password },
  });
  expect(registration.ok()).toBeTruthy();
  const { accessToken } = await registration.json();
  const headers = { Authorization: `Bearer ${accessToken}` };
  try {
    const listing = await request.get(`${api}/jobs/search?limit=1`);
    expect(listing.ok()).toBeTruthy();
    const [job] = (await listing.json()).items;
    expect(job?.id).toBeDefined();
    expect((await request.post(`${api}/applications?jobId=${job.id}`, { headers })).ok()).toBeTruthy();

    await page.addInitScript(token => localStorage.setItem('jwt_token', token), accessToken);
    await page.setViewportSize({ width: 768, height: 900 });
    await page.goto('/#Applications');
    const row = page.locator('.compact-tracker-row');
    await expect(row).toContainText(job.title);
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth)).toBe(768);
    await expect.poll(() => row.evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true);
  } finally {
    const deleted = await request.post(`${api}/account/delete`, {
      headers, data: { password, confirmation: 'DELETE MY ACCOUNT' },
    });
    expect(deleted.ok()).toBeTruthy();
  }
});
