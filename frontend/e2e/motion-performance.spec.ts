import { test, expect } from '@playwright/test';
import { writeFile } from 'node:fs/promises';

test.use({ video: 'off', reducedMotion: 'no-preference', viewport: { width: 1440, height: 1000 } });
test('measure hero frame cadence without screenshot or video overhead', async ({ page }) => {
  await page.addInitScript(() => {
    const frames: number[] = []; const shifts: number[] = [];
    new PerformanceObserver(list => { for (const entry of list.getEntries()) { const e = entry as PerformanceEntry & { hadRecentInput: boolean; value: number }; if (!e.hadRecentInput) shifts.push(e.value); } }).observe({ type: 'layout-shift', buffered: true });
    let start = 0;
    function tick(t: number) {
      if (document.querySelector('[data-testid="hero-line-1"]')) { if (!start) start = t; frames.push(t-start); }
      if (!start || t-start < 1800) requestAnimationFrame(tick);
    }
    Object.assign(window, { cadence: { frames, shifts } }); requestAnimationFrame(tick);
  });
  await page.goto('/');
  await expect.poll(() => page.evaluate(() => (window as unknown as { cadence: { frames: number[] } }).cadence.frames.at(-1) || 0)).toBeGreaterThanOrEqual(1800);
  const data = await page.evaluate(() => (window as unknown as { cadence: { frames: number[]; shifts: number[] } }).cadence);
  const intervals = data.frames.slice(1).map((t,i)=>t-data.frames[i]).sort((a,b)=>a-b);
  await expect(page.getByTestId('hero-line-2')).toHaveCSS('opacity','1');
  await page.goto('about:blank');
  const control = await page.evaluate(() => new Promise<number[]>(resolve => {
    const times:number[]=[]; let start=0;
    function frame(t:number){if(!start)start=t;times.push(t-start);if(t-start<1800)requestAnimationFrame(frame);else resolve(times);}
    requestAnimationFrame(frame);
  }));
  const controlIntervals=control.slice(1).map((t,i)=>t-control[i]).sort((a,b)=>a-b);
  await writeFile('../target/motion-cadence.json', JSON.stringify({ frames:data.frames.length, medianMs:intervals[Math.floor(intervals.length/2)], p95Ms:intervals[Math.floor(intervals.length*.95)], maxMs:intervals.at(-1), cls:data.shifts.reduce((a,b)=>a+b,0), blankControlMedianMs:controlIntervals[Math.floor(controlIntervals.length/2)] },null,2));
});
