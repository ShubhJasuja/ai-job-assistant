import {test,expect} from './fixture-test';
import {randomUUID,createHash} from 'node:crypto';
import {readFile,writeFile} from 'node:fs/promises';
import {textPdf} from './pdf-fixture';
import {resumeStep} from './resume-flow';
const api=(process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1',password='Original-PDF-Browser1';

test('one-page PDF retains exact bytes for original download and autofill; tailored PDF remains complete and compact',async({page,request})=>{
 test.setTimeout(90000);const registration=await request.post(api+'/auth/register',{data:{email:`pdf-layout-${randomUUID()}@example.test`,password,name:'Candidate Example'}});expect(registration.ok()).toBeTruthy();const token=(await registration.json()).accessToken,headers={Authorization:`Bearer ${token}`};
 const pdf=textPdf(['Candidate Example','Projects',...Array.from({length:60},(_,index)=>`- Built Java reporting tools for team ${index+1}.`)],{fontSize:9,lineHeight:10});
 try{
  await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);await page.goto('/#Resumes');await page.getByRole('button',{name:'Skip tour',exact:true}).click();
  await page.getByLabel('Import original resume',{exact:true}).setInputFiles({name:'Original.pdf',mimeType:'application/pdf',buffer:pdf});await expect(page.getByText('Original PDF retained · 1 page',{exact:false})).toBeVisible();
  const original=(await(await request.get(api+'/resumes',{headers})).json())[0];expect(original.originalPdfAvailable).toBe(true);expect(original.originalPdfPages).toBe(1);
  const originalDownload=page.waitForEvent('download');await page.getByRole('button',{name:'Download original PDF',exact:true}).click();const download=await originalDownload;expect(await download.failure()).toBeNull();expect(await readFile((await download.path())!)).toEqual(pdf);
  const profile=await request.put(api+'/application-profile',{headers,data:{name:'Candidate Example',email:'candidate@example.test',phone:'9000000000',details:{given_name:'Candidate',family_name:'Example'},skills:['Java'],defaultResumeId:original.id,defaultResumeRevision:original.revision,confirmed:true}});expect(profile.ok()).toBeTruthy();const identity=await profile.json();
  const prepared=await request.post(api+'/browser-autofill/package',{headers,data:{destination:'https://job-boards.greenhouse.io/owned-fixture/jobs/123',profileRevision:identity.revision,resumeRevision:original.revision,approved:true}});expect(prepared.ok()).toBeTruthy();const packet=await prepared.json();expect(Buffer.from(packet.resume.base64,'base64')).toEqual(pdf);expect(packet.resume.sha256).toBe(createHash('sha256').update(pdf).digest('hex'));
  await resumeStep(page,1);await page.getByLabel('Job description',{exact:true}).fill('Backend developer\nRequirements\nDevelop Java reporting tools for team workflows.');
  const local=page.getByRole('radio',{name:/^Local refinement/});if(await local.count())await local.check();else await page.getByLabel('Tailoring method',{exact:true}).selectOption('LOCAL');
  await page.getByRole('button',{name:'Create tailored draft',exact:true}).click();await expect(page.getByLabel('Proposed version',{exact:true})).toBeVisible({timeout:45000});
  const text=await page.getByLabel('Proposed version',{exact:true}).inputValue();expect(text).toContain('Java reporting tools');expect(text).toContain('team 60.');
  await page.getByRole('button',{name:'I reviewed this version — approve',exact:true}).click();await expect(page.getByText('Version approved. Any later edit requires review again.',{exact:true})).toBeVisible();await resumeStep(page,3);await page.getByRole('button',{name:'Preview saved PDF',exact:true}).click();
  const preview=page.getByRole('region',{name:'Validated saved resume PDF',exact:true});await expect(preview).toHaveAttribute('data-pdf-rendered','true',{timeout:30000});await expect(preview.getByText('Page 1 of 1',{exact:true})).toBeVisible();await preview.getByText('Read or copy page text',{exact:true}).click();expect((await preview.locator('pre').textContent())!.replace(/\s+/g,'')).toBe(text.replace(/\s+/g,''));
  await page.screenshot({path:'../target/resume-pdf-retention/tailored-browser-preview.png',fullPage:true});await writeFile('../target/resume-pdf-retention/browser-evidence.json',JSON.stringify({originalPages:1,tailoredPages:1,originalDownloadMatchesUpload:true,autofillAttachmentMatchesUpload:true,allTailoredTextExtractable:true}));
  await page.reload();const persisted=(await(await request.get(api+'/resumes',{headers})).json())[0];expect(persisted.originalPdfAvailable).toBe(true);
 }finally{expect((await request.post(api+'/account/delete',{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).status()).toBe(204);}
});

test('Profile PDF imports preserve their source and require explicit default-resume confirmation',async({page,request})=>{
 const registration=await request.post(api+'/auth/register',{data:{email:`profile-pdf-layout-${randomUUID()}@example.test`,password,name:'Candidate Example'}});expect(registration.ok()).toBeTruthy();const token=(await registration.json()).accessToken,headers={Authorization:`Bearer ${token}`},pdf=textPdf(['Candidate Example','- Built Java reporting tools.']);
 try{
  await page.addInitScript(value=>localStorage.setItem('jwt_token',value),token);await page.goto('/#Profile');await page.getByLabel('Upload a resume',{exact:true}).setInputFiles({name:'Profile PDF.pdf',mimeType:'application/pdf',buffer:pdf});
  const select=page.getByRole('combobox',{name:'Default resume',exact:true});if(await select.count())await expect(select).not.toHaveValue('');else await expect(page.getByRole('radio',{name:/^Profile PDF/})).toBeChecked();
  const resumes=await(await request.get(api+'/resumes',{headers})).json();expect(resumes).toHaveLength(1);expect(resumes[0].originalPdfAvailable).toBe(true);
  const file=await request.get(`${api}/resumes/${resumes[0].id}/document/pdf?revision=${resumes[0].revision}`,{headers});expect(file.ok()).toBeTruthy();expect(await file.body()).toEqual(pdf);
  const identity=await(await request.get(api+'/application-profile',{headers})).json();expect(identity.defaultResumeId).toBeNull();await expect(page.getByRole('checkbox',{name:/I reviewed these details/})).not.toBeChecked();
 }finally{expect((await request.post(api+'/account/delete',{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).status()).toBe(204);}
});
