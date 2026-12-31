import {textPdf} from "./pdf-fixture";
import {resumeStep} from "./resume-flow";
import { test, expect, Page, APIRequestContext } from "./fixture-test";
import { randomUUID } from "node:crypto";
const api = (process.env.E2E_API_BASE_URL || 'http://127.0.0.1:8080') + '/api/v1';
const original =
  "Asha Rao\nOperations coordinator\nExperience\n- Prepared monthly reports\n- Managed supplier invoices\nEducation\nBachelor of Commerce";
const description =
  "Operations coordinator: manage supplier invoices, reconcile invoices and maintain supplier records. Work with the accounting team.";
async function account(page: Page, request: APIRequestContext) {
  const response = await request.post(`${api}/auth/register`, {
    data: {
      email: `resume-${randomUUID()}@example.test`,
      password: "Resume-Test-Password1",
      name: "Resume Tester",
    },
  });
  expect(response.ok()).toBeTruthy();
  const token = (await response.json()).accessToken;
  await page.addInitScript((t) => localStorage.setItem("jwt_token", t), token);
  await page.goto("/#resumes");
  await page.getByRole("navigation",{name:"Main navigation"}).getByRole("button", { name: "Resume Studio", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Resume studio" }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Skip tour", exact: true }).click();
  return { Authorization: `Bearer ${token}` };
}
async function importText(page: Page, title = "Operations original") {
  await page
    .getByLabel("Import original resume")
    .setInputFiles({
      name: `${title}.txt`,
      mimeType: "text/plain",
      buffer: Buffer.from(original),
    });
  await expect(
    page.getByText(
      "Imported and saved as an original resume. Review the extracted text before tailoring.",
    ),
  ).toBeVisible();
}
test("validates import text and keeps LaTeX sources beyond the TXT limit", async ({page, request}) => {
  const headers = await account(page, request);
  const upload = page.getByLabel("Import original resume");
  await upload.setInputFiles({name:"Invalid.txt",mimeType:"text/plain",buffer:Buffer.from([0xff,0x61])});
  await expect(page.getByRole("alert")).toContainText("UTF-8");
  await upload.setInputFiles({name:"Too long.txt",mimeType:"text/plain",buffer:Buffer.alloc(100_001, 65)});
  await expect(page.getByRole("alert")).toContainText("100,000 characters");
  const source = "\\documentclass{article}\n%" + "x".repeat(101_000) +
    "\n\\begin{document}\nCandidate Example\nBuilt Java services for inventory.\n\\end{document}";
  await upload.setInputFiles({name:"Long source.tex",mimeType:"text/plain",buffer:Buffer.from(source)});
  await expect(page.getByText("Original LaTeX template retained", {exact:false})).toBeVisible();
  const response = await request.get(`${api}/resumes`, {headers});
  expect(response.ok()).toBeTruthy();
  const originals = await response.json();
  expect(originals).toHaveLength(1);
  expect(originals[0]).toMatchObject({title:"Long source",format:"LATEX",latexSource:source});
  expect(originals[0].content).toContain("Built Java services for inventory.");
});
test("imports persist as originals; any job description creates editable, reviewed and exportable versions", async ({
  page,
  request,
}) => {
  const headers = await account(page, request);
  await expect(page.getByLabel("Target job", { exact: true })).toHaveCount(0);
  await importText(page);
  await expect(
    page.getByLabel("Proposed version", { exact: true }),
  ).toHaveCount(0);
  let originals = await (
    await request.get(`${api}/resumes`, { headers })
  ).json();
  expect(originals).toHaveLength(1);
  expect(originals[0].content).toBe(original);
  await page.reload();
  await page
    .getByRole("button", {
      name: "Operations original Original resume",
      exact: true,
    })
    .click();
  await resumeStep(page,0);
  await expect(page.getByLabel("Resume content", { exact: true })).toHaveValue(
    original,
  );
  await resumeStep(page,1);
  await page.getByLabel("Job description", { exact: true }).fill(description);
  await resumeStep(page,1);
  await page.getByLabel("Version title").fill("Accounts coordinator draft");
  await resumeStep(page,1);
  await page.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^Local refinement/}).check();
  await page
    .getByRole("button", { name: "Create tailored draft", exact: true })
    .click();
  await expect(
    page.getByText(
      "Tailored draft created and saved. Compare it with your original, then approve when ready.",
    ),
  ).toBeVisible();
  const tailored = original.replace(
    "- Prepared monthly reports\n- Managed supplier invoices",
    "- Managed supplier invoices\n- Prepared monthly reports",
  );
  await expect(
    page.getByLabel("Proposed version", { exact: true }),
  ).toHaveValue(tailored);
  await expect(page.getByLabel("Original resume", { exact: true })).toHaveValue(
    original,
  );
  await expect(
    page.getByRole("button", { name: "Export text", exact: true }),
  ).toHaveCount(0);
  await page.reload();
  await page
    .getByRole("button", { name: /Accounts coordinator draft Draft/ })
    .click();
  await resumeStep(page,1);
  await expect(page.getByLabel("Job description", { exact: true })).toHaveValue(
    description,
  );
  await resumeStep(page,2);
  await page
    .getByLabel("Proposed version", { exact: true })
    .fill(tailored + "\nReferences available on request");
  await page
    .getByRole("button", { name: "Save draft version", exact: true })
    .click();
  await expect(
    page.getByText("Draft saved. Review this version before approving."),
  ).toBeVisible();
  await page.getByRole("button", { name: /I reviewed this version/ }).click();
  await expect(
    page.getByText("Version approved. Any later edit requires review again."),
  ).toBeVisible();
  const download = page.waitForEvent("download");
  await resumeStep(page,3);
  await page.getByRole("button", { name: "Export text", exact: true }).click();
  expect((await download).suggestedFilename()).toContain(
    "Accounts coordinator draft",
  );
  await resumeStep(page,0);
  await page
    .getByLabel("Resume content", { exact: true })
    .fill("Changed original after generating this version");
  await page.getByRole("button", { name: "Save resume", exact: true }).click();
  await expect(
    page.getByText("Base resume saved.", { exact: true }),
  ).toBeVisible();
  await page.reload();
  await page
    .getByRole("button", { name: /Accounts coordinator draft Reviewed/ })
    .click();
  await expect(page.getByLabel("Original resume", { exact: true })).toHaveValue(
    original,
  );
  await resumeStep(page,2);
  await page.getByLabel("Proposed version", { exact: true }).fill(tailored);
  await expect(
    page.getByRole("button", { name: "Export text", exact: true }),
  ).toHaveCount(0);
  await page
    .getByRole("button", { name: "Save draft version", exact: true })
    .click();
  await expect(
    page.getByText("Draft saved. Review this version before approving."),
  ).toBeVisible();
  const versions = await (
    await request.get(`${api}/workspace/items`, { headers })
  ).json();
  expect(versions[0].reviewed).toBe(false);
  expect(versions[0].originalContent).toBe(original);
  originals = await (await request.get(`${api}/resumes`, { headers })).json();
  expect(originals[0].content).toBe(
    "Changed original after generating this version",
  );
  await page.screenshot({
    path: "test-results/resume-studio-desktop.png",
    fullPage: true,
  });
});
test("failed import saves and failed generation preserve text and allow retry", async ({
  page,
  request,
}) => {
  const headers = await account(page, request);
  await page.route("**/api/v1/resumes", (route) =>
    route.request().method() === "POST" ? route.abort() : route.continue(),
  );
  await page
    .getByLabel("Import original resume")
    .setInputFiles({
      name: "Recoverable.txt",
      mimeType: "text/plain",
      buffer: Buffer.from(original),
    });
  await expect(page.getByRole("alert")).toBeVisible();
  await resumeStep(page,0);
  await expect(page.getByLabel("Resume content", { exact: true })).toHaveValue(
    original,
  );
  await expect(
    page.getByLabel("Proposed version", { exact: true }),
  ).toHaveCount(0);
  expect(
    await (await request.get(`${api}/resumes`, { headers })).json(),
  ).toHaveLength(0);
  await page.unroute("**/api/v1/resumes");
  await page.getByRole("button", { name: "Save resume", exact: true }).click();
  await expect(
    page.getByText("Base resume saved.", { exact: true }),
  ).toBeVisible();
  await resumeStep(page,1);
  await page.getByLabel("Job description", { exact: true }).fill(description);
  await page.route("**/resume-studio/*/tailor", (route) => route.abort());
  await resumeStep(page,1);
  await page.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^Local refinement/}).check();
  await page
    .getByRole("button", { name: "Create tailored draft", exact: true })
    .click();
  await expect(page.getByRole("alert")).toBeVisible();
  await resumeStep(page,1);
  await expect(page.getByLabel("Job description", { exact: true })).toHaveValue(
    description,
  );
  await page.unroute("**/resume-studio/*/tailor");
  await resumeStep(page,1);
  await page.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^Local refinement/}).check();
  await page
    .getByRole("button", { name: "Create tailored draft", exact: true })
    .click();
  await expect(
    page.getByLabel("Proposed version", { exact: true }),
  ).toBeVisible();
  await resumeStep(page,2);
  await page
    .getByLabel("Proposed version", { exact: true })
    .fill("My manually reviewed draft");
  await page.route("**/workspace/items/*", (route) =>
    route.request().method() === "PUT" ? route.abort() : route.continue(),
  );
  await page
    .getByRole("button", { name: "Save draft version", exact: true })
    .click();
  await expect(page.getByRole("alert")).toBeVisible();
  await expect(
    page.getByLabel("Proposed version", { exact: true }),
  ).toHaveValue("My manually reviewed draft");
  await expect(
    page.getByRole("button", { name: /I reviewed this version/ }),
  ).toBeDisabled();
  await page.unroute("**/workspace/items/*");
  await page
    .getByRole("button", { name: "Save draft version", exact: true })
    .click();
  await expect(
    page.getByText("Draft saved. Review this version before approving."),
  ).toBeVisible();
});
test("resume APIs enforce validation, ownership, unavailable AI and stale-write protection", async ({
  page,
  request,
}) => {
  const headers = await account(page, request);
  expect(
    (
      await request.post(`${api}/resumes`, {
        headers,
        data: { title: "Empty", content: " " },
      })
    ).status(),
  ).toBe(400);
  await importText(page);
  const resume = (
    await (await request.get(`${api}/resumes`, { headers })).json()
  )[0];
  const other = await request.post(`${api}/auth/register`, {
    data: {
      email: `other-resume-${randomUUID()}@example.test`,
      password: "Other-Resume-Password1",
    },
  });
  const otherHeaders = {
    Authorization: `Bearer ${(await other.json()).accessToken}`,
  };
  expect(
    (
      await request.get(`${api}/resumes/${resume.id}`, {
        headers: otherHeaders,
      })
    ).status(),
  ).toBe(404);
  expect(
    (
      await request.post(`${api}/resume-studio/${resume.id}/tailor`, {
        headers: otherHeaders,
        data: {
          title: "Foreign",
          jobDescription: description,
          method: "LOCAL",
        },
      })
    ).status(),
  ).toBe(404);
  expect(
    (
      await request.post(`${api}/resume-studio/${resume.id}/tailor`, {
        headers,
        data: { title: "Empty", jobDescription: " ", method: "LOCAL" },
      })
    ).status(),
  ).toBe(400);
  expect(
    (
      await request.post(`${api}/resume-studio/${resume.id}/tailor`, {
        headers,
        data: {
          title: "AI",
          jobDescription: description,
          method: "AI",
          consent: false,
        },
      })
    ).status(),
  ).toBe(400);
  const capability = await (
    await request.get(`${api}/resume-studio/capabilities`, { headers })
  ).json();
  if (!capability.aiAvailable)
    expect(
      (
        await request.post(`${api}/resume-studio/${resume.id}/tailor`, {
          headers,
          data: {
            title: "AI",
            jobDescription: description,
            method: "AI",
            consent: true,
          },
        })
      ).status(),
    ).toBe(503);
  const payload = {
    title: resume.title,
    content: original.replace("Asha Rao", "Asha Example"),
    revision: resume.revision,
  };
  expect(
    (
      await request.put(`${api}/resumes/${resume.id}`, {
        headers,
        data: payload,
      })
    ).ok(),
  ).toBeTruthy();
  expect(
    (
      await request.put(`${api}/resumes/${resume.id}`, {
        headers,
        data: payload,
      })
    ).status(),
  ).toBe(409);
  const generatedResponse = await request.post(`${api}/resume-studio/${resume.id}/tailor`, {
    headers,
    data: { title: "Draft", jobDescription: description, method: "LOCAL" },
  });
  expect(generatedResponse.ok()).toBeTruthy();
  const generated = await generatedResponse.json();
  const draft = generated.draft;
  const edit = {
    kind: "RESUME_VERSION",
    title: "Updated draft",
    content: "Reviewed content",
    resumeId: resume.id,
    expectedRevision: draft.revision,
    expectedOriginalContent: draft.originalContent,
    jobDescription: description,
  };
  expect(
    (
      await request.put(`${api}/workspace/items/${draft.id}`, {
        headers,
        data: edit,
      })
    ).ok(),
  ).toBeTruthy();
  expect(
    (
      await request.put(`${api}/workspace/items/${draft.id}`, {
        headers,
        data: edit,
      })
    ).status(),
  ).toBe(409);
  expect(
    (
      await request.post(`${api}/workspace/items/${draft.id}/approve`, {
        headers,
        data: { content: draft.content, revision: draft.revision },
      })
    ).status(),
  ).toBe(409);
  expect(
    (
      await request.post(`${api}/workspace/items/${draft.id}/approve`, {
        headers: otherHeaders,
        data: { content: draft.content, revision: draft.revision },
      })
    ).status(),
  ).toBe(404);
});
test("real PDF imports save immediately; malformed files preserve originals; mobile remains usable", async ({
  page,
  request,
}) => {
  const headers = await account(page, request);
  await page
    .getByLabel("Import original resume")
    .setInputFiles({
      name: "Operations.pdf",
      mimeType: "application/pdf",
      buffer: textPdf(),
    });
  await expect(
    page.getByText(
      "Imported and saved as an original resume. Review the extracted text before tailoring.",
    ),
  ).toBeVisible();
  await resumeStep(page,0);
  await expect(page.getByLabel("Resume content", { exact: true })).toHaveValue(
    /Managed supplier invoices/,
  );
  await page
    .getByLabel("Import original resume")
    .setInputFiles({
      name: "Broken.pdf",
      mimeType: "application/pdf",
      buffer: Buffer.from("invalid"),
    });
  await expect(page.getByRole("alert")).toContainText(
    "Could not read this PDF",
  );
  await resumeStep(page,0);
  await expect(page.getByLabel("Resume content", { exact: true })).toHaveValue(
    /Managed supplier invoices/,
  );
  expect(
    await (await request.get(`${api}/resumes`, { headers })).json(),
  ).toHaveLength(1);
  await page.setViewportSize({ width: 390, height: 844 });
  await resumeStep(page,1);
  await page.getByLabel("Job description", { exact: true }).fill(description);
  await resumeStep(page,1);
  await page.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^Local refinement/}).check();
  await page
    .getByRole("button", { name: "Create tailored draft", exact: true })
    .click();
  await expect(
    page.getByLabel("Proposed version", { exact: true }),
  ).toHaveValue(/supplier invoices/);
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  ).toBe(true);
  await page.screenshot({
    path: "test-results/resume-studio-mobile.png",
    fullPage: true,
  });
});


test("AI consent and quota failure never discard the original or silently fall back", async ({ page, request }) => {
  await page.route("**/resume-studio/capabilities", route => route.fulfill({ json: { aiAvailable: true, provider: "Groq", model: "mock-contract" } }));
  const headers = await account(page, request);
  await importText(page);
  await resumeStep(page,1);
  await expect(page.getByRole('radio',{name:/^AI tailoring/})).toBeChecked();
  await page.getByLabel("Job description", { exact: true }).fill(description);
  await resumeStep(page,1);
  await page.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^AI tailoring/}).check();
  await expect(page.getByRole("button", { name: "Create tailored draft", exact: true })).toBeDisabled();
  let calls = 0;
  await page.route("**/resume-studio/*/tailor", async route => {
    calls++;
    expect(route.request().postDataJSON()).toMatchObject({ method: "AI", consent: true, jobDescription: description });
    await route.fulfill({ status: 429, json: { message: "AI quota exhausted. Retry later or choose local tailoring." } });
  });
  await page.getByRole("checkbox", { name: /I agree to send/ }).check();
  await resumeStep(page,1);
  await page.getByRole("button", { name: "Create tailored draft", exact: true }).click();
  await expect(page.getByRole("alert")).toContainText("AI quota exhausted");
  expect(calls).toBe(1);
  await resumeStep(page,0);
  await expect(page.getByLabel("Resume content", { exact: true })).toHaveValue(original);
  expect(await (await request.get(`${api}/workspace/items`, { headers })).json()).toHaveLength(0);
  await page.unroute("**/resume-studio/*/tailor");
  await resumeStep(page,1);
  await page.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^Local refinement/}).check();
  await resumeStep(page,1);
  await page.getByRole("button", { name: "Create tailored draft", exact: true }).click();
  await expect(page.getByLabel("Proposed version", { exact: true })).toBeVisible();
  await resumeStep(page,2);
  await page.getByLabel("Proposed version", { exact: true }).fill("Unsaved edits to preserve");
  page.once("dialog", dialog => dialog.dismiss());
  await page.getByRole("navigation",{name:"Main navigation"}).getByRole("button", { name: "Home", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Resume studio", exact: true })).toBeVisible();
  await expect(page.getByLabel("Proposed version", { exact: true })).toHaveValue("Unsaved edits to preserve");
});


test("signing into a different account after expiry does not expose the previous resume editor", async ({ page, request }) => {
  await account(page, request);
  await importText(page);
  await resumeStep(page,0);
  await page.getByLabel("Resume content", { exact: true }).fill("Private unsaved text from first account");
  const email = `switch-${randomUUID()}@example.test`;
  const password = "Switch-Resume-Password1";
  expect((await request.post(`${api}/auth/register`, { data: { email, password } })).ok()).toBeTruthy();
  await page.evaluate(() => { localStorage.removeItem("jwt_token"); window.dispatchEvent(new Event("pathwise:session-expired")); });
  const dialog = page.getByRole("dialog", { name: "Welcome back", exact: true });
  await dialog.getByLabel("Email address", { exact: true }).fill(email);
  await dialog.getByLabel("Password", { exact: true }).fill(password);
  await dialog.getByRole("button", { name: /^Sign in/ }).click();
  await expect(dialog).not.toBeVisible();
  await page.getByRole("navigation",{name:"Main navigation"}).getByRole("button",{name:"Resume Studio",exact:true}).click();
  await page.getByRole("button",{name:"Skip tour",exact:true}).click();
  await resumeStep(page,0);
  await expect(page.getByLabel("Resume content", { exact: true })).toHaveValue("");
  await expect(page.getByRole("button", { name: "Operations original Original resume", exact: true })).toHaveCount(0);
});

test("LaTeX import, source save, tailoring, approval and compiled export preserve the saved template", async ({page,request}) => {
  test.setTimeout(240_000);
  const headers=await account(page,request);
  await page.getByLabel("Import original resume").setInputFiles("../src/test/resources/resume-template.tex");
  await expect(page.getByText("Imported and saved as an original resume. Review the extracted text before tailoring.")).toBeVisible();
  const originals=await (await request.get(`${api}/resumes`,{headers})).json();
  expect(originals[0].format).toBe("LATEX");
  await page.getByText("Original LaTeX source · template retained",{exact:true}).click();
  const source=page.getByLabel("Original LaTeX source",{exact:true});
  const updated=originals[0].latexSource.replace("margin=0.8in","margin=0.85in").replace(/\r\n?/g,"\n");
  await source.fill(updated);
  await page.getByRole("button",{name:"Save resume",exact:true}).click();
  await expect(page.getByText("Base resume saved.",{exact:true})).toBeVisible();
  await resumeStep(page,1);
  await page.getByLabel("Job description",{exact:true}).fill("Required Java services and PostgreSQL experience. Maintain reliable backend services for clients.");
  await resumeStep(page,1);
  await page.getByLabel("Version title").fill("Java tailored source");
  await resumeStep(page,1);
  await page.getByRole('group',{name:'Tailoring method',exact:true}).getByRole('radio',{name:/^Local refinement/}).check();
  await page.getByRole("button",{name:"Create tailored draft",exact:true}).click();

  await expect(page.getByLabel("Proposed version",{exact:true})).toHaveValue(/Developed Java services and used PostgreSQL/);
  await expect(page.getByRole("heading",{name:"Job Relevance Improvement Score"})).toBeVisible();
  let versions=await (await request.get(`${api}/workspace/items`,{headers})).json();
  const version=versions[0];
  expect(version.latexSource).toBe(updated.replace("{Created} Java services and utilized","{Developed} Java services and used"));
  expect(version.analysis.improvement).toBe(version.analysis.tailoredScore-version.analysis.originalScore);
  expect((await request.get(`${api}/resume-studio/versions/${version.id}/pdf?revision=${version.revision}`,{headers})).status()).toBe(409);
  await page.getByRole("button",{name:/I reviewed this version/}).click();
  await expect(page.getByText("Version approved. Any later edit requires review again.")).toBeVisible();
  const download=page.waitForEvent("download",{timeout:100_000});
  await resumeStep(page,3);
  await page.getByRole("button",{name:"Download LaTeX PDF",exact:true}).click();
  expect((await download).suggestedFilename()).toMatch(/\.pdf$/);
  await expect(page.getByText(/PDF compiled from this saved version/)).toBeVisible();
  const compiledPreview=page.waitForResponse(response=>response.url().includes(`/resume-studio/versions/${version.id}/pdf`)&&response.request().method()==='GET',{timeout:120_000});
  await page.getByRole('button',{name:'Preview validated PDF',exact:true}).click();
  expect((await compiledPreview).status()).toBe(200);
  const rendered=page.getByRole('region',{name:'Validated saved resume PDF',exact:true});
  await expect(rendered).toHaveAttribute('data-pdf-rendered','true',{timeout:20_000});
  await rendered.getByText('Read or copy page text',{exact:true}).click();
  await expect(rendered.locator('pre')).toContainText('Java');
  versions=await (await request.get(`${api}/workspace/items`,{headers})).json();
  const saved=versions[0];
  const outsider=await request.post(`${api}/auth/register`,{data:{email:`export-${randomUUID()}@example.test`,password:"Resume-Test-Password1",name:"Export outsider"}});
  const outsiderHeaders={Authorization:`Bearer ${(await outsider.json()).accessToken}`};
  expect((await request.get(`${api}/resume-studio/versions/${saved.id}/tex?revision=${saved.revision}`,{headers:outsiderHeaders})).status()).toBe(404);
  const tex=await request.get(`${api}/resume-studio/versions/${saved.id}/tex?revision=${saved.revision}`,{headers});
  expect(await tex.text()).toBe(saved.latexSource);
  expect((await request.get(`${api}/resume-studio/versions/${saved.id}/pdf?revision=${saved.revision+1}`,{headers})).status()).toBe(409);
  const latest=await (await request.get(`${api}/resumes`,{headers})).json();
  expect(latest[0].latexSource).toBe(updated);
  await page.screenshot({path:"test-results/resume-latex.png",fullPage:true});
  await page.route('**/resume-studio/capabilities',route=>route.fulfill({json:{aiAvailable:false,pdfAvailable:false,provider:'Groq',model:'unavailable-contract'}}));
  await page.reload();await page.locator('.resume-library .document-row').filter({hasText:'Java tailored source'}).click();await resumeStep(page,3);
  await expect(page.getByRole('button',{name:'Download LaTeX PDF',exact:true})).toBeDisabled();
  await expect(page.getByRole('button',{name:'Preview validated PDF',exact:true})).toBeDisabled();
  await expect(page.getByRole('button',{name:'Download LaTeX source',exact:true})).toBeEnabled();
});

test("configured AI performs a real evidence-grounded rewrite", async ({page,request}) => {
  test.skip(process.env.RUN_LIVE_RESUME_AI !== "true", "Explicit opt-in: sends synthetic data to configured Groq provider");
  test.setTimeout(90_000);
  const headers=await account(page,request);
  const created=await request.post(`${api}/resumes`,{headers,data:{title:"Synthetic Java developer",content:"Alex Example\nProjects\n- Created Java services and utilized PostgreSQL for 20 clients\n- Implemented socket programming and multithreading in Java services"}});
  expect(created.ok()).toBeTruthy();const original=await created.json();
  const response=await request.post(`${api}/resume-studio/${original.id}/tailor`,{headers,data:{title:"Synthetic AI verification",method:"AI",consent:true,jobDescription:"Required Java backend services, PostgreSQL, socket programming and multithreading. Develop reliable backend services for clients."},timeout:60_000});
  expect(response.ok(),`AI response status ${response.status()}: ${response.ok()?"success":await response.text()}`).toBeTruthy();
  const result=await response.json();
  expect(result.draft.content).not.toBe(original.content);
  expect(result.draft.analysis.changes.length).toBeGreaterThan(0);
  expect(result.draft.analysis.unsupportedTerms).toEqual([]);
  expect(result.draft.analysis.improvement).toBe(result.draft.analysis.tailoredScore-result.draft.analysis.originalScore);
  expect((await (await request.get(`${api}/resumes/${original.id}`,{headers})).json()).content).toBe(original.content);
  console.log(`Live AI verified: ${result.draft.analysis.changes.length} changed lines; relevance delta ${result.draft.analysis.improvement} points.`);
});
