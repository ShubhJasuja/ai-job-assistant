import { test, expect, Page } from "@playwright/test";
import { mkdir, writeFile } from "node:fs/promises";

async function inspectHero(page: Page, reveal = false) {
  const line = page.getByTestId("hero-line-1");
  await line.waitFor({ state: "attached" });
  if (reveal) expect(await line.evaluate(el => Number(getComputedStyle(el).opacity))).toBeLessThan(1);
  await expect
    .poll(() => line.evaluate((el) => Number(getComputedStyle(el).opacity)))
    .toBeGreaterThan(0.99);
  await expect(page.getByTestId("hero-line-2")).toHaveCSS("opacity", "1");
}

test.use({
  viewport: { width: 1440, height: 1000 },
  video: { mode: "on", size: { width: 1440, height: 1000 } },
  reducedMotion: "no-preference",
});
test.describe("Cinematic motion evidence", () => {
  test("hero is masked and staggered on load, refresh and return navigation", async ({
    page,
  }) => {
    const errors: string[] = [];
    page.on("pageerror", (e) => errors.push(e.message));
    const catalogRequests: string[] = [];
    page.on('request', request => { if(request.url().includes('/api/v1/jobs/search')) catalogRequests.push(request.url()); });
    await page.addInitScript(() => {
      const frames: {
        time: number;
        first: number;
        second: number;
        y: string;
      }[] = [];
      const shifts: number[] = [];
      const longTasks: number[] = [];
      new PerformanceObserver((list) => {
        for (const entry of list.getEntries()) {
          const shift = entry as PerformanceEntry & {
            hadRecentInput: boolean;
            value: number;
          };
          if (!shift.hadRecentInput) shifts.push(shift.value);
        }
      }).observe({ type: "layout-shift", buffered: true });
      new PerformanceObserver((list) => {
        for (const entry of list.getEntries()) longTasks.push(entry.duration);
      }).observe({ type: "longtask", buffered: true });
      let start = 0;
      function tick(time: number) {
        const first = document.querySelector('[data-testid="hero-line-1"]');
        const second = document.querySelector('[data-testid="hero-line-2"]');
        if (first && second) {
          if (!start) start = time;
          frames.push({
            time: time - start,
            first: Number(getComputedStyle(first).opacity),
            second: Number(getComputedStyle(second).opacity),
            y: getComputedStyle(first).transform,
          });
        }
        // Keep the settled frame even when video capture/main-thread contention
        // delays the final callback beyond the nominal choreography window.
        const last=frames.at(-1);
        const settled=last?.first===1&&last?.second===1;
        if (!start || time - start < 1800 || (!settled&&time-start<5000)) requestAnimationFrame(tick);
      }
      requestAnimationFrame(tick);
      Object.assign(window, { motionEvidence: { frames, shifts, longTasks } });
    });
    await page.goto("/");
    await page.getByTestId("hero-line-1").waitFor({ state: "attached" });
    await page.screenshot({ path: "../target/motion-hero-start.png" });
    await inspectHero(page);
    await page.waitForTimeout(1600); // Deliberately record the complete 1.4s timeline and settled state.
    const evidence = await page.evaluate(
      () =>
        (
          window as unknown as {
            motionEvidence: {
              frames: {
                time: number;
                first: number;
                second: number;
                y: string;
              }[];
              shifts: number[];
              longTasks: number[];
            };
          }
        ).motionEvidence,
    );
    expect(evidence.frames.some((f) => f.first < 0.3)).toBe(true);
    expect(
      evidence.frames.some((f) => f.first > 0.2 && f.second < f.first - 0.1),
    ).toBe(true);
    expect(evidence.frames.at(-1)?.first).toBe(1);
    await mkdir("../target/motion-video", { recursive: true });
    await writeFile(
      "../target/motion-performance.json",
      JSON.stringify(evidence, null, 2),
    );
    await page.screenshot({ path: "../target/motion-hero-settled.png" });
    await page.reload({ waitUntil: "domcontentloaded" });
    await inspectHero(page, true);
    expect(catalogRequests).toHaveLength(0);
    const catalogResponse=page.waitForResponse(response => response.url().includes('/api/v1/jobs/search'));
    await page
      .getByRole("button", { name: "Discover opportunities" })
      .first()
      .click();
    expect((await catalogResponse).ok()).toBe(true);
    await expect(
      page.getByRole("combobox", {
        name: "Search jobs by role, technology, or company",
      }),
    ).toBeVisible();
    await page.goBack();
    await inspectHero(page, true);
    await expect(page.locator(".career-preview")).toBeVisible();
    expect(errors).toEqual([]);
    await page.waitForTimeout(1200);
    const video = page.video();
    await page.close();
    await video?.saveAs("../target/motion-video/pathwise-hero.webm");
  });
  test("scroll path reverses and interactive demos animate without real application actions", async ({
    page,
  }) => {
    const errors: string[] = [];
    page.on("pageerror", (e) => errors.push(e.message));
    await page.goto("/");
    await inspectHero(page);
    const story = page.locator(".career-story");
    const bounds = await story.evaluate((el) => ({
      top: el.getBoundingClientRect().top + window.scrollY,
      height: el.clientHeight,
    }));
    await page.evaluate((y) => window.scrollTo(0, y), bounds.top - 500);
    await expect(story).toHaveAttribute("data-active-stage", "0");
    const path = page.getByTestId("career-path");
    const before = await path.getAttribute("stroke-dasharray");
    for (let i = 0; i < 5; i++) {
      await page.mouse.wheel(0, 300);
      await page.waitForTimeout(350);
    }
    await expect
      .poll(() => story.getAttribute("data-active-stage"))
      .not.toBe("0");
    expect(await path.getAttribute("stroke-dasharray")).not.toBe(before);
    const sticky = await page.locator('.story-sticky').boundingBox();
    expect(sticky).not.toBeNull();
    expect(sticky!.y).toBeGreaterThanOrEqual(0);
    expect(sticky!.y).toBeLessThan(150);
    await page.screenshot({path:'../target/motion-story-desktop.png'});
    await page.evaluate((y) => window.scrollTo(0, y), bounds.top - 500);
    await expect(story).toHaveAttribute("data-active-stage", "0");
    await page.locator(".discovery-demo").scrollIntoViewIfNeeded();
    await page
      .getByRole("button", { name: /Product engineer.*Studio Example/ })
      .click();
    await expect(
      page.getByRole("heading", { name: "Why this role may fit" }),
    ).toBeVisible();
    await page.waitForTimeout(700);
    await page.getByRole("button", { name: "Reveal wording change" }).click();
    await expect(page.locator(".edited-sample")).toHaveText(
      "Maintained project documentation.",
    );
    await page.waitForTimeout(700);
    await page.getByRole("button", { name: "Move example card" }).click();
    await expect(page.locator(".demo-status")).toHaveText("Applied");
    await page.waitForTimeout(700);
    await page.getByRole("button", { name: "Move example card" }).click();
    await expect(page.locator(".demo-status")).toHaveText("Interviewing");
    await page.locator(".trust-section").scrollIntoViewIfNeeded();
    await page.waitForTimeout(700);
    await page.locator(".final-cta").scrollIntoViewIfNeeded();
    expect(errors).toEqual([]);
    const video = page.video();
    await page.close();
    await video?.saveAs("../target/motion-video/pathwise-scroll-story.webm");
  });
});

test("mobile and reduced-motion retain visible text, controls, and static complete path", async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.goto("/");
  await inspectHero(page);
  await expect(page.getByTestId("hero-line-1")).toHaveCSS("transform", "none");
  await expect
    .poll(() =>
      page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    )
    .toBe(true);
  await page.locator(".career-story").scrollIntoViewIfNeeded();
  await expect(page.locator(".story-sticky")).toHaveCSS("position", "static");
  await expect(page.getByTestId("career-path")).toHaveCSS("stroke-dasharray", "none");
  await page.screenshot({ path: "../target/motion-mobile-reduced.png" });
  await page.getByRole("button", { name: "Reveal wording change" }).click();
  await expect(page.locator(".edited-sample")).toBeVisible();
  await page.getByRole("button", { name: "Move example card" }).click();
  await expect(page.locator(".demo-status")).toHaveText("Applied");
});
