import {test,expect} from '@playwright/test';
import {randomUUID} from 'node:crypto';
import {adminHeaders} from './admin-fixture';
import {validatePackage} from '../../extension/package.js';
const api='http://127.0.0.1:8080/api/v1';

test('reviewed employer handoff preserves exact materials and never claims submission',async({page,request})=>{
  const suffix=randomUUID();
  const registration=await request.post(`${api}/auth/register`,{data:{email:`prepare-${suffix}@example.test`,password:'Prepare-Fixture-Password1',name:'Asha Example'}});
  expect(registration.ok()).toBeTruthy();const token=(await registration.json()).accessToken;const headers={Authorization:`Bearer ${token}`};
  const original='Asha Example\nExperience\n- Reconciled invoices and maintained accurate financial records.';
  const resumeResponse=await request.post(`${api}/resumes`,{headers,data:{title:'Finance original',content:original}});expect(resumeResponse.ok()).toBeTruthy();const resume=await resumeResponse.json();
  const created=await request.post(`${api}/jobs`,{headers:adminHeaders(),data:{title:`Finance analyst ${suffix}`,company:`Fixture ${suffix}`,location:'Hyderabad, India',sourceJobId:suffix,description:'Invoice reconciliation and financial reporting.',applicationUrl:'https://example.com/careers/finance'}});
  expect(created.ok()).toBeTruthy();const job=await created.json();
  try{
    await page.addInitScript(t=>localStorage.setItem('jwt_token',t),token);await page.goto('/#Discover%20jobs');
    await page.getByRole('combobox',{name:'Filter by company'}).fill(`Fixture ${suffix}`);
    await page.getByRole('combobox',{name:'Filter by company'}).press('Escape');
    await page.getByRole('button',{name:job.title,exact:true}).click();
    await page.getByRole('button',{name:'Prepare application',exact:true}).click();
    await expect(page.getByRole('heading',{name:'Your application, reviewed.'})).toBeVisible();
    await page.getByRole('button',{name:'Continue to details →'}).click();
    await page.getByRole('button',{name:'Add screening answer'}).click();
    await page.getByLabel('Question or topic').fill('Work authorization');await page.getByLabel('Your answer',{exact:true}).fill('I will confirm directly with the employer.');
    await page.getByRole('button',{name:'Continue to documents →'}).click();
    await page.getByLabel('Resume attachment',{exact:true}).selectOption(`r:${resume.id}`);
    await page.getByRole('button',{name:'Save and review application →'}).click();
    await expect(page.getByRole('heading',{name:'Review the exact application'})).toBeVisible();await expect(page.locator('.preparation-document').first()).toHaveText(original);
    const packageButton=page.getByRole('button',{name:'Download browser autofill package'});await expect(packageButton).toBeDisabled();
    await page.getByLabel('I reviewed these details and authorize exporting this application for browser autofill.').check();
    const packageDownload=page.waitForEvent('download');await packageButton.click();const exportedDownload=await packageDownload;expect(exportedDownload.suggestedFilename()).toBe('pathwise-application.json');
    const stream=await exportedDownload.createReadStream();const chunks:Buffer[]=[];for await(const chunk of stream!)chunks.push(Buffer.from(chunk));const exported=JSON.parse(Buffer.concat(chunks).toString('utf8'));expect(exported.destination).toBe(job.applicationUrl);expect(Buffer.from(exported.resume.base64,'base64').toString('utf8')).toBe(original);expect(exported.candidate.email).toBe(`prepare-${suffix}@example.test`);expect(exported.accessToken).toBeUndefined();
    expect((await validatePackage(exported)).resume.sha256).toBe(exported.resume.sha256);
    const proceed=page.getByRole('button',{name:'Review and continue on employer site →'});await expect(proceed).toBeDisabled();
    await page.getByLabel('I reviewed the destination, candidate details, screening answers and exact resume attachment.').check();
    await page.screenshot({path:'../target/application-review-desktop.png',fullPage:true});await proceed.click();
    await expect(page.getByRole('heading',{name:'Your next step needs you'})).toBeVisible();await expect(page.getByRole('status')).toContainText('Submission has not been confirmed');
    await page.setViewportSize({width:390,height:844});await expect.poll(()=>page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
    await page.screenshot({path:'../target/application-handoff-mobile.png',fullPage:true});
    await page.reload();await page.locator('.kanban-card:visible, .tracker-row:visible').first().click();await page.getByRole('button',{name:'Prepare reviewed application'}).first().click();
    await expect(page.getByRole('heading',{name:'Your next step needs you'})).toBeVisible();
    const drafts=await request.get(`${api}/application-assistance/drafts`,{headers});const saved=(await drafts.json())[0];expect(saved.review.resume.preview).toBe(original);expect(saved.status).toBe('USER_ACTION_REQUIRED');expect(saved.receipt).toBeNull();
    const applications=await request.get(`${api}/applications`,{headers});expect((await applications.json())[0].status).not.toBe('APPLIED');
    const other=await request.post(`${api}/auth/register`,{data:{email:`other-${suffix}@example.test`,password:'Prepare-Fixture-Password1'}});const otherHeaders={Authorization:`Bearer ${(await other.json()).accessToken}`};
    expect((await request.get(`${api}/application-assistance/drafts/${saved.id}/attachment`,{headers:otherHeaders})).status()).toBe(404);
    expect((await request.post(`${api}/application-assistance/drafts/${saved.id}/browser-package`,{headers:otherHeaders,data:{revision:saved.revision,hash:saved.hash,approve:true}})).status()).toBe(404);
  }finally{await request.delete(`${api}/jobs/${job.id}`,{headers:adminHeaders()});}
});
