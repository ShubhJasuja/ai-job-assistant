import {chromium} from '@playwright/test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';

const origin=process.env.TLS_SMOKE_BASE_URL;
assert(origin?.startsWith('https://localhost:'),'Use only the owned loopback TLS fixture.');
const browser=await chromium.launch();
try{
  // The fixture has an isolated local CA. No machine trust store is modified.
  const context=await browser.newContext({ignoreHTTPSErrors:true});const page=await context.newPage();
  const errors=[];page.on('pageerror',error=>errors.push(error.message));
  page.on('console',message=>{if(message.type()==='error'&&/Content Security Policy|violates.*policy/i.test(message.text()))errors.push(message.text());});
  await page.goto(origin);await page.getByRole('button',{name:'Sign in ↗',exact:true}).click();
  await page.getByRole('button',{name:'Create an account',exact:true}).click();
  await page.getByLabel('Full name',{exact:true}).fill('TLS fixture');await page.getByLabel('Target role',{exact:true}).fill('Operations analyst');await page.getByLabel('Preferred location',{exact:true}).fill('India');
  await page.getByLabel('Email address',{exact:true}).fill(`tls-${randomUUID()}@example.test`);
  await page.getByLabel('Password',{exact:true}).fill('TLS-Fixture-Password1');await page.getByLabel('Confirm password',{exact:true}).fill('TLS-Fixture-Password1');
  await page.getByRole('button',{name:/^Create account/}).click();await page.getByRole('dialog',{name:'Create your space',exact:true}).waitFor({state:'hidden'});
  await page.goto(`${origin}/#Settings`);await page.getByRole('heading',{name:'Settings',exact:true}).waitFor();
  const before=(await context.cookies()).find(cookie=>cookie.name==='pathwise_refresh');assert(before?.secure&&before.httpOnly&&before.sameSite==='Strict');
  const status=await page.evaluate(async()=>{const response=await fetch('/api/v1/auth/refresh',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'});return response.status;});assert.equal(status,200);
  const after=(await context.cookies()).find(cookie=>cookie.name==='pathwise_refresh');assert(after&&after.value!==before.value,'The real browser cookie must rotate over TLS.');
  assert.equal((await context.request.get(`${origin}/actuator/health/readiness`)).status(),200);
  const headers=(await context.request.get(origin)).headers();assert(headers['content-security-policy']?.includes("script-src 'self'"));assert(headers['strict-transport-security']);
  await page.screenshot({path:'../target/production-tls-settings.png',fullPage:true});assert.deepEqual(errors,[]);
  await page.goto(`${origin}/#Resumes`);await page.getByRole('heading',{name:'Resume studio',exact:true}).waitFor();
  await page.getByRole('button',{name:'Skip tour',exact:true}).click();await page.getByRole('button',{name:'Build a resume',exact:true}).click();
  await page.getByLabel('Full name',{exact:true}).fill('TLS fixture');await page.getByLabel('Professional headline').fill('Operations coordinator');await page.getByLabel('Summary content',{exact:true}).fill('Prepared supplier reports and reconciled invoices.');
  await page.getByText('All changes saved',{exact:true}).waitFor();await page.getByRole('button',{name:'Preview PDF',exact:true}).click();const viewer=page.getByRole('region',{name:'Saved structured resume PDF',exact:true});await viewer.locator('canvas').waitFor();await page.waitForFunction(()=>document.querySelector('[aria-label="Saved structured resume PDF"]')?.getAttribute('data-pdf-rendered')==='true');
  const ink=await viewer.locator('canvas').evaluate(canvas=>{const pixels=canvas.getContext('2d').getImageData(0,0,canvas.width,canvas.height).data;let total=0;for(let i=0;i<pixels.length;i+=16)if(pixels[i]<180&&pixels[i+1]<180&&pixels[i+2]<180&&pixels[i+3]>0)total++;return total;});assert(ink>50,'The PDF preview must contain rendered text pixels.');
  const downloadPromise=page.waitForEvent('download');await page.getByRole('button',{name:'Download PDF',exact:true}).click();const stream=await (await downloadPromise).createReadStream();const chunks=[];for await(const chunk of stream)chunks.push(chunk);assert.equal(Buffer.concat(chunks).subarray(0,5).toString(),'%PDF-');
  await page.screenshot({path:'../target/production-tls-resume.png',fullPage:true});assert.deepEqual(errors,[]);
  await page.getByRole('button',{name:'← Resume library',exact:true}).click();await page.goto(`${origin}/#Settings`);await page.getByRole('heading',{name:'Settings',exact:true}).waitFor();
  await page.getByRole('button',{name:'Sign out',exact:true}).click();await page.getByRole('button',{name:'Sign in ↗',exact:true}).waitFor();
  assert(!(await context.cookies()).some(cookie=>cookie.name==='pathwise_refresh'));
  console.log('Owned HTTPS browser passed: registration, private settings, Secure HttpOnly cookie rotation, readiness, security headers, structured autosave/PDF preview/download, no page/CSP errors and confirmed sign-out. Public CA/DNS staging remains an owner deployment gate.');
}finally{await browser.close();}
