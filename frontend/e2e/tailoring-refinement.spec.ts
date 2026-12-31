import {test,expect} from './fixture-test';
import {randomUUID} from 'node:crypto';
import {resumeStep} from './resume-flow';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
const password='Tailoring-Fixture-Password1';

test('real local tailoring refines imported experience and identifies an unchanged result honestly',async({page,request})=>{
  const email=`refinement-${randomUUID()}@example.test`;
  const response=await request.post(`${api}/auth/register`,{data:{email,password,name:'Asha Rao'}});
  expect(response.ok()).toBeTruthy();const headers={Authorization:`Bearer ${(await response.json()).accessToken}`};
  const token=headers.Authorization.slice(7);
  try {
    await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);
    await page.goto('/#Resumes');await expect(page.getByRole('heading',{name:'Resume studio',exact:true})).toBeVisible();
    const skip=page.getByRole('button',{name:'Skip tour',exact:true});if(await skip.isVisible())await skip.click();
    const original='Asha Rao\nExperience\nI was responsible for developing Java services in order to support 20 clients.\n- Utilizing PostgreSQL for reports';
    await page.getByLabel('Import original resume').setInputFiles({name:'Evidence original.txt',mimeType:'text/plain',buffer:Buffer.from(original)});
    await expect(page.getByText('Imported and saved as an original resume. Review the extracted text before tailoring.')).toBeVisible();
    await resumeStep(page,1);await page.getByLabel('Job description',{exact:true}).fill('Required Java services and PostgreSQL reports. Support existing clients with reliable service development.');
    await page.getByRole('radio',{name:/^Local refinement/}).check();
    await page.getByRole('button',{name:'Create tailored draft',exact:true}).click();
    const proposed='Asha Rao\nExperience\nWas responsible for developing Java services to support 20 clients.\n- Using PostgreSQL for reports';
    await expect(page.getByLabel('Proposed version',{exact:true})).toHaveValue(proposed);
    await expect(page.getByLabel('Review individual changes')).toBeVisible();
    const versions:{content:string;originalContent:string;reviewed:boolean;title:string}[]=await (await request.get(`${api}/workspace/items`,{headers})).json();
    expect(versions[0].content).toBe(proposed);expect(versions[0].originalContent).toBe(original);expect(versions[0].reviewed).toBe(false);
    expect((await (await request.get(`${api}/resumes`,{headers})).json())[0].content).toBe(original);
    await page.reload();await page.locator('.resume-library .document-row').filter({hasText:versions[0].title}).click();
    await expect(page.getByLabel('Proposed version',{exact:true})).toHaveValue(proposed);
    await resumeStep(page,0);await page.getByLabel('Resume content',{exact:true}).fill('Asha Rao\n- Developed Java services');
    await page.getByRole('button',{name:'Save resume',exact:true}).click();await expect(page.getByText('Base resume saved.',{exact:true})).toBeVisible();
    await resumeStep(page,1);await page.getByLabel('Job description',{exact:true}).fill('Required Java services. Develop and maintain reliable Java services.');
    await page.getByRole('radio',{name:/^Local refinement/}).check();page.once('dialog',dialog=>dialog.accept());await page.getByRole('button',{name:'Create tailored draft',exact:true}).click();
    await expect(page.getByRole('alert')).toContainText('no duplicate draft was saved');
    const retained=await (await request.get(`${api}/workspace/items`,{headers})).json();expect(retained).toHaveLength(1);
  } finally {expect((await request.post(`${api}/account/delete`,{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).ok()).toBeTruthy();}
});

test('profile and interview controls use explicit choices and disclosures without native arrows',async({page,request})=>{
  const response=await request.post(`${api}/auth/register`,{data:{email:`controls-${randomUUID()}@example.test`,password,name:'Asha Rao'}});
  expect(response.ok()).toBeTruthy();const token=(await response.json()).accessToken,headers={Authorization:`Bearer ${token}`};
  try {
    expect((await request.post(`${api}/resumes`,{headers,data:{title:'Confirmed original',content:'Asha Rao\n- Developed Java services'}})).ok()).toBeTruthy();
    await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);await page.goto('/#Profile');
    const profile=page.getByLabel('Reusable application details',{exact:true});await expect(profile).toBeVisible();
    await expect(profile.locator('select,summary')).toHaveCount(0);
    const links=profile.getByRole('button',{name:'Location and profile links',exact:true});
    await links.click();await expect(links).toHaveAttribute('aria-expanded','true');
    await profile.getByLabel('Portfolio URL',{exact:true}).fill('https://example.com/portfolio');await links.click();await expect(profile.getByLabel('Portfolio URL',{exact:true})).toBeHidden();await links.click();
    await expect(profile.getByLabel('Portfolio URL',{exact:true})).toHaveValue('https://example.com/portfolio');
    let extractionRequests=0;page.on('request',request=>{if(request.url().endsWith('/resumes/import'))extractionRequests++;});
    await profile.getByLabel('Upload a resume',{exact:true}).setInputFiles({name:'Oversized.pdf',mimeType:'application/pdf',buffer:Buffer.alloc(1_000_001)});
    await expect(profile.getByRole('alert')).toContainText('Choose a non-empty resume file up to 1 MB');
    expect(extractionRequests).toBe(0);
    await profile.getByRole('radio',{name:/^Confirmed original/}).check();
    await profile.getByRole('checkbox',{name:/I reviewed these details/}).check();await profile.getByRole('button',{name:'Save application details',exact:true}).click();
    await expect(profile.getByText('Application details saved. You will still review each employer form before filling.',{exact:true})).toBeVisible();
    await page.reload();await expect(page.getByRole('radio',{name:/^Confirmed original/})).toBeChecked();
    for(const width of [375,768,1440]){
      await page.setViewportSize({width,height:900});
      await expect.poll(()=>page.locator('.choice-option').evaluateAll(options=>options.every(option=>option.scrollWidth<=option.clientWidth+1))).toBe(true);
    }
    await page.getByRole('navigation',{name:'Main navigation'}).getByRole('button',{name:'Interview prep',exact:true}).click();
    const practice=page.locator('.guided-interview');await expect(practice.locator('select,summary')).toHaveCount(0);
    await practice.getByRole('radio',{name:'Finance and operations',exact:true}).check();await page.getByRole('button',{name:'Start Practicing →'}).click();
    await expect(page.getByRole('heading',{name:'Walk through how you would reconcile two records that do not agree.',exact:true})).toBeVisible();
    for(const viewport of [{width:375,height:812},{width:844,height:390},{width:768,height:1024}]){
      await page.setViewportSize(viewport);await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
    }
  } finally {expect((await request.post(`${api}/account/delete`,{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).ok()).toBeTruthy();}
});
