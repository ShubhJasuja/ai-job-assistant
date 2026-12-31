import {Page} from '@playwright/test';

export async function openDiscoveryFilters(page:Page) {
  const toggle=page.getByRole('button',{name:/^(Show|Hide) filters/});
  if(await toggle.getAttribute('aria-expanded')==='false')await toggle.click();
}
