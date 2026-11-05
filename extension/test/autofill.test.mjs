import {test,before,after} from 'node:test';
import assert from 'node:assert/strict';
import {readFile,writeFile,mkdir,mkdtemp,cp,rm} from 'node:fs/promises';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {createHash,randomUUID} from 'node:crypto';
import {chromium} from '../../frontend/node_modules/playwright/index.mjs';
import {validatePackage} from '../package.js';
import {applicationForm} from '../form-engine.js';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../..'),output=path.join(root,'target/extension-tests');
const url='https://job-boards.greenhouse.io/owned-fixture/jobs/123';
const resume=Buffer.from('%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Count 0/Kids[]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF');
const bundle=()=>({schemaVersion:1,draftId:1,revision:0,payloadHash:'a'.repeat(64),destination:url,employer:'Owned employer fixture',jobTitle:'Business analyst',expiresAt:new Date(Date.now()+1800000).toISOString(),candidate:{name:'Asha Example',email:'asha@example.test',phone:'9000000000',details:{given_name:'Asha',family_name:'Example',phone_country:'India',linkedin:'https://www.linkedin.com/in/asha-example'}},resume:{name:'resume.pdf',contentType:'application/pdf',base64:resume.toString('base64'),sha256:createHash('sha256').update(resume).digest('hex')},coverLetter:null,answers:{'Notice Period':'30 days'}});
let context,worker,extensionId,profile,fixturePosts=0;
const html=`<!doctype html><html><head><title>Backend Developer at Owned employer fixture</title></head><body><div id="root"></div><script src="/react.js"></script><script src="/react-dom.js"></script><script>
const e=React.createElement;
function App(){const [values,set]=React.useState({}),[country,countrySet]=React.useState(''),[open,openSet]=React.useState(false),[file,fileSet]=React.useState('');const field=(id,label,type='text')=>e('label',null,label,e('input',{id,type,value:values[id]||'',onChange:event=>set({...values,[id]:event.target.value})}));return e('form',{id:'application-form',onSubmit:event=>{event.preventDefault();fetch('/final-submit',{method:'POST'});}},field('first_name','First Name*'),field('last_name','Last Name*'),field('email','Email*'),e('label',null,'Country*',e('div',null,e('span',{'data-country':true,className:'select__single-value'},country),e('div',null,e('input',{id:'country',role:'combobox','aria-controls':open?'country-list':undefined,onKeyDown:()=>openSet(true)})))),open&&e('div',{id:'country-list',role:'listbox'},e('div',{role:'option',onMouseDown:event=>event.preventDefault(),onClick:()=>{countrySet('India +91');openSet(false);}},'India +91')),field('phone','Phone*','tel'),e('label',null,'Resume/CV*',e('input',{id:'resume',type:'file',accept:'.pdf,.txt',onChange:event=>fileSet(event.target.files[0]?.name||'')})),e('span',{'data-file':true},file),field('question_notice','Notice Period*'),field('question_sponsor','Do you require sponsorship?*'),field('constructor','Unrecognized field'),e('output',{'data-state':true},JSON.stringify(values)),e('button',{type:'submit'},'Submit application'));}ReactDOM.createRoot(document.getElementById('root')).render(e(App));
</script></body></html>`;
before(async()=>{
 await mkdir(output,{recursive:true});profile=await mkdtemp(path.join(output,'profile-'));const extensionPath=path.join(profile,'extension');await cp(path.join(root,'extension'),extensionPath,{recursive:true});const manifest=JSON.parse(await readFile(path.join(extensionPath,'manifest.json'),'utf8'));
 // Only the test copy grants fixture-origin access to automate the review window; shipping uses activeTab exclusively.
 manifest.host_permissions=['https://job-boards.greenhouse.io/*','https://jobs.lever.co/*','https://careers.example.test/*'];await writeFile(path.join(extensionPath,'manifest.json'),JSON.stringify(manifest));
 context=await chromium.launchPersistentContext(path.join(profile,'browser'),{channel:'chromium',headless:true,ignoreHTTPSErrors:!!process.env.PATHWISE_EXTENSION_SITE?.startsWith('https://localhost:'),args:[`--disable-extensions-except=${extensionPath}`,`--load-extension=${extensionPath}`],recordVideo:{dir:path.join(output,'video')}});
 worker=context.serviceWorkers()[0]||await context.waitForEvent('serviceworker');extensionId=new URL(worker.url()).host;
 await context.route('https://job-boards.greenhouse.io/**',async route=>{const request=route.request();if(request.method()==='POST'){fixturePosts++;await route.fulfill({body:'No real submissions'});return;}const pathname=new URL(request.url()).pathname;const body=pathname==='/react.js'?await readFile(path.join(root,'frontend/node_modules/react/umd/react.production.min.js')):pathname==='/react-dom.js'?await readFile(path.join(root,'frontend/node_modules/react-dom/umd/react-dom.production.min.js')):html;await route.fulfill({contentType:pathname.endsWith('.js')?'application/javascript':'text/html',body});});
});
after(async()=>{await context?.close();if(profile&&path.resolve(profile).startsWith(path.resolve(output)+path.sep))await rm(profile,{recursive:true,force:true});});
async function employer(){const page=await context.newPage();await page.goto(url);await page.locator('#email').waitFor();return page;}
async function evaluateForm(page,request){const result=await page.evaluate(applicationForm,request);if(result.error)throw Error(result.error);return result;}

test('fill-only approval cannot activate a submit label or link disguised as a dropdown option', async () => {
 const page = await context.newPage();
 try {
  await page.route(url, route => route.fulfill({contentType:'text/html', body:`<form method="post" action="/final-submit">
   <input type="email" id="email"><input type="file" id="resume">
   <label>Country<input id="country" role="combobox" aria-controls="list"></label>
   <label>Location<input id="location" role="combobox" aria-controls="places"></label>
   <div role="listbox" id="list"><label role="option" for="final">India</label></div>
   <div role="listbox" id="places"><a href="/next"><div role="option">Pune</div></a></div>
   <button type="submit" id="final">Submit</button></form>`}));
  await page.goto(url);
  const review = await reviewFor(page);
  try {
   const packet = bundle();
   packet.answers.Location = 'Pune';
   await importPreparation(review, packet);
   await review.locator('#inspect').click();
   await review.locator('#report').waitFor();
   await review.locator('#fill').click();
   await review.locator('#outcome').waitFor();
   assert.equal(page.url(), url);
   assert.equal(await page.locator('#email').inputValue(), 'asha@example.test');
   assert.equal(fixturePosts, 0);
  } finally { await review.close(); }
 } finally { await page.close(); }
});

test('rechecks each field and verifies final values across the whole approved fill', async () => {
 const page = await context.newPage();
 try {
  await page.route(url, route => route.fulfill({contentType:'text/html', body:`<form>
   <input type="email" id="email"><input type="file" id="resume">
   <label>First name<input id="first_name" onchange="document.getElementById('last_name').value='Page value'"></label>
   <label>Last name<input id="last_name"></label>
   <fieldset disabled><input id="phone"></fieldset>
   <input id="linkedin" readonly>
   <label>Emergency contact name<input id="name"></label>
   <label>Department<select id="department" onchange="this.value='other'"><option value="">Choose</option><option value="it">IT</option><option value="other">Other</option></select></label>
   <label>A<input type="radio" id="radio-a" name="choice" value="a"></label>
   <label>B<input type="radio" id="radio-b" name="choice" value="b"></label>
   <label>Country<input id="country" role="combobox" aria-controls="list"></label>
   <div role="listbox" id="list"><div role="option">India</div></div>
   </form>`}));
  await page.goto(url);
  const request = {mode:'inspect', application:{...bundle(), answers:{Department:'IT'}}, givenName:'Asha', familyName:'Example', fieldAnswers:{}};
  const initial = await evaluateForm(page, request);
  assert.ok(!initial.fields.some(field => ['phone', 'linkedin'].includes(field.id)));
  assert.equal(initial.fields.find(field => field.id === 'name').proposed, '');
  for (const field of initial.fields.filter(field => field.type === 'radio')) request.fieldAnswers[field.key] = field.id.at(-1);
  const report = await evaluateForm(page, request);
  const outcome = await evaluateForm(page, {...request, mode:'fill', token:report.token, approved:true, selected:report.fields.map(field => field.index)});
  const status = label => outcome.results.find(result => result.label === label).status;
  assert.equal(await page.locator('#last_name').inputValue(), 'Page value');
  assert.match(status('Last name'), /Could not fill/);
  assert.equal(await page.locator('#department').inputValue(), 'other');
  assert.equal(status('Department'), 'Needs your verification');
  assert.equal(status('Country'), 'Needs your verification');
  assert.equal(await page.locator('input[type=radio]:checked').count(), 0);
  assert.match(status('A'), /Could not fill/);
  assert.match(status('B'), /Could not fill/);
 } finally { await page.close(); }
});

async function reviewFor(page,width=480){
 const tabId=await worker.evaluate(async destination=>(await chrome.tabs.query({})).find(tab=>tab.url===destination).id,page.url());
 const review=await context.newPage();await review.setViewportSize({width,height:800});await review.goto(`chrome-extension://${extensionId}/review.html#${tabId}`);return review;
}
async function importPreparation(review,packet=bundle()){
 await review.locator('#settings-open').click();await review.locator('#advanced-toggle').click();
 await review.locator('#package').setInputFiles({name:'reviewed.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify(packet))});await review.locator('#candidate').waitFor();
}
async function retarget(page){
 const id=await worker.evaluate(async destination=>(await chrome.tabs.query({})).find(tab=>tab.url===destination).id,page.url());
 await worker.evaluate(id=>chrome.runtime.sendMessage({type:'TARGET',tabId:id}),id);
}

test('compact disconnected view and Settings work with keyboard, narrow widths and reduced motion',async t=>{
 const page=await employer(),review=await reviewFor(page,320),errors=[];review.on('pageerror',error=>errors.push(error.message));
 t.after(async()=>{await review.close();await page.close();});
 assert.equal(await review.locator('#controls').getAttribute('data-state'),'disconnected');
 assert.equal(await review.locator('#connect').isVisible(),true);assert.equal(await review.locator('#site').isVisible(),false);assert.equal(await review.locator('#package').isVisible(),false);assert.equal(await review.locator('#workflow').count(),0);
 assert.equal((await review.locator('main').innerText()).includes('localhost'),false);
 await review.screenshot({path:path.join(output,'assistant-disconnected-320.png'),fullPage:true});
 await review.locator('#settings-open').focus();await review.keyboard.press('Enter');await review.locator('#settings[open]').waitFor();
 for(let i=0;i<10;i++){await review.keyboard.press('Tab');assert.equal(await review.evaluate(()=>document.querySelector('#settings').contains(document.activeElement)),true);}
 await review.keyboard.press('Escape');assert.equal(await review.locator('#settings').isVisible(),false);assert.equal(await review.locator('#settings-open').evaluate(button=>button===document.activeElement),true);
 await review.locator('#settings-open').click();await review.locator('#advanced-toggle').click();assert.equal(await review.locator('#site').isVisible(),true);assert.equal(await review.locator('#package').isVisible(),true);
 await review.screenshot({path:path.join(output,'assistant-settings-320.png'),fullPage:true});
 await review.locator('#package').setInputFiles({name:'invalid.json',mimeType:'application/json',buffer:Buffer.from('not-json')});await review.locator('#settings-error').waitFor();assert.match(await review.locator('#settings-error').textContent(),/couldn’t be opened/);assert.equal((await review.locator('#settings-error').textContent()).includes('SyntaxError'),false);
 await review.locator('#settings-close').click();await review.emulateMedia({reducedMotion:'reduce'});
 for(const width of [320,375,480,768]){await review.setViewportSize({width,height:600});assert.equal(await review.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);assert.equal(await review.locator('#connect').isVisible(),true);}
 assert.equal(await review.locator('button').first().evaluate(button=>getComputedStyle(button).transitionDuration),'0s');assert.deepEqual(errors,[]);await review.close();await page.close();
});

test('no form, editable answers, existing values and changed forms have honest recoverable UI',async t=>{
 const page=await employer();await page.locator('form').evaluate(form=>form.remove());const review=await reviewFor(page);await importPreparation(review);
 t.after(async()=>{await review.close();await page.close();});
 await review.locator('#inspect').click();await review.locator('#controls[data-state=ready]').waitFor();assert.equal(await review.locator('#linkedin-link').textContent(),'https://www.linkedin.com/in/asha-example');assert.equal(await review.locator('#error').isVisible(),false);assert.equal(await review.locator('#report').isVisible(),false);
 await review.screenshot({path:path.join(output,'assistant-no-form.png'),fullPage:true});
 await page.reload();await page.locator('#email').fill('existing@example.test');await review.locator('#inspect').click();await review.locator('#report').waitFor();assert.match(await review.locator('#report-summary').textContent(),/1 existing values kept/);
 await review.locator('#review-fields').click();assert.equal(await review.locator('#review-fields').getAttribute('aria-expanded'),'true');
 await review.getByLabel('Value for Do you require sponsorship?*',{exact:true}).fill('My explicit answer');assert.equal(await review.locator('#fill').isDisabled(),true);
 await review.locator('#reinspect').click();await review.locator('#report').waitFor();assert.equal(await review.locator('#fill').isDisabled(),false);
 assert.equal(await page.locator('#question_sponsor').inputValue(),'');assert.equal(await page.locator('#email').inputValue(),'existing@example.test');
 await page.locator('#phone').evaluate(input=>input.id='changed-after-review');await review.locator('#fill').click();await review.locator('#error').waitFor();assert.equal(await review.locator('#controls').getAttribute('data-state'),'error');assert.match(await review.locator('#error').textContent(),/could not be confirmed/);assert.equal(await review.locator('#outcome').isVisible(),false);assert.equal(await page.locator('#first_name').inputValue(),'');assert.equal(fixturePosts,0);
 await review.screenshot({path:path.join(output,'assistant-changed-form.png'),fullPage:true});await review.close();await page.close();
});
test('package rejects expired and corrupted data and shipping permissions stay scoped',async()=>{assert.equal((await validatePackage(bundle())).resume.sha256,bundle().resume.sha256);assert.equal((await validatePackage({...bundle(),accessToken:'must-never-be-forwarded'})).accessToken,undefined);await assert.rejects(validatePackage({...bundle(),expiresAt:new Date(0).toISOString()}),/expired/);await assert.rejects(validatePackage({...bundle(),resume:{...bundle().resume,sha256:'0'.repeat(64)}}),/integrity/);const manifest=JSON.parse(await readFile(path.join(root,'extension/manifest.json'),'utf8'));assert.deepEqual(manifest.permissions,['activeTab','scripting']);assert.equal(manifest.host_permissions,undefined);assert.deepEqual(manifest.externally_connectable.matches,['http://localhost/*','http://127.0.0.1/*','https://localhost/*','https://127.0.0.1/*']);assert.equal(manifest.externally_connectable.ids,undefined);assert.equal(manifest.permissions.includes('storage'),false);});

test('already completed fields and partial fills never produce misleading success states',async t=>{
 const page=await context.newPage();await page.route(url,route=>route.fulfill({contentType:'text/html',body:'<title>Owned application</title><form><label>Email<input id="email" type="email" value="existing@example.test"></label><label>Resume<input id="resume" type="file" accept=".pdf"></label></form>'}));await page.goto(url);
 await page.locator('#resume').setInputFiles({name:'existing.pdf',mimeType:'application/pdf',buffer:resume});const review=await reviewFor(page);t.after(async()=>{await review.close();await page.close();});await importPreparation(review);await review.locator('#inspect').click();await review.locator('#report').waitFor();assert.equal(await review.locator('#fill').isDisabled(),true);assert.equal(await review.locator('#manual-continue').isVisible(),true);assert.match(await review.locator('#title').textContent(),/already in place/);assert.match(await review.locator('#report-summary').textContent(),/0 fields ready · 2 existing values kept/);
 await review.screenshot({path:path.join(output,'assistant-existing-values.png'),fullPage:true});await review.close();await page.close();
 const partial=await employer();t.after(()=>partial.close());await partial.locator('#phone').evaluate(input=>input.pattern='[0-9]{12}');const partialReview=await reviewFor(partial);t.after(()=>partialReview.close());await importPreparation(partialReview);await partialReview.locator('#inspect').click();await partialReview.locator('#report').waitFor();await partialReview.locator('#fill').click();await partialReview.locator('#outcome').waitFor();assert.match(await partialReview.locator('#outcome-attention').textContent(),/1 need verification/);assert.match(await partialReview.locator('#outcome-message').textContent(),/5 fields filled and checked/);assert.equal(await partial.locator('#phone').inputValue(),'9000000000');assert.equal(fixturePosts,0);await partialReview.screenshot({path:path.join(output,'assistant-partial-fill.png'),fullPage:true});
});
test('loaded extension reviews and fills React fields and custom country with manual resume upload without submitting',async()=>{
 const page=await employer();const tabId=await worker.evaluate(async url=>(await chrome.tabs.query({})).find(tab=>tab.url===url).id,url);
 const review=await context.newPage();await review.setViewportSize({width:480,height:760});await review.goto(`chrome-extension://${extensionId}/review.html#${tabId}`);await review.locator('#settings-open').click();await review.locator('#advanced-toggle').click();await review.locator('#package').setInputFiles({name:'pathwise-application.json',mimeType:'application/json',buffer:Buffer.from(JSON.stringify(bundle()))});await review.locator('#candidate').waitFor();assert.equal(await review.locator('#given').inputValue(),'Asha');await review.locator('#inspect').click();await review.locator('#report').waitFor();assert.equal(await page.locator('#email').inputValue(),'');assert.equal(fixturePosts,0);assert.equal(await review.locator('#fill').isDisabled(),false);assert.match(await review.locator('#fill-disclosure').textContent(),/does not submit/);assert.equal(await review.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
 await review.screenshot({path:path.join(output,'extension-review.png'),fullPage:true});await review.locator('#fill').click();await review.locator('#outcome').waitFor();assert.equal(await page.locator('#first_name').inputValue(),'Asha');assert.equal(await page.locator('#last_name').inputValue(),'Example');assert.equal(await page.locator('#email').inputValue(),'asha@example.test');assert.equal(await page.locator('#question_notice').inputValue(),'30 days');assert.equal(await page.locator('#question_sponsor').inputValue(),'');assert.equal(await page.locator('#constructor').inputValue(),'');assert.match(await page.locator('[data-state]').textContent(),/asha@example.test/);assert.equal(await page.locator('[data-country]').textContent(),'India +91');assert.equal(await page.locator('[data-file]').textContent(),'');
 assert.equal(await page.locator('#resume').evaluate(input=>input.files.length),0);assert.equal(fixturePosts,0);await page.screenshot({path:path.join(output,'filled-employer-form.png'),fullPage:true});await review.screenshot({path:path.join(output,'extension-outcome.png'),fullPage:true});await review.locator('#settings-open').click();await review.locator('#clear').click();assert.equal(await review.locator('#candidate').isVisible(),false);assert.equal(await review.locator('body').textContent().then(text=>text.includes('asha@example.test')),false);const video=review.video();await review.close();if(video)await video.saveAs(path.join(output,'autofill-review.webm'));await page.close();
});
test('different destinations, changed forms and replayed approvals cannot fill',async()=>{
 const page=await employer(),application=bundle();const request={mode:'inspect',application,givenName:'Asha',familyName:'Example',fieldAnswers:{}};const report=await evaluateForm(page,request);await assert.rejects(evaluateForm(page,{...request,mode:'fill',token:report.token,approved:false,selected:[0]}),/review|Inspect|changed/i);await page.locator('#first_name').evaluate(input=>input.id='changed-name');await assert.rejects(evaluateForm(page,{...request,mode:'fill',token:report.token,approved:true,selected:[0]}),/changed/i);await assert.rejects(evaluateForm(page,{...request,application:{...application,destination:url+'4'}}),/different/i);assert.equal(fixturePosts,0);await page.close();
});
test('existing values stay intact, explicit unknown answers fill and approval is single use',async()=>{
 const page=await employer();await page.locator('#email').fill('existing@example.test');let request={mode:'inspect',application:bundle(),givenName:'Asha',familyName:'Example',fieldAnswers:{}};let report=await evaluateForm(page,request);assert.equal(report.fields.find(field=>field.id==='email').reason,'Existing value kept');const sponsor=report.fields.find(field=>field.id==='question_sponsor');request={...request,fieldAnswers:{[sponsor.key]:'User supplied answer'}};report=await evaluateForm(page,request);const approved={...request,mode:'fill',token:report.token,approved:true,selected:report.fields.filter(field=>field.ready).map(field=>field.index)};await evaluateForm(page,approved);assert.equal(await page.locator('#email').inputValue(),'existing@example.test');assert.equal(await page.locator('#question_sponsor').inputValue(),'User supplied answer');await assert.rejects(evaluateForm(page,approved),/changed|review/i);assert.equal(fixturePosts,0);await page.close();
});
test('Lever native controls fill exact user answers and never activate submission',async()=>{
 const leverUrl='https://jobs.lever.co/owned-employer/owned-job/apply';
 await context.route('https://jobs.lever.co/**',route=>route.fulfill({contentType:'text/html',body:`<form><label>Full name<input name="name"></label><input name="email" type="email"><input name="phone"><input type="file" name="resume" accept=".pdf"><label>Profile<input name="urls[LinkedIn]"></label><textarea name="comments"></textarea><label>Work authorization<select name="answer_authorization"><option value="">Choose</option><option value="yes">Yes</option><option value="no">No</option></select></label><label>Consent<input name="answer_consent" type="checkbox" required></label><label>Option A<input type="radio" name="answer_choice" value="a"></label><label>Option B<input type="radio" name="answer_choice" value="b"></label><button type="submit">Submit application</button></form><script>document.querySelector('form').onsubmit=e=>{e.preventDefault();window.finalSubmitted=true}</script>`}));
 const page=await context.newPage();await page.goto(leverUrl);const request={mode:'inspect',application:{...bundle(),destination:leverUrl,coverLetter:'My reviewed cover letter.',answers:{authorization:'yes',consent:'true',choice:'b'}},givenName:'',familyName:'',fieldAnswers:{}};const report=await evaluateForm(page,request);assert.equal(await page.locator('[name=name]').inputValue(),'');await evaluateForm(page,{...request,mode:'fill',token:report.token,approved:true,selected:report.fields.filter(field=>field.ready).map(field=>field.index)});
 assert.equal(await page.locator('[name=name]').inputValue(),'Asha Example');assert.equal(await page.locator('[name="urls[LinkedIn]"]').inputValue(),'https://www.linkedin.com/in/asha-example');assert.equal(await page.locator('[name=comments]').inputValue(),'My reviewed cover letter.');assert.equal(await page.locator('[name=answer_authorization]').inputValue(),'yes');assert.equal(await page.locator('[name=answer_consent]').isChecked(),true);assert.equal(await page.locator('[value=b]').isChecked(),true);assert.equal(await page.evaluate(()=>window.finalSubmitted),undefined);assert.equal(fixturePosts,0);await page.close();
});

test('profile link aliases fill only after approval and file inputs stay manual even in a legacy package',async()=>{
 const page=await context.newPage();await page.route(url,route=>route.fulfill({contentType:'text/html',body:'<title>Owned application</title><form><label>Email<input type="email" name="email"></label><label>LinkedIn Profile URL<input id="linkedin_profile_url" type="url"></label><label>Personal website<input id="personal_website" type="url"></label><label>Resume<input id="resume" type="file"></label><button>Submit</button></form>'}));await page.goto(url);
 const application=bundle();application.candidate.details.portfolio='https://asha.example.test';const request={mode:'inspect',application,givenName:'Asha',familyName:'Example',fieldAnswers:{}};
 let report=await evaluateForm(page,request);assert.equal(report.fields.find(field=>field.id==='resume').ready,false);assert.equal(await page.locator('#linkedin_profile_url').inputValue(),'');
 await evaluateForm(page,{...request,mode:'fill',token:report.token,approved:true,selected:report.fields.map(field=>field.index)});
 assert.equal(await page.locator('#linkedin_profile_url').inputValue(),'https://www.linkedin.com/in/asha-example');assert.equal(await page.locator('#personal_website').inputValue(),'https://asha.example.test');assert.equal(await page.locator('#resume').evaluate(input=>input.files.length),0);
 await page.locator('#resume').setInputFiles({name:'user-selected.pdf',mimeType:'application/pdf',buffer:resume});report=await evaluateForm(page,request);assert.equal(report.fields.find(field=>field.id==='resume').reason,'Existing value kept');assert.equal(await page.locator('#resume').evaluate(input=>input.files[0].name),'user-selected.pdf');
 await page.locator('#linkedin_profile_url').fill('');application.candidate.details.linkedin='https://linkedin.example.test/in/wrong';report=await evaluateForm(page,request);assert.equal(report.fields.find(field=>field.id==='linkedin_profile_url').ready,false);
 assert.equal(fixturePosts,0);await page.close();
});
test('React checkbox state follows an explicitly supplied answer',async()=>{
 const page=await employer();await page.evaluate(()=>{const root=document.createElement('div');document.querySelector('form').append(root);function Checkbox(){const [checked,setChecked]=React.useState(false);return React.createElement('label',null,'Explicit permission',React.createElement('input',{type:'checkbox',name:'answer_permission',checked,onChange:event=>setChecked(event.target.checked)}),React.createElement('output',{id:'permission-state'},String(checked)));}ReactDOM.createRoot(root).render(React.createElement(Checkbox));});await page.locator('[name=answer_permission]').waitFor();
 const request={mode:'inspect',application:{...bundle(),answers:{permission:'true'}},givenName:'Asha',familyName:'Example',fieldAnswers:{}};const report=await evaluateForm(page,request);const field=report.fields.find(field=>field.name==='answer_permission');await evaluateForm(page,{...request,mode:'fill',token:report.token,approved:true,selected:[field.index]});assert.equal(await page.locator('#permission-state').textContent(),'true');assert.equal(fixturePosts,0);await page.close();
});
test('Unicode answers do not spread through empty identifiers and duplicate fields stay manual',async()=>{
 const page=await employer();await page.evaluate(()=>{const form=document.querySelector('form');const label=document.createElement('label');label.textContent='आपका नोटिस*';const input=document.createElement('input');input.id='hindi_question';label.append(input);form.append(label);for(let index=0;index<2;index++){const label=document.createElement('label');label.textContent='Duplicate';const input=document.createElement('input');input.name='duplicate';label.append(input);form.append(label);}});
 const request={mode:'inspect',application:{...bundle(),answers:{'?':'Must never spread','आपका नोटिस':'30 दिन'}},givenName:'Asha',familyName:'Example',fieldAnswers:{}};const report=await evaluateForm(page,request);assert.equal(report.fields.find(field=>field.id==='email').proposed,'asha@example.test');assert.equal(report.fields.find(field=>field.id==='hindi_question').proposed,'30 दिन');assert.equal(report.fields.find(field=>field.id==='question_sponsor').proposed,'');assert.ok(report.fields.filter(field=>field.name==='duplicate').every(field=>!field.ready));assert.equal(fixturePosts,0);await page.close();
});
test('custom dropdown mouse activation supports a complete country list',async()=>{
 const page=await context.newPage();const menuOnly=html.replace("e('div',null,e('span',{'data-country':true,className:'select__single-value'}","e('div',{className:'select__control',onMouseDown:()=>openSet(true)},e('span',{'data-country':true,className:'select__single-value'}").replace('onKeyDown:()=>openSet(true)','onKeyDown:()=>{}').replace("e('div',{id:'country-list',role:'listbox'},e('div'","e('div',{id:'country-list',role:'listbox'},...Array.from({length:220},(_,index)=>e('div',{role:'option',key:index},'Other country '+index)),e('div'");
 await page.route(url,route=>route.fulfill({contentType:'text/html',body:menuOnly}));await page.goto(url);await page.locator('#country').waitFor();const request={mode:'inspect',application:bundle(),givenName:'Asha',familyName:'Example',fieldAnswers:{}};const report=await evaluateForm(page,request);const country=report.fields.find(field=>field.id==='country');await evaluateForm(page,{...request,mode:'fill',token:report.token,approved:true,selected:[country.index]});assert.equal(await page.locator('[data-country]').textContent(),'India +91');assert.equal(fixturePosts,0);await page.close();
});
test('verification controls remain manual even when an answer is supplied',async()=>{
 const page=await employer();await page.evaluate(()=>{const form=document.querySelector('form');const label=document.createElement('label');label.textContent='Verification code';const input=document.createElement('input');input.id='verification';input.autocomplete='one-time-code';label.append(input);form.append(label);});const request={mode:'inspect',application:{...bundle(),answers:{'Verification code':'123456'}},givenName:'Asha',familyName:'Example',fieldAnswers:{}};const report=await evaluateForm(page,request);assert.equal(report.fields.find(field=>field.id==='verification').ready,false);assert.match(report.fields.find(field=>field.id==='verification').reason,/verification yourself/);await page.evaluate(()=>{const password=document.createElement('input');password.type='password';document.querySelector('form').append(password);});await assert.rejects(evaluateForm(page,request),/sign-in/);assert.equal(await page.locator('#email').inputValue(),'');assert.equal(fixturePosts,0);await page.close();
});
test('a closed-job redirect gives an honest outcome and never fills another page',async()=>{const page=await context.newPage();const closed='https://job-boards.greenhouse.io/owned-fixture?error=true';await page.route(closed,route=>route.fulfill({contentType:'text/html',body:'<main>The job you are looking for is no longer open.</main>'}));await page.goto(closed);await assert.rejects(evaluateForm(page,{mode:'inspect',application:bundle()}),/closed or unavailable/);assert.equal(fixturePosts,0);await page.close();});

test('connected defaults use the real portal and API, reject pairing replay and never submit',{timeout:180000,skip:!process.env.PATHWISE_EXTENSION_SITE},async()=>{
 const site=process.env.PATHWISE_EXTENSION_SITE,api=site+'/api/v1';assert.ok(['localhost','127.0.0.1'].includes(new URL(site).hostname),'Connected checks require an owned loopback fixture.');
 const registration=await context.request.post(api+'/auth/register',{data:{email:`connected-${randomUUID()}@example.test`,password:'Connected-Fixture-Password1',name:'Asha Example'}});assert.equal(registration.status(),200);const token=(await registration.json()).accessToken,headers={Authorization:`Bearer ${token}`},owner=String(JSON.parse(Buffer.from(token.split('.')[1],'base64url').toString()).userId);
 try {
 const original=await context.request.post(api+'/resumes',{headers,data:{title:'Confirmed application resume',content:'Asha Example\n- Built Java reporting tools.'}});assert.equal(original.status(),200);const resume=await original.json();
 assert.equal((await context.request.put(api+'/application-profile',{headers,data:{name:'Asha Example',email:'asha@example.test',phone:'9000000000',details:{given_name:'Asha',family_name:'Example',phone_country:'India'},defaultResumeId:resume.id,defaultResumeRevision:resume.revision,skills:['Java'],confirmed:true}})).status(),200);
 // Bootstrap through the real HttpOnly cookie. Only the non-secret owner marker is seeded in the portal.
 await context.addInitScript(({site,owner})=>{if(location.origin===site)localStorage.setItem('pathwise_session_owner',owner);},{site,owner});
 const page=await employer(),tabId=await worker.evaluate(async destination=>(await chrome.tabs.query({})).find(tab=>tab.url===destination).id,url);const review=await context.newPage();await review.setViewportSize({width:480,height:800});await review.goto(`chrome-extension://${extensionId}/review.html#${tabId}`);await review.locator('#settings-open').click();await review.locator('#advanced-toggle').click();await review.locator('#site').fill(site);await review.locator('#settings-close').click();
 await review.evaluate(()=>{const original=chrome.tabs.create;chrome.tabs.create=function(options,...args){window.__pairingUrl=options.url;return original.call(chrome.tabs,options,...args);};});
 const opened=context.waitForEvent('page');await review.locator('#connect').click();const portal=await opened;await portal.waitForLoadState('domcontentloaded');await portal.getByRole('checkbox',{name:/Allow this extension session/}).check();await portal.getByRole('button',{name:'Connect this session',exact:true}).click();await review.locator('#report').waitFor({timeout:60000});
 assert.equal(await page.locator('#email').inputValue(),'');assert.match(await review.locator('#connection-status').textContent(),/Connected/);assert.deepEqual(await review.evaluate(()=>Object.keys(localStorage)),[]);assert.equal(await review.locator('#fill').isDisabled(),false);assert.equal(await review.locator('#controls').getAttribute('data-state'),'detected');assert.equal(await review.locator('#workflow').count(),0);assert.equal(await review.locator('#package').isVisible(),false);assert.equal(await review.locator('#load').isVisible(),false);assert.equal(await review.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);await review.screenshot({path:path.join(output,'connected-extension-review.png'),fullPage:true});
 const unsupported=await context.newPage();await unsupported.route('https://careers.example.test/application',route=>route.fulfill({body:'<h1>Owned unsupported employer page</h1>',contentType:'text/html'}));await unsupported.goto('https://careers.example.test/application');await retarget(unsupported);
 await review.locator('#controls[data-state=unsupported]').waitFor();assert.match(await review.locator('#connection-status').textContent(),/Connected/);assert.equal(await review.locator('#fill').isVisible(),false);assert.equal((await review.locator('main').innerText()).includes('localhost'),false);await review.screenshot({path:path.join(output,'assistant-unsupported.png'),fullPage:true});
 const noForm=await context.newPage(),noFormUrl='https://job-boards.greenhouse.io/owned-fixture/jobs/124';await noForm.route(noFormUrl,route=>route.fulfill({body:'<title>Backend Developer at Owned employer fixture</title><h1>Read about this role</h1>',contentType:'text/html'}));await noForm.goto(noFormUrl);await retarget(noForm);
 await review.locator('#controls[data-state=ready]').waitFor();await review.locator('#candidate').waitFor();assert.equal(await review.locator('#linkedin-link').textContent(),'Not saved in Profile');assert.equal(await review.locator('#view-resume').count(),0);assert.equal(await review.locator('#fill').isVisible(),false);await review.screenshot({path:path.join(output,'assistant-connected-ready.png'),fullPage:true});
 await retarget(page);await review.locator('#report').waitFor();await unsupported.close();await noForm.close();
 await review.setViewportSize({width:320,height:640});assert.equal(await review.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);await review.screenshot({path:path.join(output,'assistant-detected-320.png'),fullPage:true});await review.setViewportSize({width:480,height:800});
 const replayUrl=await review.evaluate(()=>window.__pairingUrl),replay=await context.newPage();await replay.goto(replayUrl);await replay.getByRole('checkbox',{name:/Allow this extension session/}).check();await replay.getByRole('button',{name:'Connect this session',exact:true}).click();await replay.getByText(/extension disconnected/i).waitFor();assert.match(await review.locator('#connection-status').textContent(),/Connected/);await replay.close();
 // Delay only the owned test's actual fill call so its real pending state can be captured deterministically.
 await review.evaluate(()=>{const execute=chrome.scripting.executeScript;chrome.scripting.executeScript=async options=>{if(options.args?.[0]?.mode==='fill')await new Promise(resolve=>setTimeout(resolve,900));return execute.call(chrome.scripting,options);};});
 const filling=review.locator('#controls[data-state=filling]').waitFor();await review.locator('#fill').click();await filling;assert.equal(await review.locator('#controls').evaluate(fieldset=>fieldset.disabled),true);assert.equal(await review.locator('#fill').isDisabled(),true);assert.equal(await review.locator('#busy').isVisible(),true);await review.screenshot({path:path.join(output,'assistant-filling.png'),fullPage:true});
 await review.locator('#outcome').waitFor();assert.equal(await page.locator('#email').inputValue(),'asha@example.test');assert.equal(await page.locator('#first_name').inputValue(),'Asha');assert.equal(await page.locator('#question_notice').inputValue(),'');assert.equal(await page.locator('#question_sponsor').inputValue(),'');assert.equal(await page.locator('input[type=file]').evaluate(input=>input.files.length),0);
 assert.equal(await review.locator('#controls').getAttribute('data-state'),'review');assert.match(await review.locator('#outcome-attention').textContent(),/4 skipped/);assert.match(await review.locator('#description').textContent(),/not been submitted/);
 let activity=[];for(let n=0;n<30;n++){activity=await(await context.request.get(api+'/browser-autofill/exports',{headers})).json();if(activity[0]?.state==='BROWSER_REPORTED')break;await new Promise(resolve=>setTimeout(resolve,200));}assert.equal(activity[0].state,'BROWSER_REPORTED');assert.ok(activity[0].filledFields>0);assert.equal((await(await context.request.get(api+'/applications',{headers})).json()).length,0);assert.equal(fixturePosts,0);
 await review.screenshot({path:path.join(output,'connected-extension-result.png'),fullPage:true});await page.screenshot({path:path.join(output,'connected-employer-filled.png'),fullPage:true});await portal.close();await review.locator('#candidate').waitFor({state:'hidden'});assert.equal(await review.locator('#fill').isDisabled(),true);assert.equal(await page.locator('#email').inputValue(),'asha@example.test');const video=review.video();await review.close();if(video)await video.saveAs(path.join(output,'connected-autofill.webm'));await page.close();
 } finally {const removed=await context.request.post(api+'/account/delete',{headers,data:{password:'Connected-Fixture-Password1',confirmation:'DELETE MY ACCOUNT'}});assert.equal(removed.status(),204);}
});
