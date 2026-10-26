import {Page,expect} from '@playwright/test';
export async function resumeStep(page:Page,step:number){
  const workflow=page.getByRole('navigation',{name:'Resume workflow'});
  if(await workflow.getAttribute('data-active-stage')!==String(step))await workflow.getByRole('link').nth(step).click();
  await expect(workflow).toHaveAttribute('data-active-stage',String(step));
  await expect(page.locator(['#resume-original','#resume-job','#resume-review','#resume-export'][step])).toBeVisible();
}
