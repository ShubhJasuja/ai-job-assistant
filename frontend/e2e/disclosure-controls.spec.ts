import {test,expect} from './fixture-test';
import {randomUUID} from 'node:crypto';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
test('disclosures replace triangle markers and retain keyboard behavior, hidden content and edits',async({page,request})=>{
 await page.emulateMedia({reducedMotion:'reduce'});
 const password='Disclosure-Fixture-Password1';
 const response=await request.post(`${api}/auth/register`,{data:{email:`disclosure-${randomUUID()}@example.test`,password,name:'Disclosure Review'}});
 expect(response.ok()).toBeTruthy();const token=(await response.json()).accessToken,headers={Authorization:`Bearer ${token}`};const errors:string[]=[];page.on('pageerror',error=>errors.push(error.message));
 try {
  expect((await request.post(`${api}/resumes`,{headers,data:{title:'Disclosure original',content:'Reviewed structure',design:{template:'CLASSIC',fullName:'Disclosure Review',headline:'Operations coordinator',contact:'Pune, India',sections:[{heading:'Professional experience across operations and client services',body:'- Prepared monthly reports and managed supplier invoices.'}]}}})).ok()).toBeTruthy();
  await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);await page.goto('/#Settings');
  const summary=page.locator('.account-security summary').filter({hasText:'Change password'}),panel=summary.locator('..');
  await expect(summary).toBeVisible();await summary.focus();await summary.press('Enter');await expect(panel).toHaveAttribute('open','');
  const input=panel.getByLabel('Current password',{exact:true});await input.fill('Unsaved synthetic input');
  const expanded=await summary.evaluate(element=>getComputedStyle(element,'::after').transform);
  await summary.focus();await summary.press('Space');await expect(input).toBeHidden();
  const collapsed=await summary.evaluate(element=>getComputedStyle(element,'::after').transform);expect(expanded).not.toBe(collapsed);
  await panel.screenshot({path:'../target/disclosure-settings-collapsed.png'});
  await summary.press('Enter');await expect(input).toHaveValue('Unsaved synthetic input');
  for(const width of [1440,768,375]){
   await page.setViewportSize({width,height:900});
   expect(await page.locator('summary').evaluateAll(elements=>elements.every(element=>getComputedStyle(element,'::marker').content==='""'&&getComputedStyle(element).listStyleType==='none'))).toBe(true);
   expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
   await panel.screenshot({path:`../target/disclosure-settings-${width}.png`});
  }
  await page.goto('/#Resumes');const skip=page.getByRole('button',{name:'Skip tour',exact:true});if(await skip.isVisible())await skip.click();
  const original=page.locator('.resume-library .document-row').filter({hasText:'Disclosure original'});
  if(!await original.isVisible())await page.getByRole('button',{name:'Resume library',exact:true}).click();
  await original.click();await page.getByRole('button',{name:'Edit details & design',exact:true}).click();
  const personal=page.locator('.builder-section').filter({has:page.locator('summary').filter({hasText:'Personal details'})}).first();
  await personal.locator('summary').focus();await personal.locator('summary').press('Space');await expect(personal.getByLabel('Full name',{exact:true})).toBeHidden();
  await personal.locator('summary').press('Enter');await expect(personal.getByLabel('Full name',{exact:true})).toHaveValue('Disclosure Review');
  const badge=page.locator('.builder-section summary > span').first();await expect(badge).toHaveText('Added');expect((await badge.boundingBox())!.height).toBeLessThanOrEqual(24);
  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  await page.locator('.builder-controls').screenshot({path:'../target/disclosure-builder-phone.png'});
  const menu=page.getByRole('navigation',{name:'Product navigation'}).locator('summary');await menu.focus();await menu.press('Enter');await expect(menu.locator('..')).toHaveAttribute('open','');await menu.press('Space');
  expect(await page.locator('.product-header').innerText()).not.toMatch(/[▶▸▾▼⌄]/u);expect(errors).toEqual([]);
 } finally {expect((await request.post(`${api}/account/delete`,{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).ok()).toBeTruthy();}
});
