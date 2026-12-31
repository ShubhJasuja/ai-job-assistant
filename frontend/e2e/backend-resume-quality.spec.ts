import {test,expect} from './fixture-test';
import {randomUUID} from 'node:crypto';
import {writeFile} from 'node:fs/promises';
import {resumeStep} from './resume-flow';
import {textPdf} from './pdf-fixture';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1',password='Backend-PDF-Fixture-Password1';
const description='Backend developer\nRequirements\nDevelop RESTful APIs using Java, Spring Boot and PostgreSQL.\nRequired unit testing with JUnit.\nPreferred Docker and Kubernetes.';
for(const method of ['LOCAL','AI'] as const)test(`backend PDF ${method} tailoring persists real changes, improves job alignment and exports the reviewed version`,async({page,request})=>{
 test.skip(method==='AI'&&process.env.E2E_LIVE_AI!=='true','Explicit opt-in for a real configured provider call.');test.setTimeout(method==='AI'?150000:60000);
 const response=await request.post(`${api}/auth/register`,{data:{email:`backend-pdf-${randomUUID()}@example.test`,password,name:'Backend PDF fixture'}});expect(response.ok()).toBeTruthy();const token=(await response.json()).accessToken,headers={Authorization:`Bearer ${token}`};
 try{
  await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);await page.goto('/#Resumes');await page.getByRole('button',{name:'Skip tour',exact:true}).click();
  await page.getByLabel('Import original resume').setInputFiles({name:'Backend original.pdf',mimeType:'application/pdf',buffer:textPdf(['Example Candidate','Projects','- Built a frontend dashboard with ReactJS.','- Built REST APIs using SpringBoot and Postgres for 20 clients.','- Wrote unit tests with Java and JUnit.','Skills','Java, SpringBoot, Postgres, REST'])});
  await expect(page.getByText('Imported and saved as an original resume. Review the extracted text before tailoring.')).toBeVisible();const original=(await(await request.get(`${api}/resumes`,{headers})).json())[0].content;const displayedOriginal=original.replace(/\r\n?/g,'\n');await expect(page.getByLabel('Resume content',{exact:true})).toHaveValue(displayedOriginal);
  await resumeStep(page,1);await page.getByLabel('Job description',{exact:true}).fill(description);await page.getByRole('radio',{name:method==='AI'?/^AI tailoring/:/^Local refinement/}).check();
  if(method==='AI')await page.getByRole('checkbox',{name:/I agree to send my complete resume text/}).check();
  await page.getByRole('button',{name:'Create tailored draft',exact:true}).click();await expect(page.getByLabel('Proposed version',{exact:true})).toBeVisible({timeout:110000});await expect(page.getByLabel('Proposed version',{exact:true})).not.toHaveValue(displayedOriginal);
  const versions=await(await request.get(`${api}/workspace/items`,{headers})).json();const draft=versions.find((item:{kind:string})=>item.kind==='RESUME_VERSION');
  expect(draft.originalContent).toBe(original);expect(draft.content).toContain('20 clients');expect(draft.content).not.toContain('Docker');expect(draft.content).not.toContain('Kubernetes');expect(draft.content).toContain('Spring Boot');expect(draft.content).toContain('PostgreSQL');expect(draft.content).toContain('RESTful');
  expect(draft.analysis.improvement).toBeGreaterThan(0);expect(draft.analysis.unsupportedTerms).toEqual([]);expect(draft.analysis.missingTerms).toContain('kubernetes');
  expect((await(await request.get(`${api}/resumes`,{headers})).json())[0].content).toBe(original);
  await page.getByRole('button',{name:'I reviewed this version — approve',exact:true}).click();await expect(page.getByText('Version approved. Any later edit requires review again.',{exact:true})).toBeVisible();await resumeStep(page,3);const downloadEvent=page.waitForEvent('download');await page.getByRole('button',{name:'Download PDF',exact:true}).click();const download=await downloadEvent;expect(await download.failure()).toBeNull();
  await page.reload();await page.locator('.resume-library .document-row').filter({hasText:draft.title}).click();await resumeStep(page,2);await expect(page.getByLabel('Proposed version',{exact:true})).toHaveValue(draft.content);
  await page.screenshot({path:`../target/backend-pdf-${method.toLowerCase()}-review.png`,fullPage:true});
  await writeFile(`../target/backend-pdf-${method.toLowerCase()}-evidence.json`,JSON.stringify({method,originalScore:draft.analysis.originalScore,tailoredScore:draft.analysis.tailoredScore,improvement:draft.analysis.improvement,changes:draft.analysis.changes,missingTerms:draft.analysis.missingTerms},null,2));
 }finally{expect((await request.post(`${api}/account/delete`,{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).status()).toBe(204);}
});
