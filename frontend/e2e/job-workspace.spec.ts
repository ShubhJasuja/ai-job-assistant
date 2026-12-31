import {test,expect,Page,APIRequestContext} from './fixture-test';
import {randomUUID} from 'node:crypto';
import {adminHeaders} from './admin-fixture';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
const original='Candidate Example\nSUMMARY\nBackend developer with Java project experience.\nPROJECTS\n- Worked on a project where I used Java to build a service and test REST APIs.\nSKILLS\nJava, SQL, testing';
async function setup(page:Page,request:APIRequestContext,authenticated=true){
  const suffix=randomUUID(),email=`job-tools-${suffix}@example.test`,password='Workspace-Fixture-Password1';
  const registration=await request.post(`${api}/auth/register`,{data:{email,password,name:'Candidate Example'}});expect(registration.ok()).toBeTruthy();const token=(await registration.json()).accessToken,headers={Authorization:`Bearer ${token}`};
  expect((await request.post(`${api}/resumes`,{headers,data:{title:'My verified original',content:original}})).ok()).toBeTruthy();
  const response=await request.post(`${api}/jobs`,{headers:adminHeaders(),data:{title:`Backend developer ${suffix}`,company:'Workspace fixture',location:'Bengaluru, India',description:'Required Java and SQL experience. Build and test reliable REST APIs. Explain relevant projects and testing decisions.',applicationUrl:'https://example.com/careers/developer',skills:['Java','SQL']}});expect(response.ok()).toBeTruthy();const job=await response.json();
  if(authenticated)await page.addInitScript(t=>localStorage.setItem('jwt_token',t),token);
  await page.goto('/#Discover%20jobs');await page.getByRole('combobox',{name:'Search jobs by role, technology, or company'}).fill(suffix);await page.getByRole('button',{name:job.title,exact:true}).click();
  return {job,headers,email,password,cleanup:()=>request.delete(`${api}/jobs/${job.id}`,{headers:adminHeaders()})};
}

test('job workspace keeps real resume edits and role practice together without a preparation wizard',async({page,request})=>{
  const data=await setup(page,request);const errors:string[]=[];page.on('pageerror',e=>errors.push(e.message));
  try{
    const dialog=page.getByRole('dialog',{name:data.job.title});await expect(dialog.getByRole('button',{name:'Prepare application',exact:true})).toHaveCount(0);await expect(dialog.locator('.job-facts')).toContainText('Not provided');
    await dialog.getByRole('button',{name:'Tailor my resume',exact:false}).click();await expect(dialog.getByLabel('Job description',{exact:true})).toHaveValue(data.job.description);await expect(dialog.getByLabel('Live resume content preview')).toContainText('Candidate Example');
    await dialog.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^Local refinement/}).check();
    await dialog.getByRole('button',{name:'Create tailored draft'}).click();await expect(dialog.getByLabel('Proposed version')).toBeVisible();const savedText=await dialog.getByLabel('Proposed version').inputValue();expect(savedText).not.toBe(original);
    await dialog.getByLabel('Proposed version').fill(savedText+'\nAvailable to discuss these projects.');
    await dialog.getByRole('button',{name:'Practice',exact:true}).click();await dialog.getByRole('button',{name:'Build my answer →'}).click();await dialog.getByLabel('Your answer',{exact:true}).fill('I built a Java service, tested the API and explained the tradeoffs.');
    await dialog.getByRole('button',{name:'Resume',exact:true}).click();await expect(dialog.getByLabel('Proposed version')).toHaveValue(savedText+'\nAvailable to discuss these projects.');await expect(dialog.getByLabel('Live resume content preview')).toContainText('Available to discuss these projects.');
    page.once('dialog',d=>d.dismiss());await page.keyboard.press('Escape');await expect(dialog).toBeVisible();
    await dialog.getByRole('button',{name:'Save draft version'}).click();await expect(dialog.getByText('Draft saved. Review this version before approving.',{exact:false})).toBeVisible();
    await dialog.getByRole('button',{name:'I reviewed this version — approve'}).click();await expect(dialog.getByRole('heading',{name:'Export your reviewed resume'})).toBeVisible();await page.screenshot({path:'../target/job-workspace-resume-desktop.png'});
    await page.setViewportSize({width:390,height:844});await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);await page.screenshot({path:'../target/job-workspace-resume-mobile.png'});await page.setViewportSize({width:1280,height:720});
    await dialog.getByRole('button',{name:'Practice',exact:true}).click();await expect(dialog.getByLabel('Your answer',{exact:true})).toHaveValue('I built a Java service, tested the API and explained the tradeoffs.');await dialog.getByRole('button',{name:'Save answer',exact:true}).click();await expect(dialog.getByText('Answer saved to your practice library.',{exact:true})).toBeVisible();
    const items=await(await request.get(`${api}/workspace/items`,{headers:data.headers})).json();expect(items.find((i:{kind:string})=>i.kind==='INTERVIEW').jobId).toBe(data.job.id);expect(items.find((i:{kind:string})=>i.kind==='RESUME_VERSION').reviewed).toBe(true);
    expect(await(await request.get(`${api}/applications`,{headers:data.headers})).json()).toHaveLength(0);
    await dialog.getByRole('button',{name:'About the role'}).click();await page.screenshot({path:'../target/job-workspace-desktop.png'});for(const width of [390,320]){await page.setViewportSize({width,height:844});await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);await expect(dialog.getByRole('link',{name:'Apply on employer site ↗'})).toBeVisible();}await page.screenshot({path:'../target/job-workspace-mobile.png'});
    await dialog.getByRole('button',{name:'Close job details'}).click();await expect(dialog).toHaveCount(0);await page.getByRole('button',{name:data.job.title,exact:true}).click();await page.getByRole('button',{name:'Practice',exact:true}).click();await expect(page.getByRole('heading',{name:'Saved answers',exact:true})).toBeVisible();await page.locator('.interview-library .document-row').first().click();await expect(page.getByLabel('Your answer',{exact:true})).toHaveValue('I built a Java service, tested the API and explained the tradeoffs.');expect(errors).toEqual([]);
  }finally{await data.cleanup();}
});

test('signing in from a job tool returns to that job without creating an application',async({page,request})=>{
  await page.emulateMedia({reducedMotion:'reduce'});
  const data=await setup(page,request,false);
  try{await page.getByRole('button',{name:'Tailor my resume',exact:false}).click();await page.getByRole('button',{name:'Sign in to continue',exact:true}).click();await page.getByLabel('Email address',{exact:true}).fill(data.email);await page.getByLabel('Password',{exact:true}).fill(data.password);await page.locator('.auth-submit').click();await expect(page.getByRole('dialog',{name:data.job.title}).getByLabel('Job description',{exact:true})).toHaveValue(data.job.description);await expect(page).toHaveURL(/Discover/);expect(await(await request.get(`${api}/applications`,{headers:data.headers})).json()).toHaveLength(0);}finally{await data.cleanup();}
});
