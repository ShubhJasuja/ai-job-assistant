import {test,expect} from '@playwright/test';
import {randomUUID} from 'node:crypto';
const api='http://127.0.0.1:8080/api/v1';

test('notification preferences explain unavailable delivery and preserve choices across a failed save',async({page})=>{
  const registration=await page.request.post(`${api}/auth/register`,{data:{email:`notification-${randomUUID()}@example.test`,password:'Notification-Fixture-Password1',name:'Notification fixture'}});expect(registration.ok()).toBeTruthy();const token=(await registration.json()).accessToken;
  await page.addInitScript(value=>{if(!sessionStorage.getItem('notification-fixture')){localStorage.setItem('jwt_token',value);sessionStorage.setItem('notification-fixture','1');}},token);await page.goto('/#Saved%20searches');
  const panel=page.getByRole('region',{name:'Email notification preferences',exact:true});await expect(panel.getByText(/Email delivery is not configured/)).toBeVisible();await panel.getByText('Email delivery preferences',{exact:true}).click();await expect(panel.getByLabel('Job digest frequency')).toHaveValue('OFF');
  await panel.getByLabel('Reminder time zone').fill('Asia/Kolkata');await panel.getByLabel('Include daily follow-up and personal reminders',{exact:true}).check();let fail=true;
  await page.route('**/notifications/preferences',route=>route.request().method()==='PUT'&&fail?(fail=false,route.fulfill({status:503,json:{message:'Owned preference outage'}})):route.continue());await panel.getByRole('button',{name:'Save delivery preferences'}).click();await expect(panel.getByRole('alert')).toContainText('Owned preference outage');await expect(panel.getByLabel('Reminder time zone')).toHaveValue('Asia/Kolkata');
  await panel.getByRole('button',{name:'Save delivery preferences'}).click();await expect(panel.getByRole('status').filter({hasText:'Email notifications are off.'})).toBeVisible();await page.reload();await panel.getByText('Email delivery preferences',{exact:true}).click();await expect(panel.getByLabel('Reminder time zone')).toHaveValue('Asia/Kolkata');await expect(panel.getByLabel('Include daily follow-up and personal reminders',{exact:true})).toBeChecked();
  await page.setViewportSize({width:390,height:844});expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBeTruthy();await page.screenshot({path:'../target/notification-preferences-mobile.png',fullPage:true});
});
