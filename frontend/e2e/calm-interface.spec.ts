import {expect,test,Page} from '@playwright/test';

async function discovery(page:Page) {
  const requests:URL[]=[];const errors:string[]=[];page.on('pageerror',error=>errors.push(error.message));
  await page.route('**/api/v1/**',async route=>{
    const url=new URL(route.request().url());
    if(url.pathname.endsWith('/public/job-sources'))return route.fulfill({json:{sources:{},catalog:[],automaticRefresh:true,defaultIntervalMs:60000}});
    if(url.pathname.endsWith('/suggestions'))return route.fulfill({json:[]});
    if(url.pathname.endsWith('/search')){requests.push(url);return route.fulfill({json:{items:[{id:91,title:'Operations Associate',company:'Example Team',location:'Mumbai, India',description:'Work with customers and improve daily operations.',isActive:true,applicationUrl:'https://example.test/jobs/91',employmentType:url.searchParams.get('employmentType')||'FULL_TIME'}],totalElements:1,hasNext:false}});}
    return route.fulfill({json:[]});
  });
  await page.goto('/#Discover%20jobs');await expect(page.getByRole('button',{name:'Operations Associate',exact:true})).toBeVisible();
  return {requests,errors};
}

test('quiet discovery keeps role and location visible and advanced filters optional without losing values',async({page})=>{
  const state=await discovery(page);
  await expect(page.getByRole('combobox',{name:'Filter by location'})).toBeVisible();
  await expect(page.getByRole('combobox',{name:'Filter by company'})).toBeHidden();
  await expect(page.getByRole('navigation',{name:'Product navigation'})).toBeHidden();
  await expect(page.getByRole('navigation',{name:'Main navigation'})).toBeVisible();
  await page.getByRole('button',{name:/Show filters/}).click();
  await page.getByRole('combobox',{name:'Filter by company'}).fill('Example');
  await page.getByRole('button',{name:/Hide filters/}).click();
  await expect(page.getByRole('region',{name:'Active search filters'})).toContainText('Company: Example');
  await page.getByRole('button',{name:/Show filters/}).click();
  await expect(page.getByRole('combobox',{name:'Filter by company'})).toHaveValue('Example');
  expect(state.errors).toEqual([]);
});

test('quick filters send real backend criteria and reset without clearing the visible search location',async({page})=>{
  const state=await discovery(page);
  for(const [name,key,value] of [['Internships','employmentType','INTERNSHIP'],['Entry level','experience','ENTRY_LEVEL'],['Past week','postedWithinDays','7']]) {
    const received=page.waitForResponse(response=>new URL(response.url()).pathname.endsWith('/jobs/search')&&new URL(response.url()).searchParams.get(key)===value);
    await page.getByRole('button',{name,exact:true}).click();await received;
    await expect(page.getByRole('button',{name,exact:true})).toHaveAttribute('aria-pressed','true');
  }
  await page.getByRole('button',{name:'Reset filters',exact:true}).click();
  await expect.poll(()=>state.requests[state.requests.length-1]?.searchParams.has('employmentType')).toBe(false);
  await expect.poll(()=>state.requests[state.requests.length-1]?.searchParams.has('experience')).toBe(false);
  await expect.poll(()=>state.requests[state.requests.length-1]?.searchParams.has('postedWithinDays')).toBe(false);
  await expect(page.getByRole('combobox',{name:'Filter by location'})).toHaveValue('India');
  await expect(page.getByRole('button',{name:'Internships',exact:true})).toHaveAttribute('aria-pressed','false');
  expect(state.errors).toEqual([]);
  await page.screenshot({path:'../target/calm-discovery-desktop.png',fullPage:true});
});

test('mobile menu retains private destinations and search stays usable with reduced motion',async({page})=>{
  await page.setViewportSize({width:390,height:844});await page.emulateMedia({reducedMotion:'reduce'});
  const state=await discovery(page);
  await expect(page.getByRole('combobox',{name:'Filter by location'})).toBeVisible();
  await page.getByRole('navigation',{name:'Product navigation'}).locator('summary').click();
  await page.getByRole('navigation',{name:'Product navigation'}).getByRole('button',{name:'Profile',exact:true}).click();
  const dialog=page.getByRole('dialog');await expect(dialog).toBeVisible();
  await page.keyboard.press('Escape');await expect(dialog).toBeHidden();
  await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  await expect(page.getByRole('navigation',{name:'Main navigation'}).getByRole('button')).toHaveCount(4);
  await expect.poll(()=>page.locator('.sidebar').evaluate(element=>Math.abs(element.getBoundingClientRect().bottom-innerHeight))).toBeLessThan(2);
  await page.setViewportSize({width:320,height:740});
  await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  await page.setViewportSize({width:390,height:844});
  expect(state.errors).toEqual([]);
  await page.screenshot({path:'../target/calm-discovery-mobile.png',fullPage:false});
});
