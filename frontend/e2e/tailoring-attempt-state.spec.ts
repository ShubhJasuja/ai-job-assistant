import {test,expect} from './fixture-test';
import {randomUUID} from 'node:crypto';
import {resumeStep} from './resume-flow';
import {textPdf} from './pdf-fixture';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1',password='Tailoring-State-Fixture1';
for(const method of ['AI','LOCAL'] as const)test(`failed ${method} attempt cannot display an older PDF draft as its result`,async({page,request})=>{
 const registration=await request.post(`${api}/auth/register`,{data:{email:`tailoring-state-${randomUUID()}@example.test`,password,name:'Tailoring state fixture'}});expect(registration.ok()).toBeTruthy();const token=(await registration.json()).accessToken,headers={Authorization:`Bearer ${token}`};
 try{
  const imported=await request.post(`${api}/resumes/import`,{headers,multipart:{title:'State original',file:{name:'state.pdf',mimeType:'application/pdf',buffer:textPdf(['Example Candidate','Projects','- Created Java services utilizing Postgres.'])}}});expect(imported.ok()).toBeTruthy();const original=await imported.json();
  const description='Requirements: Develop Java services using PostgreSQL.';
  const generated=await request.post(`${api}/resume-studio/${original.id}/tailor`,{headers,data:{title:'Earlier saved draft',jobDescription:description,method:'LOCAL',consent:false}});expect(generated.ok()).toBeTruthy();const draft=(await generated.json()).draft;
  await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);
  await page.route('**/resume-studio/capabilities',route=>route.fulfill({json:{aiAvailable:true,pdfAvailable:true,provider:'Test provider',model:'fixture'}}));
  await page.goto('/#Resumes');await page.getByRole('button',{name:'Skip tour',exact:true}).click();
  await page.locator('.resume-library .document-row').filter({hasText:'Earlier saved draft'}).click();await resumeStep(page,2);await expect(page.getByLabel('Proposed version',{exact:true})).toHaveValue(draft.content);
  await resumeStep(page,1);if(await page.getByRole('radio',{name:method==='AI'?/^AI tailoring/:/^Local refinement/}).count())await page.getByRole('radio',{name:method==='AI'?/^AI tailoring/:/^Local refinement/}).check();else await page.getByLabel('Tailoring method',{exact:true}).selectOption(method);if(method==='AI')await page.getByRole('checkbox',{name:/I agree to send my complete resume text/}).check();
  const error=method==='AI'?'The AI provider is rate-limiting requests. No new draft was saved.':'No supported improvements were found. Your original is unchanged; no duplicate draft was saved.';
  await page.route(`**/resume-studio/${original.id}/tailor`,route=>route.fulfill({status:method==='AI'?429:422,json:{message:error}}));
  await page.getByRole('button',{name:'Create tailored draft',exact:true}).click();await expect(page.getByRole('alert').filter({hasText:error})).toBeVisible();
  await expect(page.getByRole('navigation',{name:'Resume workflow'})).toHaveAttribute('data-active-stage','1');await expect(page.getByLabel('Proposed version',{exact:true})).not.toBeVisible();
  const versions=await(await request.get(`${api}/workspace/items`,{headers})).json();expect(versions.filter((item:{kind:string})=>item.kind==='RESUME_VERSION')).toHaveLength(1);
  expect((await(await request.get(`${api}/resumes`,{headers})).json())[0].content).toBe(original.content);
  await page.screenshot({path:`../target/tailoring-failed-${method.toLowerCase()}.png`,fullPage:true});
 }finally{expect((await request.post(`${api}/account/delete`,{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).status()).toBe(204);}
});
