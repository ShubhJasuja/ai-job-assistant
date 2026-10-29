import {test,expect} from '@playwright/test';
import {adminHeaders} from './admin-fixture';

test('background catalog status survives reload and stays usable on mobile',async({page})=>{
  await page.addInitScript(token=>localStorage.setItem('jwt_token',token),adminHeaders().Authorization.slice(7));
  let started=false,complete=false;
  const state=()=>({requestId:'owned-refresh-fixture',state:!started?'IDLE':complete?'SUCCEEDED':'RUNNING',summary:complete?{fetched:200,added:20,updated:5,skipped:0,sources:[{source:'greenhouse',successful:true}]}:null});
  await page.route('**/api/v1/job-sources/refresh/start',route=>{started=true;return route.fulfill({status:202,json:state()});});
  await page.route('**/api/v1/job-sources/refresh/status',route=>route.fulfill({json:state()}));
  await page.route('**/api/v1/job-sources/ingestion',route=>route.fulfill({json:started?[{source:'greenhouse',state:complete?'UP':'RUNNING',fetched:200,added:20,updated:5,skipped:0,elapsed_ms:complete?4000:null,last_finished_at:complete?'2026-10-29T12:00:00Z':null}]:[]}));
  await page.goto('/#Discover%20jobs');await expect(page.locator('.job-card').first()).toBeVisible();
  await page.getByRole('button',{name:'↻ Refresh jobs',exact:true}).click();await expect(page.getByRole('button',{name:'Refreshing…',exact:true})).toBeDisabled();
  await page.reload();await expect(page.locator('.job-card').first()).toBeVisible();await page.locator('.source-status > summary').click();
  const progress=page.getByRole('region',{name:'Background catalog collection'});await expect(progress).toContainText('Refresh running in the background.');await expect(progress).toContainText('200 checked');
  complete=true;await expect(progress).toContainText('The last requested refresh finished.');await expect(progress).toContainText('Last duration: 4.0 seconds');
  await page.setViewportSize({width:390,height:844});await progress.scrollIntoViewIfNeeded();expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);await page.screenshot({path:'../target/background-collection-mobile.png',fullPage:false});
});
