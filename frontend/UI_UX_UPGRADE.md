# Pathwise frontend quality upgrade

Scope: presentation and frontend interaction only. Preserve routing, authentication, API clients, application approval, resume revision/save/export rules and existing data. No commit, push or deployment.

## Audit and direction

The baseline contains 47 React/CSS screen files, React 18, Vite, local Sora/Inter, Motion and native controls. App owns discovery/navigation; Workspace owns specialized workflows; ResumeStudio/ResumeBuilder own document preparation; job tools stay mounted in JobWorkspace. Styles are layered through design-system, product, workflow and specialist sheets.

Thirty fresh browser views at 1440/768/375px show one tablet overflow and no page errors. Mobile discovery delays the first role until roughly 725px. Save search inherits pale header text on a light background. Resume Studio has a dark header but an unreadable subtitle, unlike the other page headings. Controls are scattered through several toolbar rows. Tablet Applications does not fit. Mobile resume editing separates the controls from the document by a long scroll. Source and account disclosures are useful; short sort, tailoring and work-preference choices need not be hidden in selects.

Keep: the Obsidian sidebar, Electric Blue, local brand fonts, cinematic Home reveal and SVG story, direct employer handoff, real fit explanations, PDF document surfaces, consent/review/version rules, mobile complete navigation and distinct page workflows. The reverted all-white treatment is not reused.

UI/UX Pro Max searches: `career workspace premium dark` returned an unsuitable luxury/liquid-glass direction and was rejected. The narrower `job search SaaS dashboard` matched web-app patterns and progressive disclosure. Its unrelated fonts/palette are not adopted; existing brand tokens take precedence. The initial short-choice UX query found no match; its progressive-disclosure retry returned heading typography, not selection guidance. No verified short-choice match was found. These controls therefore use the skill priority-table defaults and native radio semantics, not a claimed database match. React controlled-input guidance applies without adding dependencies or adopting React 19-only APIs.

Direction: **Obsidian Studio**. Dark navigation and concise navy page headers establish identity; slate-blue workspace backgrounds, pale-blue context surfaces and white editing/document surfaces provide depth and clear hierarchy. Blue denotes action/selection, semantic colors denote outcomes. Keep existing meaningful motion; add only brief state feedback. Native radios expose two/three-way choices with built-in keyboard behavior. Long, variable or sensitive selections remain native selects. Expand/collapse remains for genuinely advanced details.

Priorities: shared contrast/surfaces and header consistency; discovery hierarchy; short-choice replacements; mobile document editing; tablet/phone navigation and layout; regression and visual verification.

## Dropdown decisions

- Replace discovery sort (two), resume tailoring method (two) and profile work preference (three) with labelled native-radio segmented controls.
- Keep location/company/skill autocomplete and job/resume selection for large data sets.
- Keep advanced source/type/experience/date filters and saved-search criteria; they are genuinely multi-option refinements.
- Keep tracker stage and valid-outcome selectors; valid choices vary with server-validated state and are not navigation tabs.
- Keep interview practice track, PDF zoom, notification frequency and account menus where their native/contextual behavior is appropriate.
- Preserve safety, source provenance, errors, consent and document-format limitations. Remove ornamental repeated labels, not these requirements.

Verification and the final affected-file list are added after implementation. Before/after browser artifacts live in ignored `target/studio-review`. Only an owned synthetic private account is used; no employer actions, live-provider tailoring or shared job creation is needed for screenshots.

## Implementation

- Added one scoped `studio-theme.css` layer and semantic surface/selection tokens. Removed the three conflicting quiet-header overrides from product.css. Kept the dark sidebar, dark Home, existing Electric Blue and Sora/Inter. Navy headers now share one hierarchy, with readable subtitles; slate-blue working backgrounds, blue context areas and white forms/documents carry different roles.
- Added `ChoiceField.tsx`, a small native-radio component using React 18 `useId`. It retains form/disabled semantics, arrow-key navigation and visible focus. Discovery sort, resume tailoring method and profile arrangement now use it. Existing callbacks and payload values are preserved, including AI consent reset and unavailable-provider disabling.
- Moved listing date and tracking-state refinements into the existing advanced filter panel. Role/location, quick filters, direct Apply, Save search and inline sort remain available. Save search is readable against the navy header. Bookmark/remote controls use the existing SVG family; bookmark state is announced.
- Tablet navigation uses the existing complete Menu instead of squeezing the desktop sidebar. Applications controls now fit the tablet width. Phone navigation retains the four existing destinations and safe-area clearance. Input text is 16px on phones.
- Resume Studio's library starts collapsed on smaller screens, including the tour's first step. Library, working panel, workflow strip and document have distinct surfaces. The builder uses a compact functional title and mobile Edit details / Preview document controls; both panes stay mounted. The repeated export-layout hint disappears only when the actual PDF has rendered. PDF canvas/content/export layout is not transformed by the theme.
- Existing Home hero reveal, preview assembly, ambient lighting, interactive examples and scroll-linked SVG remain. Home receives coordinated blue context surfaces and readable supporting copy; its composition is preserved.
- Cover letters uses the same selection blue and announced Write/Preview states. Interview preparation retains its guided flow while dropping its ornamental welcome label. Settings uses a dark capability context panel beside the account form. Long selectors, source disclosures, consent, errors and destructive-action safeguards remain.

## Verification

- Frontend production/TypeScript build passed; ESLint passed; `git diff --check` passed. No dependency, API-client, backend, authentication, migration or deployment file changed.
- Broad regression: 74 passed, one optional live-provider skip, one new-test fixture failure. The new test initially omitted the existing required professional headline; the application correctly blocked submission. The fixture now supplies it. Final focused run: **3 passed**, covering real PDF/DOCX autosave/export, native choice keyboard/persistence and the shared workspace/letter workflow. Across these runs, all 75 enabled frontend cases selected for this task passed.
- Two pre-existing live-data integration cases were explicitly outside this frontend gate: `expanded authorized India feeds...` (assumes every external feed is UP) and `real public and personalized compensation pagination...` (assumes identical live counts). Their backend assertions were not weakened. No claim is made that those live provider/count assumptions currently pass.
- Thirty route/viewport combinations were captured at 1440/768/375px. After refinement: zero observed horizontal overflows and zero JavaScript page errors, versus one tablet overflow before. The rapid initial sweep reached the existing request limit near its end; affected populated views were recaptured after the limit window, with no HTTP errors in that focused capture. Limits were not disabled.
- Default discovery shows zero closed selects versus three before; advanced filters still work and persist. The first mobile job moves from roughly 726px to 629px; tablet from 590px to 507px. Desktop intentionally trades some list density for the navy context header and visible sorting (first job roughly 511px versus 394px).
- A separate final browser check measured five headers: heading contrast 15.94:1, subtitle 9.72:1. It verified an actual saved PDF rendered on a 375px phone viewport, state retained across edit/document switches, and Escape closing a real job dialog. No page errors or horizontal overflow. The native-choice test also checks 844×390 landscape and 768×1024 tablet layouts.
- Existing tests verify hero load/refresh/return, reversed SVG scroll progress, interactive examples, reduced motion, real resume imports/version review/LaTeX preservation, auth expiry, saved searches, applications, letters and interview practice. No live AI call, real-recipient message or employer application submission was performed.

## Affected files

Runtime: `frontend/src/App.tsx`, `BrandIcon.tsx`, `ChoiceField.tsx`, `ResumeBuilder.tsx`, `ResumeStudio.tsx`, `Workspace.tsx`.

Styling: `frontend/src/studio-theme.css`, `design-system.css`, `product.css`, `workspace.css`.

Tests: `frontend/e2e/studio-choices.spec.ts`, `expanded-discovery.spec.ts`, `resume-builder.spec.ts`, `resume-studio.spec.ts`, `saved-search-filters.spec.ts`, `workspace.spec.ts`.

This document: `frontend/UI_UX_UPGRADE.md`. Browser tooling, screenshots and private synthetic credentials are ignored artifacts under `target/studio-review` and `target/studio-*.mjs`; root verification logs are ignored `studio-*.log` files.

## Limits and follow-up

Chromium desktop/tablet/phone and one landscape viewport were checked; real-device Safari/Firefox and manual screen-reader assessment remain. The two live-data integration assumptions require their own data-quality/operations review. This is verified frontend work, not public-release certification. Historical unused CSS and legacy overview markup can be consolidated separately without mixing that refactor with product behavior changes. No commits, pushes or deployment are performed for this update.

Final cleanup: the owned visual-review account and its private data/credential file were removed. Zero temporary test-admin grants remain. Backend health UP and frontend HTTP 200 were confirmed. The unrelated `skills/` directory is preserved. The final compact editor was inspected with a real rendered mobile PDF visible in the first viewport.


## Resume tailoring and control follow-up — 2026-11-03

The reported unchanged output had concrete contributing causes: the editor always selected local refinement, local editing recognized only a narrow set of statement forms, and the evidence guard rejected ordinary inflections such as testing/tested. Local mode intentionally does not rewrite already strong content. Successful generation also displayed the same success message for an unchanged copy.

ResumeRevision now recognizes first-person experience statements and common responsibility lead-ins, refines supported wording and normalizes conservative verb inflections. Original facts, numbers, negation, assistance/ownership and section evidence constraints remain checked. New regressions reproduce the former failures and reject invented technologies, stronger ownership, changed quantities and evidence transferred from unrelated blocks. The shared normalization continues to feed honest relevance comparisons and PDF validation; wording alone need not increase the score.

When the existing server reports a configured provider, the editor initially selects AI tailoring; a deliberate selection overrides that default and explicit request consent is still mandatory. No server AI setting or key was changed. Local and AI descriptions now explain their actual scope. An unchanged result is visibly identified, and the backend distinguishes absent editable statements, rejected edits and a provider/local no-change result. Saved originals, exact snapshots, review, revisions and exports remain separate.

Interview tracks and default resumes now use native radio choices with SVG check indicators. Location/links, resume inspection and practice hints use labeled Show/Hide buttons with aria-expanded/aria-controls; the content remains mounted to retain edits. Saved answers are a visible library rather than a disclosure. Profile import uses an accessible, styled file input and its PDF limit matches the 1 MB extractor; text/LaTeX retain the existing 2 MB limit. Unsupported LaTeX PDF actions are disabled while reviewed source download remains available.

The contrast audit found secondary links, cover-letter metadata, step numbers and hover labels below the intended text threshold. Their tokens and selectors were corrected against actual backgrounds. Input and upload boundaries now have at least 3:1 contrast against their white/context surfaces. Interview and Profile retain the navy, slate-blue and white working-surface hierarchy. Home choreography, routes, authentication and application safeguards are preserved. A narrow-phone check also found an internal selected-label overflow in work preferences; those three choices now use a readable vertical arrangement.

Additional/updated implementation: ApplicationProfile.tsx, InterviewPractice.tsx, Disclosure.tsx, ChoiceField.tsx, BrandIcon.tsx, App.tsx, Workspace.tsx, ResumeStudio.tsx, ResumeChanges.tsx, studio-theme.css; backend ResumeRevision.java and ResumeDraftService.java. Regressions are in ResumeRevisionTest, tailoring-refinement.spec.ts and the existing resume, profile, interview and job-workspace tests. Deterministic browser cases now explicitly select local mode rather than depending on server configuration. No dependencies, database schemas, API contracts, authentication code or private environment files changed.

Verification: all-enabled Java 21 backend suite passed 389 tests with zero failures/errors/skips. One opt-in live provider check sent only synthetic resume text and passed: one actual saved wording change, no unsupported terms, unchanged original, and a truthful zero-point relevance delta. The real local import/edit/save/reload and explicit unchanged-copy cases passed. The first broad browser run found a stale library selector and an omitted local compiler startup override; the selector and development-session startup were corrected, then all three affected browser flows passed, including actual compiled LaTeX and the disabled-compiler UI contract. Production/default compiler and AI settings remain unchanged.

The latest focused visual audit inspected six populated routes at 1440, 768 and 375 px: 18 views, zero horizontal overflow, zero JavaScript page errors and zero low-contrast direct-text findings in the measured states. It excludes gradient/pseudo-element interpretation and is not a complete accessibility certification. Reduced motion, keyboard radio behavior, disclosure persistence and a phone landscape viewport are covered by browser checks. Screenshots/logs are ignored local artifacts; the owned visual-review account and its credential file have been removed.


Final gates: production build/type check and lint passed. `tailoring-full-backend.log` and the 79 fresh Surefire XML reports record 389 tests, zero failures/errors/skips. `tailoring-final-browser.log` records 77 passed/one opt-in provider skip; the live provider case separately passed in `tailoring-real-provider-browser.log`. As in the preceding frontend audit, two pre-existing live feed/count integration assumptions were excluded rather than weakening their assertions. `tailoring-final-layout.log` passed all three affected cases after the final work-preference layout change, including internal choice-bound checks at 375/768/1440 px. `tailoring-final-targeted.log` passed all three formerly affected job-tool/LaTeX/Profile cases. The final contrast capture has 18 views, no page errors, no document or internal choice overflow and no low-contrast direct-text findings. Logs are ignored root `tailoring-*.log`; screenshots/metrics are ignored `target/studio-review/after` and `target/tailoring-contrast.json`.

Cleanup removed the exact orphaned public job/private account created by the earlier timed-out synthetic job-workspace fixture, through the existing account/catalog APIs. Its short-lived cleanup administrator was demoted and deleted; zero temporary audit-admin grants remain. Other users, shared provider listings, applied migrations and unrelated `skills/` were preserved. Backend health UP and frontend HTTP 200 were confirmed. Local LaTeX compilation is enabled for the restored development session only; default/production configuration remains unchanged. No commits, pushes or deployment were performed. Physical Safari/Firefox and a full manual accessibility audit remain outside this verification.


## Consistent disclosure controls — 2026-11-03

Replaced remaining browser-default disclosure triangles throughout the portal with a shared right-aligned plus/minus affordance, quiet surface/border states and visible keyboard focus. Existing details/summary elements, open defaults, onToggle callbacks, hidden-content behavior and form state remain native and unchanged. This covers Settings security/account downloads/deletion, resume editing/analysis/source panels, PDF text access, job details/pay conditions, application materials/activity, source health, saved searches and optional notification/feedback panels. Header menu carets were replaced by the existing SVG family’s Menu/Profile icons; the redundant legacy account caret was removed. Resume badges remain single-line on narrow screens, and indicators align right in both plain and badge-bearing headings.

Changes for this batch: studio-theme.css, ProductHeader.tsx, BrandIcon.tsx, one legacy App.tsx caret, and disclosure-controls.spec.ts. No backend, endpoint, database, authentication, submission or extension permissions changed. The implementation uses existing CSS and native browser controls with no new dependency.

Verification: production/type build, lint and diff checks passed. disclosure-final-browser.log records 15 passing selected browser cases, including actual password change, encrypted export/deletion, source onToggle collection UI, job/pay details, preparation review, saved-search editing, notification/feedback states, interview persistence, real structured PDF/DOCX and original-template LaTeX exports. The final focused disclosure test passed again after the last layout correction: Enter/Space toggling, retained typed values, native marker suppression, header menus, 1440/768/375 px overflow checks and a one-line badge assertion. The initial new test needed to open the existing mobile resume library before selecting its document; this fixture omission was corrected. Screenshots disclosure-settings-{1440,768,375}.png, disclosure-settings-collapsed.png and disclosure-builder-phone.png were inspected under ignored target/. Remaining owned disclosure fixtures from that initial timeout were deleted through the authenticated account API, and zero temporary audit-admin grants remain. App HTTP 200/backend UP were confirmed. No commits, pushes or deployment. Physical Safari/Firefox verification remains outside this Chromium check.
