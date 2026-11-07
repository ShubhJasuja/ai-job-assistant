import { expect, test } from '@playwright/test';

test('keeps server synonym and multi-field matches visible', async ({ page }) => {
  await page.route('**/api/v1/jobs/suggestions*', route => route.fulfill({ json: [] }));
  await page.route('**/api/v1/jobs/search*', route => route.fulfill({ json: {
    items: [{ id: 901, title: 'Software Engineer', company: 'Acme', location: 'London',
      skills: ['Java'], isActive: true, remoteStatus: 'REMOTE' }],
    totalElements: 1, hasNext: false,
  } }));
  await page.goto('/#Discover%20jobs');
  await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button', { name: 'Discover jobs' }).click();
  const search = page.getByRole('combobox', { name: 'Search jobs by role, technology, or company' });
  for (const keyword of ['software developer', 'java london']) {
    const response = page.waitForResponse(res => res.url().includes('/jobs/search') &&
      new URL(res.url()).searchParams.get('keyword') === keyword);
    await search.fill(keyword);
    await response;
    await expect(page.getByRole('button', { name: 'Software Engineer', exact: true })).toBeVisible();
  }
});

test('deduplicates adjacent pages while advancing by the number of server rows consumed', async ({ page }) => {
  const item = (id: number) => ({id, title: `Fixture role ${id}`, company: 'Owned fixture', location: 'India', skills: [], isActive: true});
  const offsets: number[] = [];
  await page.route('**/api/v1/jobs/search*', route => {
    const offset = Number(new URL(route.request().url()).searchParams.get('offset'));
    offsets.push(offset);
    const ids = offset === 0 ? [901, 902] : offset === 2 ? [902, 903] : offset === 4 ? [904] : [];
    return route.fulfill({json: {items: ids.map(item), totalElements: 5, hasNext: offset < 4}});
  });
  await page.goto('/#Discover%20jobs');
  const more = page.getByRole('button', {name: /Show more roles/});
  await more.click();
  await expect(page.getByRole('button', {name: 'Fixture role 903', exact: true})).toBeVisible();
  await expect(page.getByRole('button', {name: 'Fixture role 902', exact: true})).toHaveCount(1);
  await more.click();
  await expect(page.getByRole('button', {name: 'Fixture role 904', exact: true})).toBeVisible();
  await expect(more).toHaveCount(0);
  expect(offsets.filter(offset => offset > 0)).toEqual([2, 4]);
});

for (const viewport of [{width: 1440, height: 900}, {width: 390, height: 844}]) {
  test(`keeps candidate discovery on Pathwise at ${viewport.width}px`, async ({page}) => {
    await page.setViewportSize(viewport);
    const destination = 'https://job-boards.greenhouse.io/owned-fixture/jobs/123';
    const job = {id: 901, title: 'Fixture engineer', company: 'Owned fixture', location: 'India',
      skills: ['Java'], isActive: true, source: 'greenhouse', applicationUrl: destination, description: 'Maintain Java services.'};
    await page.route('**/api/v1/jobs/search*', route => route.fulfill({json: {items: [job], totalElements: 1, hasNext: false}}));
    const diagnostics: string[] = [];
    page.on('request', request => {if (request.url().includes('/public/job-sources')) diagnostics.push(request.url());});
    await page.goto('/#Discover%20jobs');
    await page.getByRole('button', {name: job.title, exact: true}).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByText(job.description)).toBeVisible();
    await dialog.getByText('Source and freshness', {exact: true}).click();
    await expect(dialog.getByText('Source: greenhouse.', {exact: false})).toBeVisible();
    await expect(dialog.getByRole('link', {name: /Apply on employer site/})).toHaveAttribute('href', destination);
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(page.getByText('Other places to search')).toHaveCount(0);
    await expect(page.locator('.source-status')).toHaveCount(0);
    expect(diagnostics).toEqual([]);
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
    await page.screenshot({path: `../target/discovery-candidate-${viewport.width}.png`, fullPage: true});
  });
}

test('keeps catalog diagnostics available in the administrator view', async ({page}) => {
  const claims = Buffer.from(JSON.stringify({sub: 'admin@example.test', userId: 7, role: 'ADMIN'})).toString('base64url');
  // The token is only a UI fixture. Every matching API call is intercepted.
  await page.addInitScript(value => localStorage.setItem('jwt_token', value), `fixture.${claims}.fixture`);
  await page.route('**/api/v1/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (path.endsWith('/discovery/page')) return route.fulfill({json: {items: [], totalElements: 0, hasNext: false}});
    if (path.endsWith('/public/job-sources')) return route.fulfill({json: {
      automaticRefresh: true, catalog: [{source: 'greenhouse'}],
      sources: {greenhouse: {status: 'DOWN', lastSuccessAt: null, lastAttemptAt: null, lastFailureType: 'HTTP 429', consecutiveFailures: 1}}
    }});
    if (path.endsWith('/refresh/status')) return route.fulfill({json: {state: 'IDLE'}});
    return route.fulfill({json: []});
  });
  await page.goto('/#Discover%20jobs');
  await page.locator('.source-status > summary').click();
  await expect(page.getByText('Last failure: HTTP 429', {exact: true})).toBeVisible();
  await expect(page.getByRole('region', {name: 'Background catalog collection'})).toBeVisible();
  await expect(page.getByText('Other places to search')).toHaveCount(0);
});
