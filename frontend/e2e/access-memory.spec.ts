import {test,expect,Page} from './fixture-test';
import {randomUUID} from 'node:crypto';
import {resumeStep} from './resume-flow';
const root=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
async function cookieAccount(page:Page){
  const email=`memory-${randomUUID()}@example.test`,password='Memory-Fixture-Password1';
  const response=await page.request.post(`${root}/auth/register`,{data:{email,password,name:'Memory fixture'}});expect(response.ok()).toBeTruthy();
  const token=(await response.json()).accessToken as string;const id=String(JSON.parse(Buffer.from(token.split('.')[1],'base64url').toString()).userId);
  await page.addInitScript(owner=>localStorage.setItem('pathwise_session_owner',owner),id);return {token,email,password};
}
test('cookie bootstrap and reload never persist access or refresh credentials',async({page})=>{
  const owner=await cookieAccount(page);let latest='';page.on('request',r=>{const value=r.headers().authorization;if(value?.startsWith('Bearer '))latest=value.slice(7);});
  await page.goto('/#Settings');await expect(page.getByRole('heading',{name:'Settings',exact:true})).toBeVisible();await expect.poll(()=>!!latest&&latest!==owner.token).toBe(true);const first=latest;
  expect(await page.evaluate(()=>[localStorage.getItem('jwt_token'),localStorage.getItem('refresh_token'),sessionStorage.getItem('jwt_token'),sessionStorage.getItem('refresh_token')])).toEqual([null,null,null,null]);
  await page.reload();await expect(page.getByRole('heading',{name:'Settings',exact:true})).toBeVisible();await expect.poll(()=>latest!==first).toBe(true);
  const cookies=await page.context().cookies();expect(cookies.find(c=>c.name==='pathwise_refresh')?.httpOnly).toBe(true);
});
test('another tab can rotate the shared cookie without dropping edits and logout hides private content',async({page,context})=>{
  await cookieAccount(page);await page.goto('/#Resumes');await page.getByRole('button',{name:'Skip tour',exact:true}).click();
  await page.getByLabel('Import original resume').setInputFiles({name:'memory.txt',mimeType:'text/plain',buffer:Buffer.from('Memory fixture\n- Prepared supplier reports')});
  await expect(page.getByText('Imported and saved as an original resume. Review the extracted text before tailoring.')).toBeVisible();
  await resumeStep(page,0);
  const content='Memory fixture\n- Prepared supplier reports\n- Reconciled monthly invoices';await page.getByLabel('Resume content',{exact:true}).fill(content);
  const second=await context.newPage();await second.goto('/#Settings');await expect(second.getByRole('heading',{name:'Settings',exact:true})).toBeVisible();
  await expect(page.getByLabel('Resume content',{exact:true})).toHaveValue(content);
  await second.getByRole('button',{name:'Sign out',exact:true}).click();await expect(second.getByRole('button',{name:'Sign in ↗',exact:true})).toBeVisible();
  await expect(page.getByLabel('Resume content',{exact:true})).toHaveCount(0);await second.close();
});
test('temporary bootstrap failure has an explicit retry without discarding the session cookie',async({page})=>{
  await cookieAccount(page);let attempts=0;
  await page.route('**/api/v1/auth/refresh',route=>++attempts===1?route.fulfill({status:503,json:{message:'Owned temporary outage'}}):route.continue());
  await page.goto('/#Settings');await expect(page.getByText('Your session could not be restored. Retry, or continue without signing in.')).toBeVisible();
  expect((await page.context().cookies()).some(cookie=>cookie.name==='pathwise_refresh')).toBe(true);
  await page.getByRole('button',{name:'Retry',exact:true}).click();await expect(page.getByRole('heading',{name:'Settings',exact:true})).toBeVisible();expect(attempts).toBe(2);
});
