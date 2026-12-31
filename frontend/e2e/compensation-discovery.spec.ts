import {test,expect} from './fixture-test';

test('compensation controls forward server filters, survive collapse and reset on mobile',async({page})=>{
  const errors:string[]=[];page.on('pageerror',e=>errors.push(e.message));
  const seen:string[]=[];
  await page.route('**/api/v1/jobs/search*',route=>{
    const pay=new URL(route.request().url()).searchParams.get('pay')||'';seen.push(pay);
    return route.fulfill({json:{items:[{id:991,title:pay==='INTERNSHIP_WITH_PAY'?'Design Intern':'Software Engineer',company:'Compensation UI fixture',source:'greenhouse',location:'Bengaluru, India',description:'Fixture only.',employmentType:pay==='INTERNSHIP_WITH_PAY'?'INTERNSHIP':'FULL_TIME',salaryDisplay:pay?'INR 15,000/month':null,compensationCheckedAt:pay?null:new Date().toISOString()}],totalElements:1,hasNext:false}});
  });
  await page.goto('/#Discover%20jobs');await expect(page.locator('.job-card')).toContainText('Pay not disclosed');
  const shortcut=page.getByRole('button',{name:'Salary disclosed',exact:true});await shortcut.click();
  await expect(shortcut).toHaveAttribute('aria-pressed','true');await expect(page.locator('.job-card')).toContainText('15,000/month');
  await page.getByRole('button',{name:/Show filters/}).click();await page.getByLabel('Compensation',{exact:true}).selectOption('INTERNSHIP_WITH_PAY');
  await expect(page.locator('.job-card')).toContainText('Design Intern');
  await page.getByRole('button',{name:/Hide filters/}).click();await expect(page.getByRole('region',{name:'Active search filters'})).toContainText('Internship pay disclosed');
  await page.setViewportSize({width:390,height:844});await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  await page.screenshot({path:'../target/compensation-filters-mobile.png'});
  await page.getByRole('button',{name:'Reset filters',exact:true}).click();await expect(page.locator('.job-card')).toContainText('Pay not disclosed');
  expect(seen).toContain('DISCLOSED');expect(seen).toContain('INTERNSHIP_WITH_PAY');expect(seen.at(-1)).toBe('');expect(errors).toEqual([]);
});

test('real public and personalized compensation pagination agrees and rejects invalid values',async({request})=>{
  const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
  const identity=crypto.randomUUID();
  const registration=await request.post(`${api}/auth/register`,{data:{name:'Compensation test',email:`pay-${identity}@example.test`,password:`Fixture-${identity}-A1`}});
  expect(registration.ok()).toBeTruthy();const auth=await registration.json();const headers={Authorization:`Bearer ${auth.accessToken}`};
  for(const pay of ['DISCLOSED','INTERNSHIP_WITH_PAY']){
    const params={pay,location:'India',limit:1};
    const publicResponse=await request.get(`${api}/jobs/search`,{params});const privateResponse=await request.get(`${api}/discovery/page`,{params,headers});
    expect(publicResponse.ok()).toBeTruthy();expect(privateResponse.ok()).toBeTruthy();
    const publicPage=await publicResponse.json();const privatePage=await privateResponse.json();expect(privatePage.totalElements).toBe(publicPage.totalElements);
    for(const row of publicPage.items){expect(row.salaryDisplay?.trim()).toBeTruthy();if(pay==='INTERNSHIP_WITH_PAY')expect(row.employmentType).toMatch(/^intern(ship)?$/i);}
    if(publicPage.hasNext){const next=await(await request.get(`${api}/jobs/search`,{params:{...params,offset:1}})).json();expect(next.items[0].id).not.toBe(publicPage.items[0].id);}
  }
  expect((await request.get(`${api}/jobs/search`,{params:{pay:'GUESSED'}})).status()).toBe(400);
  expect((await request.get(`${api}/discovery/page`,{params:{pay:'GUESSED'},headers})).status()).toBe(400);
  expect((await request.get(`${api}/job-sources/compensation`,{headers})).status()).toBe(403);
});
