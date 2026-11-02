import {test,expect,Page} from '@playwright/test';
import {randomUUID} from 'node:crypto';
import {readFile} from 'node:fs/promises';
const root='http://127.0.0.1:8080/api/v1';
async function account(page:Page){
  const email=`lifecycle-${randomUUID()}@example.test`,password='Lifecycle-Fixture-Password1';
  const response=await page.request.post(`${root}/auth/register`,{data:{email,password,name:'Lifecycle fixture'}});expect(response.ok()).toBeTruthy();
  const token=(await response.json()).accessToken as string;await page.addInitScript(t=>localStorage.setItem('jwt_token',t),token);return {token,email,password};
}
test('Settings downloads a private ZIP and deletes only the reauthenticated fixture account',async({page,request})=>{
  const owner=await account(page);
  const otherResponse=await request.post(`${root}/auth/register`,{data:{email:`untouched-${randomUUID()}@example.test`,password:owner.password,name:'Untouched fixture'}});expect(otherResponse.ok()).toBeTruthy();const otherToken=(await otherResponse.json()).accessToken as string;
  await page.goto('/#Settings');await expect(page.getByRole('heading',{name:'Settings',exact:true})).toBeVisible();
  await page.evaluate(email=>localStorage.setItem('pathwise.resume-tour.v1.'+email,'seen'),owner.email);
  const exportPanel=page.locator('.account-export');await exportPanel.getByText('Download an encrypted copy',{exact:true}).click();await exportPanel.getByLabel('Export passphrase',{exact:true}).fill('Private archive passphrase 2026');
  await exportPanel.getByLabel('Confirm export passphrase',{exact:true}).fill('Private archive passphrase 2026');
  const pending=page.waitForEvent('download');await exportPanel.getByRole('button',{name:'Encrypt and download my data',exact:true}).click();const download=await pending;
  expect(download.suggestedFilename()).toBe('pathwise-account.pathwise.enc');const file=await download.path();expect(file).toBeTruthy();const encrypted=await readFile(file!);
  expect(encrypted.subarray(0,23).toString()).toBe('PATHWISE-ACCOUNT-EXPORT');
  await exportPanel.getByLabel('Encrypted Pathwise archive',{exact:true}).setInputFiles(file!);
  await exportPanel.getByLabel('Archive passphrase',{exact:true}).fill('Incorrect archive passphrase');
  await exportPanel.getByRole('button',{name:'Decrypt and download ZIP',exact:true}).click();
  await expect(page.getByRole('alert')).toContainText('Check the passphrase and file');
  await exportPanel.getByLabel('Archive passphrase',{exact:true}).fill('Private archive passphrase 2026');
  const decryptedPromise=page.waitForEvent('download');await exportPanel.getByRole('button',{name:'Decrypt and download ZIP',exact:true}).click();const decrypted=await decryptedPromise;
  expect(decrypted.suggestedFilename()).toBe('pathwise-account.zip');const zipPath=await decrypted.path();expect(zipPath).toBeTruthy();const zip=await readFile(zipPath!);
  expect(zip.readUInt32LE(0)).toBe(0x04034b50);expect(zip.lastIndexOf(Buffer.from([0x50,0x4b,0x05,0x06]))).toBeGreaterThan(0);
  await page.getByText('Delete my account',{exact:true}).click();await page.getByLabel('Current password',{exact:true}).last().fill('wrong-password');await page.getByLabel('Type DELETE MY ACCOUNT',{exact:true}).fill('DELETE MY ACCOUNT');
  await page.getByRole('button',{name:'Permanently delete account',exact:true}).click();await expect(page.getByRole('alert').filter({hasText:'Current password is incorrect.'})).toBeVisible();
  await page.getByLabel('Current password',{exact:true}).last().fill(owner.password);await page.getByRole('button',{name:'Permanently delete account',exact:true}).click();
  await expect(page.getByRole('button',{name:'Sign in ↗',exact:true})).toBeVisible();
  expect(await page.evaluate(email=>localStorage.getItem('pathwise.resume-tour.v1.'+email),owner.email)).toBeNull();
  expect((await request.get(`${root}/profile`,{headers:{Authorization:`Bearer ${owner.token}`}})).status()).toBe(401);
  expect((await request.get(`${root}/profile`,{headers:{Authorization:`Bearer ${otherToken}`}})).status()).toBe(200);
});
test('Settings password change requires the current password and signs out old sessions',async({page,request})=>{
  const owner=await account(page);await page.goto('/#Settings');await page.getByText('Change password',{exact:true}).click();
  const section=page.locator('.account-security').filter({has:page.getByRole('heading',{name:'Email & password',exact:true})});
  await section.getByLabel('Current password',{exact:true}).fill(owner.password);await section.getByLabel('New password',{exact:true}).fill('Updated-Lifecycle-Password2');await section.getByLabel('Confirm new password',{exact:true}).fill('Updated-Lifecycle-Password2');
  await section.getByRole('button',{name:'Update password',exact:true}).click();await expect(page.getByRole('dialog',{name:'Welcome back',exact:true})).toBeVisible();
  await expect(page.getByText('Your password was updated. Sign in again.',{exact:true})).toBeVisible();
  expect((await request.get(`${root}/profile`,{headers:{Authorization:`Bearer ${owner.token}`}})).status()).toBe(401);
  const login=await request.post(`${root}/auth/login`,{data:{email:owner.email,password:'Updated-Lifecycle-Password2'}});expect(login.ok()).toBeTruthy();
});
test('forgot password exposes the real configured capability and retains a route back',async({page})=>{
  await page.goto('/');await page.getByRole('button',{name:'Sign in ↗',exact:true}).click();await page.getByRole('link',{name:'Forgot password?',exact:true}).click();
  await expect(page.getByRole('heading',{name:'Reset your password',exact:true})).toBeVisible();
  const capability=await (await page.request.get(`${root}/auth/capabilities`)).json();
  if(!capability.accountEmail){await expect(page.getByRole('button',{name:'Send reset link',exact:true})).toBeDisabled();await expect(page.getByText(/Email recovery is not configured by the site owner yet/)).toBeVisible();}
  await page.getByRole('link',{name:'Back to Pathwise',exact:true}).click();await expect(page.getByRole('button',{name:'Sign in ↗',exact:true})).toBeVisible();
});
