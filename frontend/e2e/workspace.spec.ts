import { randomUUID } from "node:crypto";
import { expect, test } from "./fixture-test";
const base = (process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';

test("workspace persists resumes, applications, searches, letters and interview answers", async ({
  page,
  request,
}) => {
  const suffix = randomUUID();
  const registered = await request.post(`${base}/auth/register`, {
    data: {
      email: `workspace-${suffix}@example.test`,
      password: "Workspace-test-Password1",
      name: "Workspace Tester",
      preferredRole: "Java engineer",
      location: "Remote",
    },
  });
  expect(registered.ok()).toBeTruthy();
  const token = (await registered.json()).accessToken;
  const headers = { Authorization: `Bearer ${token}` };
  await page.addInitScript((t) => localStorage.setItem("jwt_token", t), token);
  await page.goto("/#Discover%20jobs");
  await page.getByRole("navigation",{name:"Main navigation"}).getByRole("button", { name: "Resume Studio", exact: true }).click();
  const tour = page.getByRole("button", { name: "Skip tour", exact: true });
  if (await tour.isVisible()) await tour.click();
  await page
    .getByLabel("Document title", { exact: true })
    .fill("Verified resume");
  await page
    .getByLabel("Resume content", { exact: true })
    .fill("Workspace Tester\nJava engineer\nBuilt reliable services.");
  await page.getByRole("button", { name: "Save resume", exact: true }).click();
  await expect(
    page.getByText("Base resume saved.", { exact: true }),
  ).toBeVisible();
  await page.reload();
  await page.locator(".resume-library .document-row").filter({hasText:"Verified resume"}).click();
  await expect(page.getByLabel("Resume content", { exact: true })).toHaveValue(
    /Java engineer/,
  );
  const created = await request.post(`${base}/workspace/items`, {
    headers,
    data: {
      kind: "COVER_LETTER",
      title: "Private draft",
      content: "Truthful experience",
    },
  });
  const item = await created.json();
  expect(created.ok()).toBeTruthy();
  expect(
    (
      await request.post(`${base}/workspace/items/${item.id}/approve`, {
        headers,
        data: { content: "Stale" },
      })
    ).status(),
  ).toBe(409);
  expect(
    (
      await request.post(`${base}/workspace/items/${item.id}/approve`, {
        headers,
        data: { content: item.content },
      })
    ).ok(),
  ).toBeTruthy();
  const another = await request.post(`${base}/auth/register`, {
    data: {
      email: `other-${suffix}@example.test`,
      password: "Workspace-test-Password1",
    },
  });
  const otherToken = (await another.json()).accessToken;
  expect(
    (
      await request.delete(`${base}/workspace/items/${item.id}`, {
        headers: { Authorization: `Bearer ${otherToken}` },
      })
    ).status(),
  ).toBe(404);
  const job = (await (await request.get(`${base}/jobs/search?limit=1`)).json())
    .items[0];
  const application = await request.post(
    `${base}/applications?jobId=${job.id}`,
    { headers },
  );
  expect(application.ok()).toBeTruthy();
  const applicationId = (await application.json()).id;
  await page.getByRole("button", { name: "Applications", exact: true }).click();
  await expect(page.getByRole('button',{name:'List',exact:true})).toHaveAttribute('aria-pressed','true');
  await expect(page.getByLabel('Application board')).toHaveCount(0);
  await page.locator(".tracker-row").filter({ hasText: job.title }).click();
  await page
    .getByLabel("Notes", { exact: true })
    .fill("Ask about the team and next steps.");
  await page.getByText('Contact and tags',{exact:true}).click();
  await page.getByLabel("Recruiter / contact").fill("Hiring team");
  await page.getByRole("button", { name: "Save details", exact: true }).click();
  await expect(
    page.getByText("Application details saved.", { exact: true }),
  ).toBeVisible();
  const details = await request.get(`${base}/applications/${applicationId}`, {
    headers,
  });
  expect(details.ok()).toBeTruthy();
  expect((await details.json()).notes).toBe(
    "Ask about the team and next steps.",
  );
  expect(
    (
      await request.get(`${base}/applications/${applicationId}`, {
        headers: { Authorization: `Bearer ${otherToken}` },
      })
    ).status(),
  ).toBe(404);
  await page.getByRole('button',{name:'Close application details'}).click();
  await page
    .getByRole("button", { name: "Cover letters", exact: true })
    .click();
  await page.getByLabel("Letter name").fill("My application letter");
  await page
    .getByLabel("Letter body")
    .fill("Dear hiring team, I built reliable Java services.");
  await page.getByRole("button", { name: "Save letter", exact: true }).click();
  await expect(page.getByText("Letter saved.", { exact: true })).toBeVisible();
  await page
    .getByRole("button", { name: "Letter preview", exact: true })
    .click();
  await expect(page.locator(".letter-paper")).toContainText(
    "reliable Java services",
  );
  await expect(page.getByRole('button',{name:'Letter preview',exact:true})).toHaveAttribute('aria-pressed','true');
  await page
    .getByRole("button", { name: "Saved searches", exact: true })
    .click();
  await page.getByLabel("Search name").fill("Java opportunities");
  await page.getByLabel("Role or keywords").fill("Java");
  await page.getByRole("button", { name: "Save search", exact: true }).click();
  await expect(page.getByText("Search saved. All selected filters are retained.", { exact: true })).toBeVisible();
  await page.getByRole("button", { name: /^View matches/ }).click();
  await expect(
    page.getByRole("combobox", {
      name: "Search jobs by role, technology, or company",
    }),
  ).toHaveValue("Java");
  await page
    .getByRole("button", { name: "Interview prep", exact: true })
    .click();
  await page.getByRole('button',{name:'Start Practicing →'}).click();
  await page.getByRole('button',{name:'Build my answer →'}).click();
  await page.getByLabel('Your answer',{exact:true}).fill('A service was failing under load. I profiled the bottleneck and tested a bounded queue.');
  await page.getByRole("button", { name: "Save answer", exact: true }).click();
  await expect(
    page.getByText("Answer saved to your practice library."),
  ).toBeVisible();
  await page
    .getByRole("button", { name: "Practice again", exact: true })
    .click();
  await expect(page.locator(".practice-script")).toContainText("bounded queue");
  await page.evaluate(() => window.scrollTo(0, 0));
  await page.screenshot({
    path: "test-results/workspace-desktop.png",
    fullPage: true,
  });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.evaluate(() => window.scrollTo(0, 0));
  await page.screenshot({
    path: "test-results/workspace-mobile.png",
    fullPage: true,
  });
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  ).toBeTruthy();
});

test("private navigation opens sign-in and registration has distinct onboarding fields", async ({
  page,
}) => {
  await page.goto("/#Discover%20jobs");
  await page.getByRole("navigation",{name:"Main navigation"}).getByRole("button", { name: "Resume Studio", exact: true }).click();
  await expect(page.getByRole("dialog")).toBeVisible();
  await page
    .getByRole("button", { name: "Create an account", exact: true })
    .click();
  await page
    .getByLabel("Full name", { exact: true })
    .fill("Registration Tester");
  await page.getByLabel("Target role", { exact: true }).fill("Engineer");
  await page.getByLabel("Preferred location", { exact: true }).fill("Remote");
  await page
    .getByLabel("Email address", { exact: true })
    .fill(`ui-${randomUUID()}@example.test`);
  await page
    .getByLabel("Password", { exact: true })
    .fill("Registration-test-Password1");
  await page
    .getByLabel("Confirm password", { exact: true })
    .fill("Registration-test-Password1");
  await page
    .getByRole("dialog")
    .getByRole("button", { name: /^Create account/ })
    .click();
  await expect(
    page.getByRole("heading", { name: "Resume studio", exact: true }),
  ).toBeVisible();
});
