import {test,expect,Page} from '@playwright/test';
import {randomUUID} from 'node:crypto';
import {resumeStep} from './resume-flow';
const api='http://127.0.0.1:8080/api/v1';
async function account(page:Page){
  const response=await page.request.post(`${api}/auth/register`,{data:{name:'Session fixture',email:`session-${randomUUID()}@example.test`,password:'Session-Fixture-Password1'}});
  expect(response.ok()).toBeTruthy();const token=(await response.json()).accessToken as string;
  await page.addInitScript(t=>localStorage.setItem('jwt_token',t),token);return token;
}
async function editor(page:Page){
  await page.goto('/#Resumes');await expect(page.getByRole('heading',{name:'Resume studio',exact:true})).toBeVisible();
  await page.getByRole('button',{name:'Skip tour',exact:true}).click();
}
test('parallel expired requests share a cookie renewal without dropping the editor',async({page})=>{
  const token=await account(page);let failed=0,renewals=0;let release!:()=>void;const ready=new Promise<void>(r=>{release=r;});
  for(const path of ['workspace/profile','resumes']){
    let first=true;await page.route(`**/api/v1/${path}`,async route=>{
      if(first&&route.request().method()==='GET'){first=false;failed++;if(failed===2)release();return route.fulfill({status:401,json:{message:'Fixture access expiry'}});}return route.continue();
    });
  }
  await page.route('**/api/v1/auth/refresh',async route=>{renewals++;await ready;return route.continue();});
  await editor(page);await expect.poll(()=>page.evaluate(()=>localStorage.getItem('jwt_token'))).not.toBe(token);
  expect(renewals).toBe(1);expect(failed).toBe(2);await expect(page.getByRole('dialog',{name:'Welcome back',exact:true})).toHaveCount(0);
  const cookies=await page.context().cookies();const cookie=cookies.find(c=>c.name==='pathwise_refresh');expect(cookie?.httpOnly).toBe(true);expect(cookie?.sameSite).toBe('Strict');expect(await page.evaluate(()=>localStorage.getItem('refresh_token'))).toBeNull();
});

test('temporary renewal failure preserves unsaved resume edits and retry saves the exact content',async({page})=>{
  await account(page);await editor(page);
  await page.getByLabel('Import original resume').setInputFiles({name:'session-original.txt',mimeType:'text/plain',buffer:Buffer.from('Asha Rao\nOperations coordinator\n- Prepared monthly reports')});
  await expect(page.getByText('Imported and saved as an original resume. Review the extracted text before tailoring.')).toBeVisible();await resumeStep(page,0);
  const content='Asha Rao\nOperations coordinator\n- Prepared monthly reports\n- Reviewed supplier invoices';await page.getByLabel('Resume content',{exact:true}).fill(content);
  let renewed=false,renewals=0;
  await page.route(/\/api\/v1\/resumes\/\d+$/,route=>route.request().method()==='PUT'&&!renewed?route.fulfill({status:401,json:{message:'Fixture access expiry'}}):route.continue());
  await page.route('**/api/v1/auth/refresh',route=>{renewals++;if(renewals===1)return route.fulfill({status:503,json:{message:'Temporary session renewal issue. Please retry.'}});renewed=true;return route.continue();});
  await page.getByRole('button',{name:'Save resume',exact:true}).click();await expect(page.getByText('Temporary session renewal issue. Please retry.')).toBeVisible();
  await expect(page.getByLabel('Resume content',{exact:true})).toHaveValue(content);expect(await page.evaluate(()=>!!localStorage.getItem('jwt_token'))).toBe(true);
  await page.getByRole('button',{name:'Save resume',exact:true}).click();await expect(page.getByText('Base resume saved.')).toBeVisible();
  await expect(page.getByLabel('Resume content',{exact:true})).toHaveValue(content);expect(renewals).toBe(2);
  const token=await page.evaluate(()=>localStorage.getItem('jwt_token'));const originals=await(await page.request.get(`${api}/resumes`,{headers:{Authorization:`Bearer ${token}`}})).json();expect(originals[0].content).toBe(content);
});

test('signing out revokes an already issued access token on the server',async({page})=>{
  const token=await account(page);await page.goto('/#Settings');await expect(page.getByRole('heading',{name:'Settings',exact:true})).toBeVisible();
  await page.getByRole('button',{name:'Sign out',exact:true}).click();await expect(page.getByRole('button',{name:'Sign in ↗',exact:true})).toBeVisible();
  expect((await page.request.get(`${api}/profile`,{headers:{Authorization:`Bearer ${token}`}})).status()).toBe(401);
  expect((await page.context().cookies()).some(c=>c.name==='pathwise_refresh')).toBe(false);
});
