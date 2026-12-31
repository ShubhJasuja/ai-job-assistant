import {test,expect} from './fixture-test';
import {randomUUID} from 'node:crypto';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';

test('saved searches edit and restore every discovery filter without losing unrelated selections',async({page,request})=>{
  const name=`Saved filters ${randomUUID()}`;const registration=await request.post(`${api}/auth/register`,{data:{email:`saved-filters-${randomUUID()}@example.test`,password:'Search-Fixture-Password1',name:'Search fixture'}});expect(registration.ok()).toBeTruthy();const token=(await registration.json()).accessToken,headers={Authorization:`Bearer ${token}`};
  const filters={keyword:name,location:'India',company:'Example employer',skill:'Accounting',remote:true,postedWithinDays:14,source:'ashby',arrangement:'HYBRID',employmentType:'FULL_TIME',experience:'ENTRY_LEVEL',capability:'EXTERNAL_APPLY',pay:'DISCLOSED',sort:'RELEVANCE'};
  const seed=await request.post(`${api}/workspace/items`,{headers,data:{kind:'SAVED_SEARCH',title:name,content:JSON.stringify(filters)}});expect(seed.ok()).toBeTruthy();const item=await seed.json();
  await page.addInitScript(value=>{if(!sessionStorage.getItem('saved-fixture')){localStorage.setItem('jwt_token',value);sessionStorage.setItem('saved-fixture','1');}},token);await page.goto('/#Saved%20searches');await page.getByRole('button',{name:`Edit ${name}`,exact:true}).click();
  await page.getByLabel('Role or keywords',{exact:true}).fill(`${name} revised`);await page.getByRole('button',{name:'Save search',exact:true}).click();await expect(page.getByText('Search saved. All selected filters are retained.',{exact:true})).toBeVisible();
  const stored=(await(await request.get(`${api}/workspace/items`,{headers})).json()).find((value:{id:number})=>value.id===item.id);expect(JSON.parse(stored.content)).toEqual({...filters,keyword:`${name} revised`});
  const next=page.waitForRequest(value=>value.url().includes('/discovery/page')&&value.url().includes('revised'));await page.getByRole('button',{name:'View matches →',exact:true}).click();const url=new URL((await next).url());for(const[key,value]of Object.entries({...filters,keyword:`${name} revised`}))expect(url.searchParams.get(key)).toBe(String(value));
  await page.getByRole('button',{name:/^Show filters/}).click();
  await expect(page.getByLabel('Posted within',{exact:true})).toHaveValue('14');
  const created=page.waitForResponse(response=>response.url().endsWith('/workspace/items')&&response.request().method()==='POST');await page.getByRole('button',{name:'Save search',exact:true}).click();expect((await created).status()).toBe(200);
  const all=await(await request.get(`${api}/workspace/items`,{headers})).json();expect(all.filter((value:{kind:string})=>value.kind==='SAVED_SEARCH')).toHaveLength(2);expect(JSON.parse(all.find((value:{id:number})=>value.id!==item.id).content)).toEqual({...filters,keyword:`${name} revised`,postedWithinDays:'14'});
});
