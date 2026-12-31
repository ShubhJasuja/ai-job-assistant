import {test,expect,Page} from './fixture-test';
import {randomUUID} from 'node:crypto';
import {adminHeaders} from './admin-fixture';
const root=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
async function account(page:Page){
  const email=`application-profile-${randomUUID()}@example.test`;
  const response=await page.request.post(`${root}/auth/register`,{data:{email,password:'Profile-Fixture-Password1',name:'Asha Rao',preferredRole:'Operations coordinator',location:'India'}});expect(response.ok()).toBeTruthy();
  const token=(await response.json()).accessToken;
  await page.addInitScript(value=>{if(!sessionStorage.getItem('profile-fixture-seeded')){localStorage.setItem('jwt_token',value);sessionStorage.setItem('profile-fixture-seeded','1');}},token);
  await page.goto('/#Profile');await expect(page.getByRole('heading',{name:'Application details',exact:true})).toBeVisible();return {Authorization:`Bearer ${token}`};
}
const confirmation=(page:Page)=>page.getByRole('checkbox',{name:'I reviewed these details and the selected resume. Use the selected skills to personalize my matches.',exact:true});
async function saved(page:Page){await expect(page.getByText('Application details saved. You will still review each employer form before filling.',{exact:true})).toBeVisible();}
test('one profile imports an original, persists reviewed contact details and pauses changed resume evidence',async({page,request})=>{
  const headers=await account(page);
  await page.getByLabel('Phone number',{exact:true}).fill('+91 9000000000');await page.getByLabel('First / given name',{exact:true}).fill('Asha');await page.getByLabel('Last / family name',{exact:true}).fill('Rao');await page.getByLabel('Phone country',{exact:true}).fill('India');
  await page.getByLabel('Upload a resume',{exact:true}).setInputFiles({name:'Finance original.txt',mimeType:'text/plain',buffer:Buffer.from('Asha Rao\nOperations coordinator\n- Prepared accounting reports in Excel.\n- Managed payroll records.')});
  await expect(page.getByText('Original resume saved. Inspect its content and choose which skills to use before confirming.',{exact:true})).toBeVisible();
  for(const skill of ['Accounting','Excel','Payroll'])await page.getByRole('checkbox',{name:skill,exact:true}).check();
  await confirmation(page).check();await page.getByRole('button',{name:'Save application details',exact:true}).click();await saved(page);
  const profile=await (await request.get(`${root}/application-profile`,{headers})).json();expect(profile.resumeStatus).toBe('READY');expect(profile.skills).toEqual(expect.arrayContaining(['Accounting','Excel','Payroll']));
  const ranked=await request.get(`${root}/discovery/page?sort=RELEVANCE&limit=1`,{headers});expect(ranked.ok()).toBeTruthy();expect((await ranked.json()).items).toHaveLength(1);
  const originals=await (await request.get(`${root}/resumes`,{headers})).json();expect(originals).toHaveLength(1);expect(originals[0].content).toContain('Prepared accounting reports in Excel');
  await page.reload();await expect(page.getByLabel('Phone number',{exact:true})).toHaveValue('+91 9000000000');await expect(page.getByRole('checkbox',{name:'Accounting',exact:true})).toBeChecked();
  expect((await request.put(`${root}/resumes/${originals[0].id}`,{headers,data:{title:originals[0].title,content:'Asha Rao\n- Used Python for monthly reporting.',revision:originals[0].revision}})).ok()).toBeTruthy();
  await page.reload();await expect(page.getByText(/Your default resume content changed/)).toBeVisible();await page.getByRole('checkbox',{name:'Python',exact:true}).check();await confirmation(page).check();await page.getByRole('button',{name:'Save application details',exact:true}).click();await saved(page);
  const updated=await (await request.get(`${root}/application-profile`,{headers})).json();expect(updated.resumeStatus).toBe('READY');expect(updated.skills).toEqual(['Python']);
  await page.getByLabel('Phone number',{exact:true}).fill('+91 9111111111');page.once('dialog',dialog=>void dialog.dismiss());await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button',{name:'Discover jobs',exact:true}).click();await expect(page.getByLabel('Phone number',{exact:true})).toHaveValue('+91 9111111111');
  await page.screenshot({path:'../target/application-profile-desktop.png',fullPage:true});await page.setViewportSize({width:390,height:844});await page.screenshot({path:'../target/application-profile-mobile.png',fullPage:true});expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBeTruthy();
});
test('failed profile saves preserve fields and stale writes require an explicit reload',async({page,request})=>{
  const headers=await account(page);let attempts=0;
  await page.route('**/api/v1/application-profile',route=>route.request().method()==='PUT'&&attempts++===0?route.fulfill({status:503,json:{message:'Owned temporary profile outage'}}):route.continue());
  await page.getByLabel('Phone number',{exact:true}).fill('+91 9000000000');await confirmation(page).check();await page.getByRole('button',{name:'Save application details',exact:true}).click();await expect(page.getByRole('alert')).toContainText('Owned temporary profile outage');await expect(page.getByLabel('Phone number',{exact:true})).toHaveValue('+91 9000000000');
  await page.getByRole('button',{name:'Save application details',exact:true}).click();await saved(page);
  const current=await (await request.get(`${root}/application-profile`,{headers})).json();expect((await request.put(`${root}/application-profile`,{headers,data:{name:current.name,email:current.email,phone:'+91 9888888888',details:{},skills:[],revision:current.revision,confirmed:true}})).ok()).toBeTruthy();
  await page.getByLabel('Phone number',{exact:true}).fill('+91 9222222222');await confirmation(page).check();await page.getByRole('button',{name:'Save application details',exact:true}).click();await expect(page.getByRole('alert')).toContainText('changed in another session');await expect(page.getByLabel('Phone number',{exact:true})).toHaveValue('+91 9222222222');
  page.once('dialog',dialog=>void dialog.accept());await page.getByRole('button',{name:'Reload saved details',exact:true}).click();await expect(page.getByLabel('Phone number',{exact:true})).toHaveValue('+91 9888888888');await expect(confirmation(page)).not.toBeChecked();
});

test('first-session guidance leads to reusable details and a job tool chooses the confirmed default',async({page,request})=>{
  const headers=await account(page);
  const originals=[];
  for(const title of ['Earlier original','Confirmed default']){const response=await request.post(`${root}/resumes`,{headers,data:{title,content:'Asha Rao\n- Prepared accounting reports in Excel.'}});expect(response.ok()).toBeTruthy();originals.push(await response.json());}
  const resume=originals[1];
  expect((await request.put(`${root}/application-profile`,{headers,data:{name:'Asha Rao',email:'reviewed@example.test',phone:'+91 9000000000',details:{given_name:'Asha',family_name:'Rao'},defaultResumeId:resume.id,defaultResumeRevision:resume.revision,skills:['Accounting','Excel'],confirmed:true}})).ok()).toBeTruthy();
  await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button',{name:'Home',exact:true}).click();await expect(page.getByRole('heading',{name:'Your application essentials',exact:true})).toBeVisible();await expect(page.getByText(/Default resume: Confirmed default/)).toBeVisible();
  const suffix=randomUUID();const response=await request.post(`${root}/jobs`,{headers:adminHeaders(),data:{title:`Accounting ${suffix}`,company:'Profile reuse fixture',location:'India',description:'Accounting and Excel reporting.',applicationUrl:'https://example.com/careers/accounting',skills:['Accounting','Excel']}});expect(response.ok()).toBeTruthy();const job=await response.json();
  try{
    await page.goto('/#Discover%20jobs');await page.getByRole('combobox',{name:'Search jobs by role, technology, or company'}).fill(suffix);await page.getByRole('button',{name:job.title,exact:true}).click();await page.getByRole('button',{name:'Tailor my resume',exact:false}).click();await expect(page.getByLabel('Choose original resume',{exact:true})).toHaveValue(String(resume.id));
    expect(await(await request.get(`${root}/applications`,{headers})).json()).toHaveLength(0);
  }finally{await request.delete(`${root}/jobs/${job.id}`,{headers:adminHeaders()});}
});
