import {test,expect} from '@playwright/test';
const api='http://127.0.0.1:8080/api/v1';
test.use({viewport:{width:1440,height:1000}});

test('expanded authorized India feeds, source status and server-side sorting work together',async({page,request})=>{
  const errors:string[]=[];page.on('pageerror',e=>errors.push(e.message));
  for(const company of ['Tide','Groww','Paytm','Sarvam']){
    const response=await request.get(`${api}/jobs/search`,{params:{company,location:'India',limit:1}});expect(response.ok()).toBeTruthy();const result=await response.json();expect(result.totalElements).toBeGreaterThan(0);expect(result.items[0].company.toLowerCase()).toContain(company.toLowerCase());
  }
  const status=await(await request.get(`${api}/public/job-sources`)).json();
  for(const source of ['greenhouse','lever','ashby'])expect(status.sources[source].status).toBe('UP');
  await page.goto('/#Discover%20jobs');
  await expect(page.locator('.job-card').first()).toBeVisible();
  await page.locator('.source-status > summary').click();
  await expect(page.locator('.source-status > .source-grid')).toContainText('Last successful sync:');
  if(!status.configuration.jooble.enabled){await expect(page.locator('.source-status > .source-grid')).toContainText(status.configuration.jooble.reason);expect(status.configuration.jooble.requestsUsed).toBe(0);}
  await page.locator('.source-status > summary').click();
  const filters=page.getByRole('button',{name:/filters · Company/});if(await filters.getAttribute('aria-expanded')==='false')await filters.click();
  const ashbyRequest=page.waitForResponse(r=>r.url().includes('/jobs/search?')&&r.url().includes('source=ashby')&&r.status()===200);
  await page.getByLabel('Job source',{exact:true}).selectOption('ashby');await ashbyRequest;
  await expect(page.locator('.job-card').first()).toContainText(/via ashby/i);
  const relevant=page.waitForResponse(r=>r.url().includes('/jobs/search?')&&r.url().includes('sort=RELEVANCE')&&r.status()===200);
  await page.getByLabel('Sort results').selectOption('RELEVANCE');await relevant;
  await expect(page.getByLabel('Sort results')).toHaveValue('RELEVANCE');
  const internships=page.waitForResponse(r=>r.url().includes('/jobs/search?')&&r.url().includes('employmentType=INTERNSHIP')&&r.status()===200);
  await page.getByLabel('Employment type',{exact:true}).selectOption('INTERNSHIP');await internships;
  await expect(page.locator('.job-card').first()).toContainText('INTERNSHIP');
  await page.screenshot({path:'../target/expanded-discovery-desktop.png',fullPage:false});
  await page.setViewportSize({width:390,height:844});
  await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  expect(await page.getByLabel('Sort results').evaluate(e=>e.getBoundingClientRect().height)).toBeGreaterThanOrEqual(44);
  await page.screenshot({path:'../target/expanded-discovery-mobile.png',fullPage:false});
  await page.route('**/api/v1/public/job-sources',route=>route.fulfill({json:{...status,sources:{...status.sources,greenhouse:{...status.sources.greenhouse,status:'DOWN',lastFailureType:'HTTP 429',consecutiveFailures:1}}}}));
  await page.reload();await page.locator('.source-status > summary').click();
  await expect(page.locator('.source-status > .source-grid')).toContainText('Last failure: HTTP 429');
  await expect(page.locator('.source-status > summary')).toContainText('checks need attention');
  expect(errors).toEqual([]);
});
