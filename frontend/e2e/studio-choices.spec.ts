import {test,expect} from './fixture-test';
import {randomUUID} from 'node:crypto';

test('inline choices support keyboard navigation and persist actual profile preferences',async({page,request})=>{
  const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1',password='Choice-Fixture-Password1';
  const response=await request.post(`${api}/auth/register`,{data:{email:`choice-${randomUUID()}@example.test`,password,name:'Choice fixture'}});expect(response.ok()).toBeTruthy();
  const token=(await response.json()).accessToken;const headers={Authorization:`Bearer ${token}`};
  await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);
  try{
    await page.goto('/#Profile');
    await page.getByLabel('Professional headline',{exact:true}).fill('Backend developer');
    const preference=page.getByRole('group',{name:'Work preference',exact:true});
    await preference.getByRole('radio',{name:'Remote or hybrid',exact:true}).check();
    await page.getByRole('button',{name:'Save profile',exact:true}).click();
    await expect(page.getByText('Profile saved. Your next discovery results use these preferences.',{exact:true})).toBeVisible();
    expect((await(await request.get(`${api}/workspace/profile`,{headers})).json()).remotePreference).toBe(true);
    await page.reload();await expect(preference.getByRole('radio',{name:'Remote or hybrid',exact:true})).toBeChecked();
    await page.goto('/#Discover%20jobs');
    const order=page.getByRole('group',{name:'Sort results',exact:true});
    await order.getByRole('radio',{name:'Newest first',exact:true}).focus();
    const sorted=page.waitForRequest(value=>value.url().includes('/discovery/page')&&value.url().includes('sort=RELEVANCE'));
    await page.keyboard.press('ArrowRight');await sorted;
    await expect(order.getByRole('radio',{name:'Relevance',exact:true})).toBeChecked();
    for(const viewport of [{width:375,height:812},{width:844,height:390},{width:768,height:1024}]){
      await page.setViewportSize(viewport);expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
    }
    await page.getByRole('button',{name:/^Show filters/}).click();await expect(page.getByLabel('Posted within',{exact:true})).toBeVisible();
  }finally{
    const removed=await request.post(`${api}/account/delete`,{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}});expect(removed.ok()).toBeTruthy();
  }
});
