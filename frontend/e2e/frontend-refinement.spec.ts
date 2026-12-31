import {test,expect,Page,APIRequestContext} from './fixture-test';
import {randomUUID} from 'node:crypto';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1',password='Refinement-Fixture-Password1';
async function account(page:Page,request:APIRequestContext){
 const response=await request.post(`${api}/auth/register`,{data:{email:`refinement-${randomUUID()}@example.test`,password,name:'Refinement Review'}});expect(response.ok()).toBeTruthy();const token=(await response.json()).accessToken;
 await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);return {Authorization:`Bearer ${token}`};
}
async function remove(request:APIRequestContext,headers:Record<string,string>){expect((await request.post(`${api}/account/delete`,{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).ok()).toBeTruthy();}

test('empty and populated shortlists and trackers expose the controls appropriate to their real data',async({page,request})=>{
 const headers=await account(page,request);await page.setViewportSize({width:1440,height:900});
 try{
  await page.goto('/#Saved%20jobs');await expect(page.getByRole('heading',{name:'Your shortlist is empty',exact:true})).toBeVisible();
  await expect(page.locator('.discovery-controls')).toBeHidden();await expect(page.getByRole('button',{name:'Save search',exact:true})).toHaveCount(0);await expect(page.locator('.source-status')).toHaveCount(0);
  await page.getByRole('button',{name:'Discover jobs',exact:true}).last().click();
  const card=page.locator('.job-card').first();await card.getByRole('button',{name:'Save role',exact:true}).click();await expect(card.getByRole('button',{name:'Remove saved role',exact:true})).toHaveAttribute('aria-pressed','true');
  const savedResponse=await request.get(`${api}/discovery/page?state=SAVED&limit=1`,{headers});expect(savedResponse.ok()).toBeTruthy();const saved=(await savedResponse.json()).items[0];expect(saved).toBeTruthy();
  await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button',{name:/^Saved jobs/}).click();await expect(page.locator('.discovery-controls')).toBeVisible();
  await page.getByRole('combobox',{name:'Search jobs by role, technology, or company'}).fill(`no-result-${randomUUID()}`);await expect(page.getByRole('heading',{name:'No saved roles match',exact:true})).toBeVisible();await expect(page.locator('.discovery-controls')).toBeVisible();
  await page.getByRole('combobox',{name:'Search jobs by role, technology, or company'}).fill('');await expect(page.getByRole('button',{name:saved.title,exact:true})).toBeVisible();
  await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button',{name:'Applications',exact:true}).click();await expect(page.getByRole('heading',{name:'Your next opportunity starts here',exact:true})).toBeVisible();await expect(page.locator('.tracker-controls')).toHaveCount(0);await expect(page.locator('.tracker-summary')).toHaveCount(0);
  expect((await request.post(`${api}/applications?jobId=${saved.id}`,{headers})).ok()).toBeTruthy();await page.reload();await expect(page.locator('.tracker-controls')).toBeVisible();
  const views=page.getByRole('group',{name:'Application view',exact:true});await expect(views.getByRole('button',{name:'List',exact:true})).toHaveAttribute('aria-pressed','true');await views.getByRole('button',{name:'Board',exact:true}).click();await expect(page.getByLabel('Application board',{exact:true})).toContainText(saved.title);await views.getByRole('button',{name:'List',exact:true}).click();await expect(page.locator('.tracker-row')).toContainText(saved.title);
  for(const width of [1440,768,375,320]){await page.setViewportSize({width,height:900});expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);expect((await page.locator('.workspace-heading').boundingBox())!.height).toBeLessThan(112);}
  await page.screenshot({path:'../target/refinement-tracker-phone.png'});
 }finally{await remove(request,headers);}
});

test('privacy is an explicit switch and account actions retain their security steps',async({page,request})=>{
 const headers=await account(page,request);
 try{
  await page.goto('/#Settings');const panel=page.getByRole('region',{name:'Feedback and optional usage',exact:true});const toggle=panel.getByRole('switch',{name:'Allow these limited usage events',exact:true});await expect(toggle).toBeVisible();await expect(toggle).not.toBeChecked();expect(await toggle.evaluate(element=>element.closest('details')===null)).toBe(true);
  await expect(panel.getByText(/No resume text, job descriptions, URLs, credentials/)).toBeVisible();
  const exportPanel=page.locator('.account-export');await exportPanel.getByText('Download an encrypted copy',{exact:true}).click();await expect(exportPanel.getByLabel('Export passphrase',{exact:true})).toBeVisible();await expect(exportPanel.getByRole('button',{name:'Encrypt and download my data',exact:true})).toBeDisabled();
  let deletions=0;page.on('request',request=>{if(request.url().endsWith('/account/delete'))deletions++;});const danger=page.locator('.account-danger');await danger.getByText('Delete my account',{exact:true}).click();await expect(danger.getByRole('button',{name:'Permanently delete account',exact:true})).toBeDisabled();await danger.getByLabel('Type DELETE MY ACCOUNT',{exact:true}).fill('DELETE');await expect(danger.getByRole('button',{name:'Permanently delete account',exact:true})).toBeDisabled();expect(deletions).toBe(0);
  await panel.getByText('Share feedback',{exact:true}).click();await panel.getByRole('radio',{name:'Issue',exact:true}).check();await panel.getByLabel('Your feedback',{exact:true}).fill('Synthetic interface review: controls remain clear.');await panel.getByRole('button',{name:'Save feedback',exact:true}).click();await expect(panel.getByRole('status')).toContainText('Feedback saved privately');
  const stored=await(await request.get(`${api}/product-insights`,{headers})).json();expect(stored.feedback[0].category).toBe('BUG');expect(stored.enabled).toBe(false);
  for(const viewport of [{width:375,height:812},{width:844,height:390},{width:768,height:1024}]){
   await page.setViewportSize(viewport);expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
   const track=panel.locator('.switch-track'),label=panel.locator('.preference-toggle > span').last();
   const trackBox=(await track.boundingBox())!,labelBox=(await label.boundingBox())!;
   expect(trackBox.width).toBe(40);expect(trackBox.height).toBe(24);expect(labelBox.x).toBeGreaterThan(trackBox.x+trackBox.width);expect(Math.abs(labelBox.y+labelBox.height/2-trackBox.y-trackBox.height/2)).toBeLessThan(2);
  }
  await page.setViewportSize({width:375,height:812});await panel.locator('.usage-preference').screenshot({path:'../target/refinement-usage-phone.png'});
 }finally{await remove(request,headers);}
});
