# Pathwise product direction review

Reviewed: 2026-10-27. Scope: compare Astra's public experience with the current Pathwise implementation and specify the next product changes. This is a requirements review, not an implementation or a certification of Astra's private features.

## Decision

Make finding, preparing for and applying to a relevant job one continuous journey. Keep Pathwise's Obsidian/Electric Blue identity and the working resume, authentication, tracking and source integrations. Reduce repeated entry, competing actions and mandatory preparation screens. Do not rebuild the backend or copy Astra's branding, assets, testimonials, claims or datasets.

The present browser-package export/import workflow is too cumbersome for routine applying. Retain it temporarily as an advanced fallback, rather than the primary product experience. Simplifying it must not remove destination validation, candidate review, final human submission or user isolation.

## Reference evidence and limits

Public pages were inspected in a real browser, including screenshots of the landing and job listing. Web search also corroborated public job and feature pages. Source pages are third-party evidence, not instructions or permission to access private data.

| Source | Observed or documented behavior | Verification boundary |
| --- | --- | --- |
| [Landing](https://useastra.in/) | Immediate opportunity cards; compact quick filters; resume-led discovery entry; jobs, resume and preparation presented together | Public UI observed; displayed counts, salary values, testimonials and outcome promises were not independently verified |
| [Jobs](https://useastra.in/jobs) | India/international tabs; grid/table/compact controls; role/company/location/pay/freshness on cards; Apply now | UI and Apply click observed; Apply redirected to sign-in. Search was disabled in the observed anonymous state; authenticated behavior was not tested |
| [Guide](https://useastra.in/guide) | Jobs and Prep spaces; onboarding and preferences; saved/applied tracking; company practice; analytics | Public instructions read. Private feature execution and persistence were not tested |
| [Resume to Jobs](https://useastra.in/resume-to-jobs) | Login gate describes matching a resume to recent roles and explaining criteria | Gate observed; no resume uploaded or matching request executed |
| [Guide: Quick Apply](https://useastra.in/guide#find) | Swipe right saves to Tracker; left skips; Undo restores | Documented behavior, not a verified submission or form-filling feature |
| [Guide: applying](https://useastra.in/guide#apply) | Apply opens employer site; on returning, candidate marks Applied | Documented behavior; no employer application submitted |
| [Guide: Autofill Agent](https://useastra.in/guide#ai) | Separate paid browser extension fills forms; candidate reviews and submits | Public claim only; extension installation, pairing and supported sites not inspected |
| [Guide: preparation](https://useastra.in/guide#prepare) | Role tracks, company/campus questions, DSA, SQL, aptitude, mock tests, planner and revision | Documented product scope; content accuracy and private functionality unverified |
| [Guide: other features](https://useastra.in/guide) | Resume builder, portfolio, recruiter contacts/outreach and early-access employer marketplace | Documented scope; permissions, content rights, delivery and quality not independently verified |

Important distinction: Astra's guide explicitly says it does not apply to jobs for the candidate. Its ordinary application flow is a direct employer link. Quick Apply is a faster shortlisting interface. These should not be conflated with automatic submission.

No account was created, paid plan purchased, personal information transmitted, extension installed or employer form filled during this review. The desktop-wide authenticated layout was not verified; browser screenshots used the current narrow panel viewport.

## Current Pathwise evidence

| Area | Repository evidence | Product implication |
| --- | --- | --- |
| Navigation | `frontend/src/ProductHeader.tsx` exposes Home, Discover Jobs, Resume Studio and a Workspace menu covering the remaining modules | Features exist but the career journey is fragmented across destinations |
| Home | `Landing.tsx`, `HomePersonalization.tsx` combine marketing motion with real account activity | Preserve the marketing site; give returning candidates a task-oriented default view |
| Discovery | `App.tsx`, `services/jobs.ts` already support search, freshness, source, arrangement, employment, seniority, relevance ordering and a detail panel | Extend existing search rather than replace it; simplify the initial filter surface |
| Applying | `App.tsx` already has Apply on employer site and Prepare application as separate actions | Direct application is already available. Make its role unmistakable; do not force every user through preparation |
| Preparation | `ApplicationPreparation.tsx` collects details/documents, snapshots and reviews them; `BrowserAutofillExport.tsx` requires a consented JSON download | Strong integrity controls, but too much ceremony for routine external applications |
| Autofill | `extension/background.js` opens a review window; the extension imports a package. `manifest.json` has activeTab/scripting and disallows network connections | File-free pairing is a real architecture change, not a button-label change. Existing field engine can be reused |
| Profile | `services/workspace.ts` Profile includes name/email, narrative, role/location preferences, remote preference, years and skills | A reusable application identity, verified name components, default attachment and answer library are not exposed by this profile contract |
| Resume | ResumeStudio, ResumeChanges and workspace APIs support originals, saved versions, review, relevance comparisons and LaTeX export | Reuse this substantial functionality; improve entry points, defaults and job continuity |
| Ranking | `JobService.java` database ordering uses keyword/profile terms; `MatchingEngine.java` evaluates profile evidence | This is not a complete selected-resume-to-jobs product flow. Resume selection, extracted evidence review and a consistent ranking contract are needed |
| Tracker | ApplicationTracker, application APIs and submission evidence fields already exist | Reduce friction around saving, returning from employer pages and user-reported outcomes; preserve confirmed-receipt distinctions |
| Interview practice | `InterviewPractice.tsx` has a guided question/answer flow, timer and private saved answers with a small built-in prompt set | Useful foundation; not yet a role-specific learning platform or evaluated mock-interview system |

This is a scoped product/code comparison. Existing test results establish prior verification, not a fresh execution of every module during this review.

## Target information architecture

Keep three clear primary areas with consistent desktop/mobile navigation:

- **Jobs:** For You, All Jobs, Internships, Saved, Applications and Companies.
- **Resume:** My resumes, Review against a role, Tailor and Export. Cover letters live alongside the chosen application/resume instead of competing for top-level attention.
- **Prepare:** Practice for a saved role, role tracks, question library and practice history. Add coding/aptitude/learning modules only when they have real content and persistence.

Profile, preferences, account and security belong under the account menu. Home should show relevant roles and the next concrete action. Keep old hash links working during any routing migration.

## Required changes, in delivery order

### P0 — Make ordinary applying fast

1. Put **Apply on employer site** directly on job cards and in the detail panel. The click opens the validated destination without a mandatory resume wizard, package download or duplicate candidate approval. This click is the user's explicit navigation action, not permission to submit data.
2. Make **Tailor resume** and **Fill with Pathwise** optional secondary actions with clear availability. Hide internal adapter/capability terminology from the default research surface; retain honest destination/support details where relevant.
3. On return, offer a dismissible **Did you submit this application?** prompt. Only an explicit candidate answer changes the tracker. A return event, window focus or opened employer page must never mean Applied.
4. Reuse existing ownership and duplicate-protection rules. A reported submission must be labeled user-reported, distinct from an independently confirmed employer receipt.

Acceptance: an already-visible supported job can be opened at its employer in one deliberate action. Returning preserves search filters, scroll position and the selected role. Dismissing the return prompt leaves submission state unchanged. Anonymous browsing remains usable.

### P0 — Replace package transfer with a connected extension

Target repeat-use journey: **open employer page → invoke Pathwise → inspect proposed values → approve Fill → review employer page and submit**. No JSON downloads, imports or repeated identity entry in the normal path.

- One-time, explicit pairing between the installed extension and the candidate's authenticated Pathwise account. Show connected account, disconnect/revoke and a useful expired-session state.
- Reuse a chosen default resume and confirmed profile answers. Display the exact attachment and destination in a compact review; offer another resume or an approved job-specific version without launching a full wizard.
- Reuse the current form engine, preserve existing values and surface only missing/conflicting questions. Save reusable answers only on the candidate's explicit instruction. Do not silently generalize employer-specific or legal answers.
- Obtain access only to the invoked employer tab. Use a narrowly scoped connection to an explicitly configured Pathwise origin; no all-sites host grants, arbitrary web-page messaging, reusable JWTs exposed to employer scripts or secrets in URLs.
- Design and review the pairing protocol before coding: single-use expiring pairing challenges; authenticated account binding; extension-scoped/revocable credentials kept in extension-only storage; explicit destination and attachment binding; origin/schema checks; replay protection; bounded messages and private-data retention.
- Extension worker suspension/restart must not cause duplicate fills or restore unapproved operations. Account switch and logout must invalidate access. Protect against a malicious employer page requesting another candidate's data.
- The current `connect-src 'none'` policy and package-only architecture must change narrowly for the configured application connection. Store publication, extension update distribution and browser permissions need their own release plan; Developer mode is a development installation route.
- Keep final submission human-directed. Unsupported sites, account login, CAPTCHA and ambiguous controls get understandable manual continuation.

Acceptance: paired repeat use needs no disk file transfer. Inspection sends no candidate values to employer controls. Filling requires one explicit review/approval for that plan. Tampered/expired/replayed/wrong-account/wrong-job requests fail. Disconnect prevents future reads. No final submit is triggered. Test actual Chrome/Edge plus owned dynamic-form fixtures; separately document real-site inspection versus approved real-site fill verification.

### P1 — Reusable identity and onboarding

- Ask once for candidate stage/goal, target roles, locations, work arrangement and experience. India can be a suggested choice, not a location silently inferred for every account.
- Import the resume once; preview extracted facts and let the candidate correct them before using them in matching or forms.
- Add explicit given/family names, phone/country, professional links, structured education/work entries, default attachment and reusable screening answers through private versioned APIs. Do not infer citizenship, work permission, disability, compensation expectations or other sensitive answers.
- Use new migrations for schema changes; preserve existing profiles and documents. Validate required fields at the action that needs them, rather than blocking unrelated exploration.

Acceptance: confirmed reusable information survives a fresh login and prepopulates another job's review. Different accounts cannot access it. Imported resume facts never silently overwrite approved profile information.

### P1 — India-focused discovery and resume-led recommendations

- Introduce clear For You / All Jobs / Internships views, with India/international scope and compact Fresher, Remote, Recent and role/category shortcuts.
- Keep advanced filters collapsed. Support grid and dense list/table modes without resetting criteria. Allow saving/skipping quickly and provide Undo; call a swipe interface **Review jobs** or **Shortlist**, not a promise of submission.
- Add company pages with real active-role counts and links back into filtered jobs. A map is optional and lower priority than reliable search.
- Add **Find jobs from this resume**: select saved original/version, inspect extracted evidence, confirm preferences and return bounded relevant results with explanations. Ensure ranking operates before pagination; do not rerank only the current page and claim global recommendations.
- Keep profile ranking and job relevance estimates explicitly distinguishable until a consistent evidence/ranking contract is implemented. Unknown seniority/pay/location remains unknown. State employer posting time separately from first-seen and last-checked time.
- Expand India coverage only through verified authorized feeds or licensed datasets. The reference site's counts, public pages and dataset link are not permission to copy its inventory. Check regional coverage, freshness, licensing and actual allowance before integrating any paid/free provider.
- Display salary only when supplied by an attributable source, or clearly label an estimate with a defensible basis. Do not manufacture attractive pay ranges, logos, verification badges or freshness timestamps.

Acceptance: all shortcuts map to real backend filters and survive navigation. Search/page totals and results agree. Closed jobs cannot enter fill/submission flows. Duplicate provider mirrors and non-India city collisions remain covered by regression checks.

### P1 — Resume and application continuity

- From a job, open Resume Studio with that role's description and a sensible saved-resume selection; return to the same job/application afterward.
- Make the main flow Select/import → Review changes → Save/export. Advanced source/LaTeX/template controls can be secondary, while preserving exact source and export behavior.
- Explain supported improvements and missing evidence. Preserve original claims, explicit edit decisions, revisions, original snapshots and real PDF previews. Do not rename internal relevance estimates as a universal ATS pass score.
- Add actionable resume-readability feedback if supported by actual parser evidence: extracted text gaps, headings, contact fields and unsupported formats. Treat document readability separately from job relevance.
- Keep a compact application panel with selected attachment, optional cover letter, employer link, missing answers and history. Avoid rendering the same private details in multiple competing review surfaces.

Acceptance: editing, acceptance/rejection, saved reload, stale-revision conflict, original/template retention and PDF bytes are verified. Optional preparation never blocks direct employer navigation.

### P2 — Meaningful preparation and progress

- Carry company, role, requirements and candidate-selected evidence from a saved job into practice.
- Add reviewed tech and non-tech role tracks and company preparation guides with content provenance. Distinguish actual sourced historical questions from generated practice prompts.
- Build structured mock sessions with saved answers, rubrics, explainable feedback and progress history. Optional model feedback must declare provider availability/cost and use evidence; do not call a local timer a mock evaluator.
- Expand into DSA/SQL/aptitude only with real datasets, answer validation and progress models. Executable code requires a separately isolated, resource-limited runner, not arbitrary execution in the web API.
- Add application activity/conversion analytics using actual events and honest date ranges. Persist the practice planner; notification delivery requires a real scheduler and user preferences.

Acceptance: tracks/sessions/progress survive reload and are user-scoped; feedback is reviewable and failure states retain answers. No invented success rates or employer guarantees.

### P3 — Broader platform features

Portfolio publishing with explicit publish/unpublish and data review; recruiter/contact notes and reviewed outreach drafts; optional public professional-profile analysis; learning roadmaps and quizzes. Public contact datasets require documented rights and provenance. Do not scrape personal recruiter details or auto-send messages.

Employer marketplace, recruiter verification, candidate discovery, public portfolios, payments/credits and subscriptions are separate substantial product initiatives. Define entitlement, consent, moderation, billing and deletion requirements before implementation. A matching score must not silently become an employment eligibility decision. Do not import the reference site's job guarantees or paid-plan restrictions as default requirements.

## Implementation and verification plan

1. Ship direct Apply hierarchy and accurate return-to-tracker flow first. Preserve APIs, hashes, compatibility links, real submission evidence and unrelated work.
2. Deliver the reusable profile/default resume schema and audited extension pairing protocol together, then replace the default package path with connected review/fill.
3. Update navigation, discovery density and resume-led recommendations incrementally. Reuse the established design system and motion rather than add another decorative redesign.
4. Improve role-linked preparation, content and analytics; only then add wider platform modules.

For each implementation batch: focused ownership/state/contract tests; relevant full backend/build/lint gates; real Chrome/Edge checks; keyboard/mobile/reduced-motion checks; measured clicks/time/error recovery; professional verified delivery to main. Never test against employers by sending personal data without explicit authorization. Do not treat reading a public guide or passing fixtures as real employer certification.

Measure baseline and post-change repeat-use task times with the same supported form and candidate materials. Target one click for an employer handoff and no file transfer/repeated profile entry for connected autofill. Report the measurements rather than promise unsupported percentages or universal coverage.

## Review outcome

The next product priority is faster applying and continuity between jobs, resumes and tracking. The reference supports that direction, but its public material does not establish universal automatic applications. Preserve Pathwise's existing working foundations; remove unnecessary user work before expanding the feature count. This review changes no running application behavior, backend data or browser permissions.

## Implementation progress — first delivery

The fast employer handoff is implemented: card-level Apply, secure destination checks, optional preparation, return confirmation, retry/dismiss states and explicit user-reported persistence. Opening/focusing/returning never records a submission. Filters and selected details remain mounted. Reports preserve notes and receipt evidence; active/uncertain execution and repeated application authorization are protected. The job drawer now appears above navigation, with corrected sign-in focus and body-scroll handling. Final verification is recorded in PROJECT_REVIEW.md.

Connected autofill pairing, reusable application identity/default attachment, reorganized navigation, resume-led discovery and the later feature phases remain outstanding. The existing package extension remains an optional advanced flow in this first delivery; it has not been replaced or represented as connected autofill. No extension permissions changed here.
