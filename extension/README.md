# Pathwise browser autofill

This extension fills supported applications in the browser tab you can actually see. It never clicks Submit, Apply, Next, login or CAPTCHA controls. You make the final submission on the employer page yourself. Filling does not mark the Pathwise tracker Applied.

## Install once in Chrome or Edge

1. In Pathwise, open Profile and confirm your application details and default resume.
2. Download the browser extension from the Browser autofill panel and extract the ZIP into a permanent folder. Alternatively use this repository's `extension` folder directly.
3. Open `chrome://extensions` or `edge://extensions`, enable Developer mode, choose **Load unpacked**, and select the folder containing `manifest.json`. Pin **Pathwise Autofill** to the toolbar. Reload the extension there after source updates.

The in-app browser does not install third-party browser extensions. Open the employer application in Chrome or Edge where you installed Pathwise Autofill. Managed browsers may restrict unpacked extensions. This source distribution is not a published store listing.

## Connect and fill an application

1. Open the employer application in Chrome/Edge and click the pinned Pathwise extension.
2. Choose **Connect Pathwise**. In the opened Pathwise tab, sign in if needed, review the displayed account, contact details and profile links and authorize the session once. The website address is configured by the extension build; local configuration is available under Settings → Compatibility & diagnostics.
3. Keep that tab and the extension review window open. Confirmed contact details and LinkedIn/portfolio links load automatically; the extension inspects the form without changing it. The main view shows the detected application, profile links, ready-field count and any questions needing attention.
4. Use **Review N proposed fields** to check/edit values or deselect a field. Choose **Approve & fill N fields** to authorize this one fill. The adjacent disclosure explains that employer scripts may receive values immediately. Check the filled/skipped/verification summary, then **Review on employer page**, attach your resume manually, complete unknown questions and submit yourself when ready.

The toolbar opens a reusable **440 × 760 separate review window**, rather than an ephemeral toolbar popup or a side panel. It stays open while you navigate. Click the toolbar icon on a different employer tab to retarget it; navigating the employer tab does not automatically grant new site access. The interface follows actual connection, detection, filling and review states without permanent step navigation. Unsupported/custom-domain pages explain their limits and allow manual completion. When no form is found on a supported job page, your profile links remain visible and **Check for application** retries a read-only inspection. No default resume is required. The extension never uploads files or changes an existing attachment.

Use the header **Settings** button for **Refresh details**, **Disconnect**, explicit name components and **Clear private data**. Technical configuration, destination and local diagnostics are behind **Compatibility & diagnostics**. Settings supports keyboard navigation and Escape, and returns focus to its trigger. All normal states avoid raw website/transport errors. Reduced-motion preferences disable animation.

The connection lasts at most 30 minutes and ends when either page closes, the account changes, or you disconnect. Each form needs separate fill approval. Changing confirmed contact details requires fresh review. No normal package download/import or application-preparation wizard is required. Settings → Browser autofill shows owner-scoped browser-reported activity; that is not an employer submission receipt.

Connections use a one-use random link and Chrome's external messaging port. Account credentials remain in the signed-in website, never in the extension or employer page. Only the configured Pathwise origin can connect. Local builds allow loopback addresses; set `PATHWISE_PUBLIC_ORIGIN=https://your-domain.example` when packaging a public build. This replaces those local matches with the exact public origin. The manifest public key stabilizes the unpacked extension ID; it is not a published store signature. Store distribution still requires the owner's publisher setup.

For a store release, update the manifest version, build the origin-scoped ZIP, and upload it through the owner's publisher dashboard. If the signed store item uses a different ID from the unpacked archive, set its exact ID in `VITE_PATHWISE_EXTENSION_ID` and rebuild the website. Test the signed installation on the exact website domain before advertising store availability. Use the publisher dashboard for updates. For the unpacked archive, download the updated ZIP and reload the extracted extension from the browser's Extensions page. [Chrome Web Store publishing](https://developer.chrome.com/docs/webstore/publish)

## Optional saved-preparation file fallback

1. Review candidate details, screening answers and the exact saved resume in Pathwise. Optional details include explicit given/family names and phone country; these are never inferred from your full name or the job's location.
2. Authorize **Download browser autofill package**. The private JSON includes your exact selected attachment, destination and values, expires after 30 minutes and contains no login token.
3. Open that exact employer application in Chrome/Edge. Click the extension toolbar icon; its review window stays open while you inspect the employer tab.
4. Open Settings → Compatibility & diagnostics and import the package. The review window shows the saved contact details and links. Resume data in old packages is validated for compatibility but is never uploaded. Confirm name components in Settings if needed, then click **Check for application**. Inspection does not fill anything.
5. Review proposed fields. Unknown answers remain blank. You may enter your own missing answers in the review window, then inspect again to review the revised plan. Enter the exact displayed option for a custom dropdown.
6. Select fields and choose **Approve & fill N fields** after reviewing the displayed disclosure. Existing values are preserved. React-controlled inputs and compatible custom single-choice dropdowns are supported. All file uploads stay manual.
7. Read the results and check the actual employer page. Complete remaining questions, CAPTCHA or unsupported fields yourself. Submit yourself only after checking the whole application. Record the result manually in Pathwise; the extension cannot verify a submission receipt.

Employer scripts may receive filled field values immediately, before final submission. The fill consent explicitly covers that disclosure. Resume files are selected manually on the employer page. The extension imports data only into its review window's memory: closing it or Settings → Clear private data removes the imported package from that window. The downloaded JSON remains on disk until you delete it. Delete it after use; it contains personal information and a resume. The fallback remains supported for compatibility; it is not part of the primary connected experience.

## Supported surface and boundaries

The first adapters target hosted `job-boards.greenhouse.io`, `boards.greenhouse.io` and `jobs.lever.co` application pages. No custom `data-pathwise-*` employer markup is needed. The supplied Razorpay page used this Greenhouse form structure but later closed; it now redirects to a closed-job notice. A currently open Razorpay posting was inspected successfully without changing any field values. Custom-domain embedded/cross-origin forms, login, multi-selects, ambiguous forms and unsupported dropdowns require manual work. The extension does not bypass platform restrictions, CAPTCHA, MFA or bot controls. Respect each employer's rules.

The URL must match the exported destination, including job identity and meaningful query parameters. Only known attribution parameters and fragment navigation are ignored. Changed forms or revised details require a fresh inspection. A fill authorization is consumed once and never authorizes submission. Candidate names, country, experience, gender, salary, sponsorship and legal answers are not guessed.

The shipping manifest uses only `activeTab` and `scripting`: no persistent host access, browsing history, cookies, storage permission, remote scripts, analytics, backend credentials or external network client. An explicit `externally_connectable` website allowlist enables the reviewed session port; it does not grant employer host access. Chrome grants active-tab access when you invoke the toolbar action ([Chrome documentation](https://developer.chrome.com/docs/extensions/develop/concepts/activeTab)). All extension scripts are packaged locally; form inspection/filling runs in an isolated extension world.

## Development verification

From `frontend`: `npm run test:extension`. Tests launch an actual unpacked extension in persistent Chromium ([browser testing documentation](https://playwright.dev/docs/chrome-extensions)). A temporary test-only copy adds narrowly scoped fixture-host permissions to automate its review window; the shipping manifest retains activeTab-only access. HTTPS fixture traffic is intercepted locally; no real employer application is sent. Tests cover React state, manual file preservation, LinkedIn/portfolio aliases, custom dropdowns, unknown questions, existing values, changed/wrong destinations and one-use approval. Live Razorpay inspection is read-only; it does not certify every employer or extension installation in a user's browser.

`npm run build` generates the downloadable extension ZIP via `scripts/package-extension.mjs`. It includes only the extension's top-level source/documentation files, never test profiles, fixture permission manifests, candidate packages or credentials.

The standalone extension suite runs its isolated browser fixtures without a running backend. To include the connected portal check locally, set `PATHWISE_EXTENSION_SITE=http://127.0.0.1:5173` with the app running. CI runs that check against the actual owned HTTPS production-container fixture in `scripts/Test-ProductionContainers.ps1`, rather than assuming development ports already exist. Fixture certificate acceptance is limited to the loopback test context.
