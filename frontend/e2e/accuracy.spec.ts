import {resumeStep} from "./resume-flow";
import {openDiscoveryFilters} from './discovery-controls';
import { test, expect } from "@playwright/test";
import { randomUUID } from "node:crypto";
import { adminHeaders } from "./admin-fixture";
const base = "http://127.0.0.1:8080/api/v1";
test("India discovery cleans descriptions and local tailoring preserves approved evidence", async ({
  page,
  request,
}) => {
  const suffix = randomUUID();
  const company = `Accuracy ${suffix}`;
  const auth = await request.post(`${base}/auth/register`, {
    data: {
      email: `accuracy-${suffix}@example.test`,
      password: "Accuracy-test-Password1",
      name: "Accuracy Tester",
      preferredRole: "Java Engineer",
      location: "India",
    },
  });
  expect(auth.ok()).toBeTruthy();
  const token = (await auth.json()).accessToken;
  const headers = { Authorization: `Bearer ${token}` };
  const profile = await request.put(`${base}/workspace/profile`, {
    headers,
    data: {
      name: "Accuracy Tester",
      headline: "Java Engineer",
      preferredRoles: "Java Engineer",
      preferredLocations: "India",
      experienceYears: 8,
      skills: ["Java"],
    },
  });
  expect(profile.ok()).toBeTruthy();
  const created = await request.post(`${base}/jobs`, {
    headers: adminHeaders(),
    data: {
      title: "Java Engineer",
      company,
      location: "Bengaluru",
      sourceJobId: suffix,
      skills: ["Java"],
      description:
        "&amp;lt;p&amp;gt;Build Java services &amp;amp; APIs.&amp;lt;/p&amp;gt;&lt;p&gt;3+ years of software development experience required.&lt;/p&gt;",
    },
  });
  expect(created.ok()).toBeTruthy();
  const job = await created.json();
  const original =
    "Experience\n- Prepared reports\n- Built Java services\nEducation\nBSc";
  const resumeResponse = await request.post(`${base}/resumes`, {
    headers,
    data: { title: "Base evidence", content: original },
  });
  expect(resumeResponse.ok()).toBeTruthy();
  const resume = await resumeResponse.json();
  try {
    const discovery = await request.get(
      `${base}/discovery/page?location=India&company=${encodeURIComponent(company)}`,
      { headers },
    );
    expect(discovery.ok()).toBeTruthy();
    const match = (await discovery.json()).items[0];
    expect(match.matchScore).toBeGreaterThanOrEqual(75);
    expect(match.explanation).toContain("8 years");
    expect(match.description).not.toMatch(/&(?:amp|lt|gt);|<p>/);
    await page.addInitScript(
      (t) => localStorage.setItem("jwt_token", t),
      token,
    );
    await page.goto("/#Discover%20jobs");
    await openDiscoveryFilters(page);
    await page
      .getByRole("combobox", { name: "Filter by company" })
      .fill(company);
    await page
      .getByRole("combobox", { name: "Filter by company" })
      .press("Escape");
    await page
      .getByRole("button", { name: "Java Engineer", exact: true })
      .click();
    await expect(page.locator(".detail-description")).toContainText(
      "Build Java services & APIs.",
    );
    await page
      .getByRole("button", { name: "Tailor resume", exact: true })
      .click();
    await page
      .getByRole("button", { name: /Base evidence Original resume/ })
      .click();
  await resumeStep(page,1);
    await page
      .getByRole("button", { name: "Create tailored draft", exact: true })
      .click();
    await expect(
      page.getByLabel("Proposed version", { exact: true }),
    ).toHaveValue(
      "Experience\n- Built Java services\n- Prepared reports\nEducation\nBSc",
    );
    await expect(
      page.getByText(
        "Tailored draft created and saved. Compare it with your original, then approve when ready.",
        { exact: true },
      ),
    ).toBeVisible();
    await page.getByRole("button", { name: /I reviewed this version/ }).click();
    await expect(
      page.getByText(
        "Version approved. Any later edit requires review again.",
        { exact: true },
      ),
    ).toBeVisible();
    const versions = await request.get(`${base}/workspace/items`, { headers });
    const version = (await versions.json()).find(
      (i: { kind: string }) => i.kind === "RESUME_VERSION",
    );
    expect(version.reviewed).toBe(true);
    expect(version.originalContent).toBe(original);
    await request.put(`${base}/resumes/${resume.id}`, {
      headers,
      data: {
        title: "Base evidence",
        content: "Updated base after review",
        revision: resume.revision,
      },
    });
    await page.reload();
    await page.locator(".document-row").filter({ hasText: "Reviewed" }).click();
    await expect(
      page.getByLabel("Original resume", { exact: true }),
    ).toHaveValue(original);
  } finally {
    await request.delete(`${base}/jobs/${job.id}`, { headers: adminHeaders() });
  }
});
