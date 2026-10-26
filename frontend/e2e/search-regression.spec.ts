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
