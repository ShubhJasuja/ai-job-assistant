import {expect, test, Page} from '@playwright/test';
import {openDiscoveryFilters} from './discovery-controls';

const role = {id:91201,title:'Product Operations Associate',company:'Example Careers',location:'Bengaluru, India',description:'Support operations and improve customer workflows.',isActive:true,applicationUrl:'https://employer.example.test/jobs/operations',skills:['Operations']};

async function setup(page:Page, authenticated=true) {
  let reports=0;
  let fail=false;
  const applications:Record<string,unknown>[]=[];
  if(authenticated) await page.addInitScript(()=>localStorage.setItem('jwt_token','fixture-account-token'));
  await page.context().route('https://employer.example.test/**',route=>route.fulfill({contentType:'text/html',body:'<h1>Owned employer fixture</h1><p>No submission occurs.</p>'}));
  await page.route('**/api/v1/**',async route=>{
    const url=new URL(route.request().url());
    if(url.pathname.endsWith('/public/job-sources'))return route.fulfill({json:{sources:{},catalog:[],automaticRefresh:true,defaultIntervalMs:60000}});
    if(url.pathname.endsWith('/report-applied')) {
      reports++;
      if(fail) return route.fulfill({status:409,json:{message:'Resolve the existing uncertain execution first.'}});
      expect(route.request().postDataJSON()).toEqual({jobId:role.id,confirmed:true});
      const response={id:42,jobId:role.id,jobTitle:role.title,company:role.company,status:'APPLIED',submissionMethod:'USER_REPORTED',submissionConfirmed:false,submissionReceipt:null};
      applications.push(response);return route.fulfill({json:response});
    }
    if(url.pathname.endsWith('/suggestions'))return route.fulfill({json:[]});
    if(url.pathname.endsWith('/page')||url.pathname.endsWith('/search'))return route.fulfill({json:{items:[role],totalElements:1,hasNext:false}});
    if(url.pathname.endsWith('/profile'))return route.fulfill({json:{name:'Sample Candidate',email:'candidate@example.test',skills:[],preferredRoles:'Operations'}});
    if(url.pathname.endsWith('/applications'))return route.fulfill({json:applications});
    if(url.pathname.endsWith('/stats'))return route.fulfill({json:{}});
    return route.fulfill({json:[]});
  });
  await page.goto('/#Discover%20jobs');
  await expect(page.getByRole('button',{name:role.title,exact:true})).toBeVisible();
  return {reports:()=>reports,fail:()=>{fail=true;},succeed:()=>{fail=false;}};
}

async function openAndReturn(page:Page, inDrawer=false) {
  const scope=inDrawer?page.getByRole('dialog'):page.locator('.job-card');
  const popupEvent=page.waitForEvent('popup');
  await scope.getByRole('link',{name:'Apply on employer site ↗',exact:true}).click();
  const popup=await popupEvent;
  await expect(popup.getByRole('heading',{name:'Owned employer fixture'})).toBeVisible();
  await popup.close(); await page.bringToFront();
  // Browser focus delivery differs in headless runs. Exercise the same visible-return events deterministically.
  await page.evaluate(()=>{window.dispatchEvent(new Event('blur'));window.dispatchEvent(new Event('focus'));});
  await expect(page.getByRole('region',{name:'Record employer application'})).toBeVisible();
}

test('one-action employer handoff preserves search and never records submission on open, focus or dismissal',async({page})=>{
  const state=await setup(page);
  const keyword=page.getByRole('combobox',{name:'Search jobs by role, technology, or company'});
  await keyword.fill('operations'); await openDiscoveryFilters(page);await page.getByRole('combobox',{name:'Filter by company'}).fill('Example');
  await openAndReturn(page);
  expect(state.reports()).toBe(0);
  await expect(keyword).toHaveValue('operations');
  await expect(page.getByRole('combobox',{name:'Filter by company'})).toHaveValue('Example');
  await page.getByRole('button',{name:'Not yet',exact:true}).click();
  await expect(page.getByRole('region',{name:'Record employer application'})).toBeHidden();
  await page.evaluate(()=>{window.dispatchEvent(new Event('blur'));window.dispatchEvent(new Event('focus'));});
  await expect(page.getByRole('region',{name:'Record employer application'})).toBeHidden();
  expect(state.reports()).toBe(0);
});

test('explicit confirmation records only the reviewed job and keeps the selected drawer',async({page})=>{
  const state=await setup(page);
  await page.getByRole('button',{name:role.title,exact:true}).click();
  await openAndReturn(page,true);
  await page.getByRole('button',{name:'Yes, I submitted',exact:true}).click();
  await expect(page.getByRole('region',{name:'Record employer application'})).toBeHidden();
  await expect(page.getByRole('dialog')).toBeVisible();
  await expect(page.getByRole('heading',{name:role.title,exact:true})).toBeVisible();
  await expect(page.locator('.toast-message')).toContainText('Recorded as user-reported. No employer receipt has been verified.');
  expect(state.reports()).toBe(1);
  await page.getByRole('button',{name:'Close job details'}).click();
  await page.screenshot({path:'../target/fast-apply-desktop.png',fullPage:true});
});

test('failed report preserves the prompt and supports a deliberate retry',async({page})=>{
  const state=await setup(page);state.fail();
  await openAndReturn(page);
  await page.getByRole('button',{name:'Yes, I submitted',exact:true}).click();
  await expect(page.getByRole('region',{name:'Record employer application'}).getByRole('alert')).toContainText('uncertain');
  state.succeed();await page.getByRole('button',{name:'Yes, I submitted',exact:true}).click();
  await expect(page.getByRole('region',{name:'Record employer application'})).toBeHidden();
  expect(state.reports()).toBe(2);
});

test('anonymous users can apply without a preparation or login wall and dismiss tracking',async({page})=>{
  const state=await setup(page,false);await openAndReturn(page);
  await expect(page.getByRole('button',{name:'I submitted · sign in to track'})).toBeVisible();
  await expect(page.getByRole('dialog')).toBeHidden();
  await page.getByRole('button',{name:'Dismiss application reminder'}).click();
  expect(state.reports()).toBe(0);
});

test('sign-in from a guest submission reminder has one usable foreground dialog and sends no report yet',async({page})=>{
  const state=await setup(page,false);await openAndReturn(page);
  await page.getByRole('button',{name:'I submitted · sign in to track'}).click();
  await expect(page.getByRole('dialog')).toHaveCount(1);
  await expect(page.getByLabel('Email address',{exact:true})).toBeVisible();
  await page.getByLabel('Email address',{exact:true}).fill('sample@example.test');
  expect(state.reports()).toBe(0);
  await page.keyboard.press('Escape');await expect(page.getByRole('dialog')).toHaveCount(0);
});

test('session expiry clears pending reminders rather than assigning them to a different account',async({page})=>{
  const state=await setup(page);await openAndReturn(page);
  await page.evaluate(()=>{localStorage.removeItem('jwt_token');window.dispatchEvent(new Event('pathwise:session-expired'));});
  await expect(page.getByRole('dialog')).toBeVisible();await page.keyboard.press('Escape');
  await expect(page.getByRole('region',{name:'Record employer application'})).toBeHidden();
  expect(state.reports()).toBe(0);
});

test('closed, unavailable and unsafe destinations have no direct-apply link',async({page})=>{
  await setup(page,false);
  const invalid=[{...role,id:1,isActive:false},{...role,id:2,applicationCapability:'UNAVAILABLE'},{...role,id:3,applicationUrl:'javascript:alert(1)'},{...role,id:4,applicationUrl:'https://name:secret@employer.example.test/jobs/operations'}];
  await page.route('**/api/v1/jobs/search*',route=>route.fulfill({json:{items:invalid,totalElements:4,hasNext:false}}));
  await page.getByRole('combobox',{name:'Search jobs by role, technology, or company'}).fill('unsafe');
  await expect(page.locator('.job-card')).toHaveCount(3);
  await expect(page.getByRole('link',{name:'Apply on employer site ↗'})).toHaveCount(0);
});

test('mobile reduced-motion handoff keeps controls readable and keyboard accessible',async({page})=>{
  await page.setViewportSize({width:390,height:844});await page.emulateMedia({reducedMotion:'reduce'});
  await setup(page,false);
  const apply=page.locator('.job-card').getByRole('link',{name:'Apply on employer site ↗'});
  await apply.focus();await expect(apply).toBeFocused();
  const popupEvent=page.waitForEvent('popup');await apply.press('Enter');const popup=await popupEvent;await popup.close();
  await page.evaluate(()=>{window.dispatchEvent(new Event('blur'));window.dispatchEvent(new Event('focus'));});
  await expect(page.getByRole('region',{name:'Record employer application'})).toBeVisible();
  await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  await page.screenshot({path:'../target/fast-apply-mobile.png',fullPage:true});
});
