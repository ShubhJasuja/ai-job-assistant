import {resumeStep} from "./resume-flow";
import { test, expect } from "./fixture-test";
import { randomUUID } from "node:crypto";
const api = (process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';

test("landing works with keyboard, reduced motion, and mobile without horizontal overflow", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/");
  await expect(
    page.getByRole("heading", {
      name: "Your next opportunity. A clearer path to it.",
    }),
  ).toBeVisible();
  await page.getByRole("button", { name: /Tailor 02|02 Tailor/ }).click();
  await expect(page.locator(".preview-caption")).toContainText(
    "Start with your experience",
  );
  await page.screenshot({
    path: "../target/redesign-landing-desktop.png",
    fullPage: true,
  });
  await page.screenshot({ path: "../target/redesign-hero.png" });
  await page.setViewportSize({ width: 390, height: 844 });
  await expect
    .poll(() =>
      page.evaluate(
        () => document.documentElement.scrollWidth <= window.innerWidth,
      ),
    )
    .toBe(true);
  await page.screenshot({
    path: "../target/redesign-landing-mobile.png",
    fullPage: true,
  });
  await page
    .getByRole("button", { name: "Discover opportunities" })
    .first()
    .focus();
  await page.keyboard.press("Enter");
  await expect(
    page.getByRole("combobox", {
      name: "Search jobs by role, technology, or company",
    }),
  ).toBeVisible();
  await expect(page).toHaveURL(/Discover%20jobs/);
  await page.goBack();
  await expect(page.locator(".landing")).toBeVisible();
});

test("resume tour persists dismissal; mobile comparison and restore preserve original data", async ({
  page,
  request,
}) => {
  const registered = await request.post(`${api}/auth/register`, {
    data: {
      email: `design-${randomUUID()}@example.test`,
      password: "Design-Test-Password1",
      name: "Design Tester",
    },
  });
  expect(registered.ok()).toBeTruthy();
  const token = (await registered.json()).accessToken;
  await page.addInitScript((t) => localStorage.setItem("jwt_token", t), token);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/#Resumes");
  await expect(
    page.getByRole("navigation", { name: "Resume workflow" }),
  ).toHaveAttribute("data-active-stage", "0");
  const tour = page.getByRole("dialog", { name: "Start with your original" });
  await expect(tour).toBeVisible();
  await tour.getByRole("button", { name: "Next", exact: true }).click();
  await expect(
    page.getByRole("dialog", { name: "Bring the job description" }),
  ).toBeVisible();
  await page.keyboard.press("Escape");
  await page.reload();
  await expect(page.locator(".tour-card")).toHaveCount(0);
  await page.getByRole("button", { name: "Replay tour" }).click();
  await expect(page.locator(".tour-card")).toBeVisible();
  await page.getByRole("button", { name: "Skip tour", exact: true }).click();
  const original =
    "Design Tester\nExperience\n- Created Java services and project documentation.\n- Worked on Java services.";
  const transfer = await page.evaluateHandle((text) => {
    const data = new DataTransfer();
    data.items.add(
      new File([text], "Design original.txt", { type: "text/plain" }),
    );
    return data;
  }, original);
  await page
    .locator(".resume-upload")
    .dispatchEvent("drop", { dataTransfer: transfer });
  await transfer.dispose();
  await expect(
    page.getByText(
      "Imported and saved as an original resume. Review the extracted text before tailoring.",
    ),
  ).toBeVisible();
  await resumeStep(page,1);
  await page
    .getByLabel("Job description", { exact: true })
    .fill(
      "Required: Java services and project documentation. Maintain project documentation and support service development.",
    );
  await expect(
    page.getByRole("navigation", { name: "Resume workflow" }),
  ).toHaveAttribute("data-active-stage", "1");
  await resumeStep(page,1);
  await page.getByLabel("Version title").fill("Design review");
  await resumeStep(page,1);
  await page.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^Local refinement/}).check();
  await page
    .getByRole("button", { name: "Create tailored draft", exact: true })
    .click();
  await expect(page.getByLabel("Review individual changes")).toBeVisible();
  await expect(
    page.getByRole("navigation", { name: "Resume workflow" }),
  ).toHaveAttribute("data-active-stage", "2");
  await page.screenshot({
    path: "../target/redesign-resume-desktop.png",
    fullPage: true,
  });
  await page.setViewportSize({ width: 390, height: 844 });
  await expect(
    page.getByLabel("Proposed version", { exact: true }),
  ).toBeVisible();
  await expect(
    page.getByLabel("Original resume", { exact: true }),
  ).toBeHidden();
  await page.getByRole("button", { name: "Original", exact: true }).click();
  await expect(page.getByLabel("Original resume", { exact: true })).toHaveValue(
    original,
  );
  await expect(
    page.getByLabel("Proposed version", { exact: true }),
  ).toBeHidden();
  await page.getByRole("button", { name: "Tailored", exact: true }).click();
  await expect
    .poll(() =>
      page.evaluate(
        () => document.documentElement.scrollWidth <= window.innerWidth,
      ),
    )
    .toBe(true);
  await page.screenshot({
    path: "../target/redesign-resume-mobile.png",
    fullPage: true,
  });
  await page
    .getByRole("button", { name: "Restore original wording", exact: true })
    .click();
  await expect(
    page.getByRole("button", { name: "Save draft version", exact: true }),
  ).toBeEnabled();
  await expect(
    page.getByRole("button", { name: "Export text", exact: true }),
  ).toHaveCount(0);
  await page
    .getByRole("button", { name: "Save draft version", exact: true })
    .click();
  await expect(
    page.getByText("Draft saved. Review this version before approving."),
  ).toBeVisible();
  await page
    .getByRole("button", { name: "I reviewed this version — approve" })
    .click();
  await expect(
    page.getByRole("navigation", { name: "Resume workflow" }),
  ).toHaveAttribute("data-active-stage", "2");
  await page.getByRole("button",{name:"Continue to Export →"}).click();
  await expect(page.getByRole("navigation",{name:"Resume workflow"})).toHaveAttribute("data-active-stage","3");
  const originals = await request.get(`${api}/resumes`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  expect((await originals.json())[0].content).toBe(original);
});

test("workspace pages retain distinct workflows at desktop and mobile sizes", async ({
  page,
  request,
}) => {
  const registered = await request.post(`${api}/auth/register`, {
    data: {
      email: `pages-${randomUUID()}@example.test`,
      password: "Design-Test-Password1",
      name: "Workspace Preview",
    },
  });
  expect(registered.ok()).toBeTruthy();
  const token = (await registered.json()).accessToken;
  await page.addInitScript((t) => localStorage.setItem("jwt_token", t), token);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/#Overview");
  await expect(
    page.getByRole("heading", {
      name: "Welcome back, Workspace.",
    }),
  ).toBeVisible();
  await expect(
    page.getByText("Your next actions", { exact: true }),
  ).toBeVisible();
  await page.screenshot({
    path: "../target/redesign-dashboard-desktop.png",
    fullPage: true,
  });
  await page.getByRole("navigation",{name:"Product navigation"}).locator("summary").click();
  for (const view of [
    "Applications",
    "Cover letters",
    "Interview prep",
    "Saved searches",
    "Profile",
    "Settings",
  ]) {
    await page.getByRole("button", { name: view, exact: true }).click();
    await expect(page.locator(".workspace-heading h1")).toHaveText(view);
    await expect(page.locator(".workspace-loading")).toHaveCount(0);
    await page.setViewportSize({ width: 390, height: 844 });
    await expect
      .poll(() =>
        page.evaluate(
          () => document.documentElement.scrollWidth <= window.innerWidth,
        ),
      )
      .toBe(true);
    if (view === "Applications") {
      await expect(page.getByRole('heading', {name:'Your next opportunity starts here'})).toBeVisible();
      await expect(page.getByRole('button',{name:'List',exact:true})).toHaveCount(0);
      await expect(page.getByRole('button',{name:'Discover roles →',exact:true})).toBeVisible();
    }
    await page.setViewportSize({ width: 1440, height: 1000 });
  }
  await page
    .getByRole("button", { name: "Discover jobs", exact: true })
    .click();
  await page.getByRole("button", { name: /Show filters/ }).click();
  await expect(page.getByRole('combobox',{name:'Filter by company'})).toBeVisible();
  await page.getByRole("button", { name: /Hide filters/ }).click();
  await expect(
    page.getByRole("combobox", { name: "Filter by company" }),
  ).toBeHidden();
  await page.getByRole("button", { name: /Show filters/ }).click();
  await expect(
    page.getByRole("combobox", { name: "Filter by company" }),
  ).toBeVisible();
  await page.screenshot({
    path: "../target/redesign-discovery-desktop.png",
    fullPage: true,
  });
});
