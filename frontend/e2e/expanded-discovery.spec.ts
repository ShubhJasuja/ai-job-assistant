import {test,expect} from './fixture-test';
import {openDiscoveryFilters} from './discovery-controls';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
test.use({viewport:{width:1440,height:1000}});

test('India provider inventory and health are available through the real API',async({request})=>{
  await Promise.all(['Tide','Groww','Paytm','Sarvam'].map(async company=>{
    const response=await request.get(`${api}/jobs/search`,{params:{company,location:'India',limit:1}});
    expect(response.ok()).toBeTruthy();
    const result=await response.json();
    expect(result.totalElements).toBeGreaterThan(0);
    expect(result.items[0].company.toLowerCase()).toContain(company.toLowerCase());
  }));
  const status=await(await request.get(`${api}/public/job-sources`)).json();
  for(const source of ['greenhouse','lever','ashby'])expect(status.sources[source].status).toBe('UP');
});

test('India provider results and server-side sorting work together',async({page})=>{
  const errors:string[]=[];page.on('pageerror',e=>errors.push(e.message));
  await page.goto('/#Discover%20jobs');
  await expect(page.locator('.job-card').first()).toBeVisible();
  await expect(page.locator('.source-status')).toHaveCount(0);
  await openDiscoveryFilters(page);
  const ashbyRequest=page.waitForResponse(r=>r.url().includes('/jobs/search?')&&r.url().includes('source=ashby')&&r.status()===200);
  await page.getByLabel('Job source',{exact:true}).selectOption('ashby');
  const ashbyJobs=(await (await ashbyRequest).json()).items as {source:string;title:string}[];
  expect(ashbyJobs.length).toBeGreaterThan(0);
  expect(ashbyJobs.every(job=>job.source==='ashby')).toBe(true);
  await expect(page.locator('.job-card').first()).toContainText(ashbyJobs[0].title);
  await expect(page.getByRole('region',{name:'Active search filters'})).toContainText('Source: ashby');
  const relevant=page.waitForResponse(r=>r.url().includes('/jobs/search?')&&r.url().includes('sort=RELEVANCE')&&r.status()===200);
  await page.getByRole('group',{name:'Sort results',exact:true}).getByRole('radio',{name:'Relevance',exact:true}).check();await relevant;
  await expect(page.getByRole('radio',{name:'Relevance',exact:true})).toBeChecked();
  const internships=page.waitForResponse(r=>r.url().includes('/jobs/search?')&&r.url().includes('employmentType=INTERNSHIP')&&r.status()===200);
  await page.getByLabel('Employment type',{exact:true}).selectOption('INTERNSHIP');
  const internshipJobs=(await (await internships).json()).items as {employmentType:string}[];
  expect(internshipJobs.length).toBeGreaterThan(0);
  expect(internshipJobs.every(job=>job.employmentType==='INTERNSHIP')).toBe(true);
  await expect(page.locator('.job-card').first().getByText('Internship',{exact:true})).toBeVisible();
  await page.screenshot({path:'../target/expanded-discovery-desktop.png',fullPage:false});
  await page.setViewportSize({width:390,height:844});
  await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  expect(await page.getByRole('radio',{name:'Relevance',exact:true}).evaluate(e=>e.closest('label')?.getBoundingClientRect().height)).toBeGreaterThanOrEqual(44);
  await page.screenshot({path:'../target/expanded-discovery-mobile.png',fullPage:false});
  expect(errors).toEqual([]);
});
