import { adminHeaders } from "./admin-fixture";
import {openDiscoveryFilters} from './discovery-controls';
import { randomUUID } from 'node:crypto';
import { expect, test } from './fixture-test';

const apiBase = process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080';

test.describe('Pathwise job discovery and tracking', () => {
  let accessToken = '';
  let jobId = 0;
  let title = '';
  let company = '';
  let location = '';

  test.beforeEach(async ({ page, request }) => {
    const suffix = randomUUID().slice(0, 8);
    title = `E2E Java QA Engineer ${suffix}`;
    company = `Pathwise E2E Company ${suffix}`;
    location = `E2E City ${suffix}`;

    const registration = await request.post(`${apiBase}/api/v1/auth/register`, {
      data: {
        email: `pathwise-e2e-${suffix}@example.test`,
        password: `Pathwise-${suffix}-Password`,
      },
    });
    expect(registration.ok()).toBeTruthy();
    accessToken = (await registration.json()).accessToken as string;

    const createdJob = await request.post(`${apiBase}/api/v1/jobs`, {
      headers: adminHeaders(),
      data: {
        title,
        company,
        location,
        sourceJobId: `e2e-${suffix}`,
        skills: ['Java'],
        description: 'Integration-test listing for Java quality assurance.',
      },
    });
    expect(createdJob.ok()).toBeTruthy();
    jobId = (await createdJob.json()).id as number;

    await page.addInitScript((token: string) => {
      localStorage.setItem('jwt_token', token);
    }, accessToken);
    await page.goto('/#Discover%20jobs');
    await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button', { name: 'Discover jobs' }).click();
    await openDiscoveryFilters(page);
    await page.getByRole('combobox', { name: 'Filter by location' }).fill('');
    await page.getByRole('combobox', { name: 'Filter by company' }).fill(company);
    await expect(page.getByRole('button', { name: title })).toBeVisible();
    await page.getByRole('combobox', { name: 'Filter by company' }).press('Escape');
  });

  test.afterEach(async ({ request }) => {
    if (jobId && accessToken) {
      await request.delete(`${apiBase}/api/v1/jobs/${jobId}`, {
        headers: adminHeaders(),
      });
    }
  });

  test('shows persisted role, company, skill, and location suggestions and filters results', async ({ page }) => {
    const roleSearch = page.getByRole('combobox', {
      name: 'Search jobs by role, technology, or company',
    });
    await roleSearch.fill('jav');
    await page.getByRole('option', { name: 'Java technology', exact: true }).click();
    await expect(page.getByRole('button', { name: title })).toBeVisible();

    const companyFilter = page.getByRole('combobox', { name: 'Filter by company' });
    await companyFilter.fill('Pathwise');
    await page.getByRole('option', { name: new RegExp(company) }).click();
    await expect(page.getByRole('button', { name: title })).toBeVisible();

    const skillFilter = page.getByRole('combobox', { name: 'Filter by skill' });
    await skillFilter.fill('Jav');
    await page.getByRole('listbox', { name: 'Skill suggestions' }).getByRole('option', { name: /^Java\s/ }).click();
    await expect(page.getByRole('button', { name: title })).toBeVisible();

    const locationFilter = page.getByRole('combobox', { name: 'Filter by location' });
    await locationFilter.fill('E2E City');
    await page.getByRole('option', { name: new RegExp(location) }).click();
    await expect(page.getByRole('button', { name: title })).toBeVisible();
  });

  test('handles empty and failed search states', async ({ page }) => {
    const roleSearch = page.getByRole('combobox', {
      name: 'Search jobs by role, technology, or company',
    });
    await roleSearch.fill(`no-match-${randomUUID()}`);
    await expect(page.getByRole('heading', { name: 'No roles match your search' })).toBeVisible();

    await page.route('**/api/v1/discovery/page*', (route) => route.abort());
    await roleSearch.fill(`network-error-${randomUUID()}`);
    await expect(page.getByRole('heading', { name: 'We couldn’t load your opportunities' })).toBeVisible();
  });

  test('tracks an applied job and reads the persisted application back', async ({ page, request }) => {
    await page.getByRole('button', { name: title }).click();
    await page.getByText('More',{exact:true}).click();
    await page.getByRole('button', { name: 'Mark as applied' }).click();
    await expect(page.getByText('Marked as applied and added to your tracker')).toBeVisible();

    const applications = await request.get(`${apiBase}/api/v1/applications`, {
      headers: { Authorization: `Bearer ${accessToken}` },
    });
    expect(applications.ok()).toBeTruthy();
    const savedApplications = (await applications.json()) as Array<{
      id: number;
      jobId: number;
      status: string;
    }>;
    expect(savedApplications).toEqual(
      expect.arrayContaining([expect.objectContaining({ jobId, status: 'APPLIED' })]),
    );
    const applicationId = savedApplications.find(application => application.jobId === jobId)!.id;
    const history = await request.get(`${apiBase}/api/v1/applications/${applicationId}/events`, {
      headers: { Authorization: `Bearer ${accessToken}` },
    });
    expect(history.ok()).toBeTruthy();
    const historyBody = await history.text();
    expect(historyBody).not.toContain('passwordHash');
    expect(JSON.parse(historyBody)).toEqual(expect.arrayContaining([
      expect.objectContaining({ toStatus: 'APPLIED' }),
    ]));
  });

  test('concurrent creates remain one application and catalog mutations require admin', async ({ page, request }) => {
    const headers={ Authorization: `Bearer ${accessToken}` };
    await expect(page.getByRole('button',{name:'＋ Add a job',exact:true})).toHaveCount(0);
    expect((await request.post(`${apiBase}/api/v1/jobs`,{headers,data:{title:'Unauthorized'}})).status()).toBe(403);
    const results=await Promise.all(Array.from({length:6},()=>request.post(`${apiBase}/api/v1/applications?jobId=${jobId}`,{headers})));
    for(const result of results)expect(result.ok()).toBeTruthy();
    const rows=await Promise.all(results.map(result=>result.json()));
    expect(new Set(rows.map(row=>row.id)).size).toBe(1);
    const history=await request.get(`${apiBase}/api/v1/applications/${rows[0].id}/events`,{headers});
    expect(await history.json()).toHaveLength(1);
  });

  test('rejects missing and invalid credentials for application data', async ({ request }) => {
    const missingToken = await request.get(`${apiBase}/api/v1/applications`);
    expect(missingToken.status()).toBe(401);

    const invalidToken = await request.get(`${apiBase}/api/v1/applications`, {
      headers: { Authorization: 'Bearer invalid-token' },
    });
    expect(invalidToken.status()).toBe(401);
  });
});
