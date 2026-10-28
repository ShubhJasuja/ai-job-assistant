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
  await page.getByRole('button',{name:'Sign out',exact:true}).click();await page.getByRole('button',{name:'Sign in ↗',exact:true}).waitFor();
  assert(!(await context.cookies()).some(cookie=>cookie.name==='pathwise_refresh'));
  console.log('Owned HTTPS browser passed: registration, private settings, Secure HttpOnly cookie rotation, readiness, security headers, no page errors and confirmed sign-out. Public CA/DNS staging remains an owner deployment gate.');
}finally{await browser.close();}
