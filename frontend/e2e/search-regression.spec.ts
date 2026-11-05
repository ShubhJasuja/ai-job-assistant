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
