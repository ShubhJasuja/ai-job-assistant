import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFile,writeFile,mkdir,mkdtemp,readdir,cp,rm} from 'node:fs/promises';
import path from 'node:path';
import {randomUUID} from 'node:crypto';
import {fileURLToPath} from 'node:url';
import {chromium} from '../../frontend/node_modules/playwright/index.mjs';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../..'),output=path.join(root,'target/extension-tests');
function originalPdf(){
 const stream='BT /F1 10 Tf 40 740 Td (Asha Example) Tj 0 -16 Td (Built Java reporting tools.) Tj ET';
 const objects=['<< /Type /Catalog /Pages 2 0 R >>','<< /Type /Pages /Kids [3 0 R] /Count 1 >>','<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>','<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',`<< /Length ${Buffer.byteLength(stream)} >>\nstream\n${stream}\nendstream`];
 let data='%PDF-1.4\n';const offsets=[];objects.forEach((object,index)=>{offsets.push(Buffer.byteLength(data));data+=`${index+1} 0 obj\n${object}\nendobj\n`;});const xref=Buffer.byteLength(data);data+=`xref\n0 6\n0000000000 65535 f \n${offsets.map(offset=>String(offset).padStart(10,'0')+' 00000 n \n').join('')}trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF`;return Buffer.from(data);
}
test('connected profile links fill without a default resume and leave every file upload manual',{timeout:180000,skip:!process.env.PATHWISE_EXTENSION_SITE},async()=>{
 const site=process.env.PATHWISE_EXTENSION_SITE,api=site+'/api/v1';assert.ok(['localhost','127.0.0.1'].includes(new URL(site).hostname));await mkdir(output,{recursive:true});const profile=await mkdtemp(path.join(output,'pdf-connection-')),extensionPath=path.join(profile,'extension');await mkdir(extensionPath);
 for(const file of await readdir(path.join(root,'extension'),{withFileTypes:true}))if(file.isFile())await cp(path.join(root,'extension',file.name),path.join(extensionPath,file.name));
 const manifest=JSON.parse(await readFile(path.join(extensionPath,'manifest.json'),'utf8'));manifest.host_permissions=['https://job-boards.greenhouse.io/*'];await writeFile(path.join(extensionPath,'manifest.json'),JSON.stringify(manifest));
 let context,headers;const password='Contact-Extension-Fixture1',bytes=originalPdf(),destination='https://job-boards.greenhouse.io/owned-pdf-fixture/jobs/123';let submissions=0;
 try{
  context=await chromium.launchPersistentContext(path.join(profile,'browser'),{channel:'chromium',headless:true,reducedMotion:'reduce',ignoreHTTPSErrors:site.startsWith('https://localhost:'),args:[`--disable-extensions-except=${extensionPath}`,`--load-extension=${extensionPath}`]});context.setDefaultTimeout(25000);context.setDefaultNavigationTimeout(25000);
  const registration=await context.request.post(api+'/auth/register',{data:{email:`pdf-extension-${randomUUID()}@example.test`,password,name:'Asha Example'}});assert.equal(registration.status(),200);const token=(await registration.json()).accessToken;headers={Authorization:`Bearer ${token}`};const owner=String(JSON.parse(Buffer.from(token.split('.')[1],'base64url')).userId);
  assert.equal((await context.request.put(api+'/application-profile',{headers,data:{name:'Asha Example',email:'asha@example.test',phone:'9000000000',details:{given_name:'Asha',family_name:'Example',linkedin:'https://www.linkedin.com/in/asha-example',portfolio:'https://asha.example.test'},skills:[],confirmed:true}})).status(),200);
  assert.equal((await (await context.request.get(api+'/resumes',{headers})).json()).length,0);
  await context.addInitScript(({site,owner})=>{if(location.origin===site)localStorage.setItem('pathwise_session_owner',owner);},{site,owner});
  await context.route('https://job-boards.greenhouse.io/**',route=>{if(route.request().method()==='POST')submissions++;return route.fulfill({contentType:'text/html',body:'<title>Owned PDF application</title><form onsubmit="event.preventDefault();fetch(\'/submit\',{method:\'POST\'})"><label>First Name<input id="first_name"></label><label>Email<input id="email" type="email"></label><label>Phone<input id="phone" type="tel"></label><label>LinkedIn Profile URL<input id="linkedin_profile_url" type="url"></label><label>Personal website<input id="personal_website" type="url"></label><label>Resume<input id="resume" type="file" accept=".pdf"></label><button type="submit">Submit</button></form>'});});
  const employer=context.pages()[0]||await context.newPage();await employer.goto(destination);
  const worker=context.serviceWorkers()[0]||await context.waitForEvent('serviceworker'),extensionId=new URL(worker.url()).host,tabId=await worker.evaluate(async destination=>(await chrome.tabs.query({})).find(tab=>tab.url===destination).id,destination);
  const review=await context.newPage();await review.setViewportSize({width:440,height:760});await review.goto(`chrome-extension://${extensionId}/review.html#${tabId}`);await review.locator('#settings-open').click();await review.locator('#advanced-toggle').click();await review.locator('#site').fill(site);await review.locator('#settings-close').click();
  const opened=context.waitForEvent('page',{timeout:25000});await review.locator('#connect').click();const portal=await opened;await portal.waitForLoadState('domcontentloaded');await portal.getByRole('checkbox',{name:/Allow this extension session/}).check();await portal.getByRole('button',{name:'Connect this session',exact:true}).click();await review.locator('#report').waitFor({timeout:60000});
  assert.equal(await employer.locator('#email').inputValue(),'');assert.equal(await employer.locator('#resume').evaluate(input=>input.files.length),0);assert.equal(submissions,0);
  await review.locator('#fill').click();await review.locator('#outcome').waitFor();assert.equal(await employer.locator('#resume').evaluate(input=>input.files.length),0);assert.equal(await employer.locator('#linkedin_profile_url').inputValue(),'https://www.linkedin.com/in/asha-example');assert.equal(await employer.locator('#personal_website').inputValue(),'https://asha.example.test');assert.equal(await employer.locator('#email').inputValue(),'asha@example.test');assert.equal(submissions,0);assert.equal((await(await context.request.get(api+'/applications',{headers})).json()).length,0);
  let activity=[];for(let n=0;n<30;n++){activity=await(await context.request.get(api+'/browser-autofill/exports',{headers})).json();if(activity[0]?.state==='BROWSER_REPORTED')break;await new Promise(resolve=>setTimeout(resolve,200));}assert.equal(activity[0]?.state,'BROWSER_REPORTED');
  // The user can attach their own exact file; another inspection must preserve it.
  const attachment=employer.locator('#resume');
  await attachment.setInputFiles({name:'user-selected.pdf',mimeType:'application/pdf',buffer:bytes});
  await attachment.evaluate(input=>{window.ownedFixtureAttachment=input.files[0];});
  await review.locator('#settings-open').click();await review.locator('#load').click();await review.locator('#report').waitFor();
  // The same immutable File object preserves the exact attachment without a background-tab blob read.
  assert.deepEqual(await attachment.evaluate(input=>({
    retained:input.files[0]===window.ownedFixtureAttachment,
    name:input.files[0]?.name,
    size:input.files[0]?.size
  })),{retained:true,name:'user-selected.pdf',size:bytes.length});
  assert.equal((await (await context.request.get(api+'/resumes',{headers})).json()).length,0);
  await writeFile(path.join(output,'profile-links-evidence.json'),JSON.stringify({defaultResumeRequired:false,resumeAutofilled:false,manualAttachmentPreserved:true,linkedinFilled:true,portfolioFilled:true,inspectionWroteNothing:true,explicitFillApproval:true,submissions:0}));await review.screenshot({path:path.join(output,'profile-links-reviewed.png'),fullPage:true});
 }finally{
  try{if(context&&headers)assert.equal((await context.request.post(api+'/account/delete',{headers,data:{password,confirmation:'DELETE MY ACCOUNT'}})).status(),204);}
  finally{await context?.close();if(path.resolve(profile).startsWith(path.resolve(output)+path.sep))await rm(profile,{recursive:true,force:true});}
 }
});
