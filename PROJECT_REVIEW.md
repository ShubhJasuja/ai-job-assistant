# Pathwise project review — completed 2026-10-23

This review covers the current working tree, including substantial changes that were already uncommitted when inspection began. It is a code review plus focused regression verification, not a complete penetration test or production certification.

## Architecture and current capabilities

The Java 21 / Spring Boot 3.5.16 backend uses MVC controllers, Spring Security JWT authentication, JPA repositories, PostgreSQL/Flyway migrations, and Redis configuration. The React 18 / TypeScript / Vite frontend is concentrated in `frontend/src/App.tsx`, with Axios clients in `frontend/src/services`. The local configuration defaults to API port 8080, UI port 5173, PostgreSQL 5433, and Redis 6380.

| Area | Implemented | Remaining |
|---|---|---|
| Discovery | Greenhouse ingestion; opt-in Lever/RSS; normalized skills; database-filtered public search with offset pagination; suggestions; deterministic matching; saved/hidden/applied states | Personalized discovery still computes every matching result before slicing; suggestion prefix/alias parity; broader approved provider coverage; anonymous bookmarks across pages |
| Source reliability | Bounded retries and jitter; source failure registry; complete-refresh checks; `last_seen_at` reconciliation; V15/V16 migrations | Per-board health/reconciliation, concurrent refresh coordination, circuit breaking, rate-limit handling, operational alerting |
| Authentication/profile | Registration/login, JWT, profile persistence, trusted-origin CORS, current-user service | Refresh exchange/revocation, expiry UX, rate limiting, stronger validation, production secret enforcement |
| Applications | User-scoped list, creation, status transitions, audit events, mark-as-applied tracking | Complete notes/history UI, follow-up dates, reminders, recruiter history, tags |
| Resumes/AI | Resume CRUD and ownership checks; analysis/tailoring provider abstractions; AI disabled by default | Reviewed versions, comparison/accept/reject, job-specific persistence/export, verified optional provider integration |
| Cover letters/interviews | Persistence endpoints and ownership foundations | Cover-letter creation currently passes null job/profile to provider; request job context is not implemented; complete review UX |
| Assisted applications | Draft/version approval foundation and fixture tests; automation service deliberately returns false | Approved site adapters, URL controls, end-to-end approval UX; no universal application submission feature |
| Alerts/operations | Actuator and source status details; local Compose dependencies | Saved-search notification delivery, CI gates, production deployment/backup/restore runbooks, monitoring and privacy/deletion policy |

## Confirmed bugs fixed in this review

| Priority | Evidence | Fix |
|---|---|---|
| High | `ApplicationService.getEventHistory` queried events by application ID without ownership validation | Require authenticated user ID from controller; verify owner before querying; return 404 for missing/other-owner applications |
| High | `InterviewPreparationService.create` accepted any existing resume ID | Require the resume to belong to the current user |
| High | `JwtService` validated access and seven-day refresh tokens identically | Issue explicit token purpose and accept only access tokens for API authentication; older tokens require sign-in again |
| High | `User.passwordHash` was serializable through entity-returning endpoints | Exclude hash from JSON and generated `toString` |
| Medium | Profile child objects and job skills had serializable back-references | Ignore child-to-parent JSON references to prevent recursive responses |
| Medium | Live audit-history JSON failed while traversing Hibernate proxy relationships | Return an explicit `ApplicationEventResponse` containing event fields only; controller and live browser tests cover the response |
| Medium | `JobSourceIngestionWriter.deactivateNotSeenSince` invoked a modifying query outside a transaction | Add a service transaction and a regression test with no surrounding test transaction |
| Medium | `App.tsx` applied literal substring filtering after the API's synonym/multi-term search | Treat server matching as authoritative; retain only the anonymous-bookmark local filter |
| Medium | `ApplicationService.isValidTransition` blocked OFFER before consulting its permitted WITHDRAWN transition | Allow the documented withdrawal and test its audit record and terminal behavior |
| Medium | Catch-all error handling converted explicit HTTP status exceptions to 500 | Preserve `ResponseStatusException` status; anonymous API requests now receive 401 |
| Test defect | Existing browser test expected a nested job in the flattened application DTO and assumed a newly-created job was on the first page | Assert `jobId` and explicitly filter for the test company |
| Local configuration | Live registration failed because the configured JWT signing key was below the library's 256-bit minimum | Generate a new local development signing key in ignored `.env`; restart with that key; no key value included here |
| Medium | `JobText.employmentType` treated the substring `intern` in internal/international/internet as an internship | Match explicit internship/contract words; two regression tests pass. Existing ingested classifications are corrected on a subsequent successful source refresh. |

## Prioritized remaining work

1. **Security and API contracts:** enforce production signing-secret requirements; add auth input validation and rate limits; implement refresh/revocation deliberately; replace entity responses with explicit DTOs; improve business-error status mapping. `SecurityConfig` still permits authenticated users to mutate the shared job catalog and trigger global matching/refresh; define the intended role policy before restricting this behavior.
2. **Discovery scale/correctness:** `JobDiscoveryService.discoverPage` still calls `discover` and then `subList`; database filtering alone does not bound matching work. Persist/cache scores or design database pagination with stable ranking and user-state filters. `JobService.searchSuggestions` queries only start/space boundaries and derives aliases only from matching titles, so punctuation and alternate-role prefixes need dedicated regression coverage.
3. **Feed coordination:** prevent overlapping refreshes and scope reconciliation to configured boards; `Retry-After` currently caps delays to two seconds and needs a deferred retry policy for longer provider limits. Health currently reports UP with failure details rather than defining readiness separately.
4. **Complete user journeys:** resume review/export, application notes/history/reminders, persisted searches/alerts, expiry recovery, accessible modal behavior, anonymous saved jobs beyond the loaded page.
5. **Release assurance:** add CI and deployment/restore documentation; expand tests that currently only assert bean existence or mocked missing-record errors; audit dependencies and the production container; review public health details and production debug logging. No release readiness claim is supported yet.

No commits, pushes, database resets, volume deletions, paid AI activation, or external application submissions were performed. Existing migrations were preserved. Test-created records are distinct from existing user data.

## Verification

- Initial focused search/feed/CORS suite: 21 tests passed.
- New focused backend security/serialization/transaction regressions: 12 tests passed.
- Frontend production build and lint passed.
- Browser search regression: passed using mocked API responses (synonyms and multi-field matching).
- Final `mvn package`: **92 tests passed, zero failures/errors/skips**, including disposable PostgreSQL/Flyway migration verification and the audit-history DTO fix. The packaged JAR is running on port 8080 with AI explicitly disabled.
- Live public search returned 24 of 2,680 active jobs; invalid page size returned 400; anonymous private-data access returned 401; frontend returned 200. Counts change as feeds refresh.
- Final live browser suite against the packaged JAR: **5 passed** with `npm run test:e2e -- --workers=1`: suggestions/filters, empty/error states, persisted mark-as-applied tracking and audit-history JSON without password hashes, missing/invalid credentials, and mocked synonym/multi-field regression. Test listings were deactivated by teardown; test accounts and audit records remain.
- Final health check: UP; frontend HTTP 200 on port 5173; public search returned 24 of 2,668 active listings (catalog count can change).
- The five-worker run timed out waiting for personalized discovery; serial success is functional verification, not a concurrent-load performance pass. Early attempts also exposed startup timing and the local signing-key configuration problem described above.

Build note: Java 25 class files were observed in `target/classes` while Maven runs Java 21; the running VS Code Java extension uses Java 25. A clean Java 21 Maven build resolves stale output. Configure IDE compilation to match Java 21 or use separate output directories to prevent recurrence.

## Workspace implementation update — 2026-10-23

This section supersedes the earlier incomplete-feature inventory for the working tree. No commits or pushes were made. Existing data and applied migrations were preserved; V17 adds private workspace documents and application follow-up fields.

### Implemented workflows

- Discovery: newest-first database pagination for public and personalized results; optional 1/7/30-day date windows; source confirmation timestamp; safe employer-site application links. Live check on October 23 returned 184 listings in the seven-day window. Source dates depend on provider metadata (the existing Greenhouse connector falls back to its updated timestamp when first publication is unavailable); this count is not a guarantee that every listing was first published in that window.
- Account: separate registration fields for name, target role, preferred location and password confirmation; professional profile editing; validation and session-expiry handling. Selecting a private page while signed out opens authentication and returns to the requested page after sign-in.
- Resumes: private base documents, text/PDF import (PDF text extraction, up to 1 MB and 20 pages), formatted text preview, job-specific manual tailoring and skill prompts, saved versions, exact-content approval, text export and browser print/PDF. Raw PDFs are not stored, original layouts are not reproduced, scanned/encrypted PDFs and DOCX import are unsupported. AI stays disabled by default.
- Applications: persisted notes, recruiter/contact, tags, follow-up dates, permitted stage transitions, and audit timeline. Employer-site links are the application handoff; no unattended submission is implemented.
- Saved searches: persisted keyword/company/location/skill/remote/date filters plus in-app personal reminders. Email/webhook notifications remain unimplemented.
- Cover letters: private draft library, role context, letter editor, word count, letter preview, saved review status, and text export.
- Interview preparation: question bank, role-skill prompts, separate situation/task/action/result fields, persisted answer library, and practice view. These are deterministic preparation prompts, not AI evaluation.
- UI: distinct task-specific pages, search header replacing Workspace/Overview breadcrumbs, persistent page URLs, unsaved-edit protection, dialog keyboard handling, desktop and mobile layouts. Signed-out private pages no longer duplicate the same promotional cards through normal navigation.
- CI definition: Java 21 clean verification plus frontend build/lint added in `.github/workflows/verify.yml`; remote CI has not been executed.

### Remaining release work

This is a functional local MVP expansion, not production certification. Remaining work includes email verification/reset/revocation and rate limiting; managed deployment/TLS, secret rotation and backup/restore exercises; notification delivery; approved per-site assisted-application adapters; original-format resume rendering and richer version diff/export; deeper accessibility/browser coverage; dependency/security auditing; and privacy/retention/deletion operations. Personal document versions are editable and edits invalidate approval. New resume versions now capture an original-content snapshot; older versions without that snapshot fall back to the current base resume. The legacy unbounded discovery endpoint remains available. Source update dates must be distinguished from first-publication dates before using them as a strict freshness guarantee.

### Verification

- `mvn package`: 101 backend tests passed, zero failures/errors, packaged successfully.
- New tests cover workspace ownership, exact-content approval and approval invalidation; PDF extraction/malformed-size limits; freshness ordering, null dates and page boundaries.
- Frontend production/type build and lint passed. Browser verification includes real registration, private navigation, resume save/reload, cover-letter preview, interview answer persistence, ownership rejection, application tracking, suggestions, and failure states. See the final session report for the last browser test count.
- Local backend health returned UP after restarting dependencies. No production deployment or external application submission was performed.

The final live browser pass caught and fixed a missing GET /api/v1/applications/{id} endpoint. It now returns the application DTO only to its authenticated owner; read/update isolation and client-supplied user-ID rejection have regression coverage.

## Accuracy and India discovery update — 2026-10-23

This section supersedes earlier descriptions of scoring and tailoring. Changes preserve existing data and add migrations V18 (explicit experience years) and V19 (original resume version snapshot).

- Job descriptions are decoded and converted to plain text with jsoup at ingestion and API response boundaries, including existing encoded descriptions. Scripts/styles are discarded and paragraph breaks retained.
- Matching is an evidence score, not a hiring probability. Unknown criteria receive zero points; skill aliases are deduplicated without equating Java/JavaScript or PostgreSQL/SQL. Explicit years replace interpreting a seniority enum as years; dated employment fallback merges overlapping intervals. Existing users should enter years in Profile. Location aliases include Indian cities. Experience and degree parsing remain conservative heuristics, not a calibrated hiring model; listed skills may include optional requirements.
- Discovery defaults to India with a clear all-countries switch. India matches city-only locations; Bangalore/Bengaluru and Gurgaon/Gurugram aliases are supported. Verified Razorpay Greenhouse board added to the existing source set. LinkedIn and Internshala are external browsing links, not ingestion connectors. No unauthorized scraping was added.
- Resume tailoring now has an authenticated, ownership-checked local endpoint independent of paid AI. It prioritizes existing bullet points within their sections using role keywords, reports keyword gaps, and never adds candidate claims. Prose-only resumes may remain unchanged. The editor supports review and manual improvements. New saved versions retain the base text for comparison after later base edits; approval is for the saved content and edits invalidate it.
- Backend package verification: 114 tests passed, zero failures/errors. New regression tests cover HTML decoding, unknown scoring evidence, skill distinctions, experience intervals, India filtering, local tailoring ownership and original snapshots. Frontend build and lint passed. Browser final results are recorded below after live verification.

Remaining limits: rich semantic tailoring requires a separately configured provider; source dates can be updates rather than first publication; regional coverage is still limited to configured feeds; saved-search email delivery and automated application submission remain unavailable. Earlier release-readiness gaps still apply. No production-readiness claim is made.

### Live verification follow-up

- All 8 Playwright browser tests passed against the local backend, including India discovery, encoded descriptions, local tailoring, approval persistence, original snapshots after base edits, application tracking and the workspace pages. Frontend build/lint passed; desktop/mobile screenshots inspected.
- Live complete refresh imported 26 Razorpay listings; India filtering returned 176 catalog rows at this check (counts change; synthetic test records may remain from interrupted tests). Not all Razorpay locations are in India.
- Refresh verification exposed overlapping scheduled/manual work taking over three minutes. Added a per-process atomic guard: overlapping calls return HTTP 409, and the guard is released after failure. Its focused 5-test suite passed. Multi-instance deployment still needs a distributed refresh lock; refresh throughput and asynchronous progress remain operational gaps.
- No external submissions, paid AI activation, commits, pushes or database resets occurred. Test accounts/documents remain isolated synthetic data.

Final package after the refresh guard: **114 backend tests passed**, zero failures/errors; frontend **8 browser tests**, production build and lint passed.

## Resume-only rebuild — 2026-10-23

This section supersedes earlier descriptions of resume UX. User scope was explicitly limited to the resume section.

### Confirmed defects and fixes

- The old Workspace editor shared original/draft state; a selected discovery job forced tailoring mode, so imports populated Proposed version and Save draft required a base resume that had never been persisted. Replaced it with a dedicated ResumeStudio and removed the old resume branch and handlers from Workspace.
- Imports previously extracted text without persisting it. PDF/TXT import now saves a new original automatically; failed persistence leaves extracted text in the original editor for retry. Invalid imports preserve existing content.
- Tailoring depended on a catalog job and its software-heavy skill vocabulary. It now accepts a pasted description for any profession. Successful generation immediately persists a distinct draft, description and original snapshot.
- Original APIs lacked input bounds and returned 500 for ownership failures. Added nonblank/length validation and uniform private-resource 404 responses.
- Stale edits could overwrite newer documents. V20 adds optimistic revisions to originals/workspace items and job-description storage. Resume updates and version approval enforce the expected revision; edits revoke approval. Different-account sign-ins isolate editor state.

### Behavior and AI scope

Originals, job-description input, and review/export are separate steps. New drafts preserve original lines; edits, approval, deletion, TXT export and print/PDF are explicit. Only approved, saved versions export through the UI. No target-job selector exists in the resume flow.

Optional Groq integration uses a separately configured server-side key and defaults off. AI orders evidence by semantic relevance; local mode uses description keywords. The model returns only existing bullet IDs. The server checks a complete unique permutation and rebuilds text from the original, keeping bullet groups in their original sections. This enforces no invented candidate claims. AI wording rewrites are deliberately not offered; paragraph-only input may remain unchanged. Manual edits remain user-reviewed.

AI requires per-request data-sharing consent. Headers are excluded from requests, but bullets/descriptions may still contain personal data. Bounded timeouts, input limits, a per-user cooldown, process concurrency limits, and safe quota/provider errors are implemented. No real key, external AI request, paid-provider activation or submission occurred. Setup, privacy and deployment details are in RESUME_STUDIO.md. Groq free-plan limits and data rules were checked against official docs.

### Verification and release gate

- Focused resume backend suite: 23 tests passed. Full backend package: 124 tests passed, zero failures/errors.
- Browser coverage includes real PDF/TXT import and persistence; reload; non-software descriptions; auto-saved drafts; manual edits; approval invalidation; export; original snapshots; failed import/save/generation recovery; malformed PDFs; ownership; stale-write rejection; disabled AI; mocked quota failure and consent; unsaved navigation; account switching; and mobile overflow checks.
- Frontend production build, lint and E2E type checks passed. Final browser count is recorded below.
- Live Groq quality/availability is still unverified pending the user's key. Original PDF layout, DOCX/OCR, semantic wording rewrites, and multi-instance shared quotas remain unsupported. The full application's existing deployment/security roadmap remains; this is not a blanket production certification.

No commits, pushes, database resets or applied-migration edits were performed. Existing originals and versions are retained; test accounts and documents are synthetic.

Final resume pass: **14 browser tests passed**, frontend production build/lint passed, and the backend remains healthy with the packaged 124-test build. Desktop/mobile screenshots were inspected. AI provider behavior was verified with mocks, not a live key.

## Resume wording, relevance comparison and LaTeX export — 2026-10-24

This supersedes the earlier rank-only resume handover. The user explicitly requested actual wording improvements, an honest before/after relevance comparison and original-template PDF export.

Root causes: both generation modes returned permutations of original bullet IDs, so neither could rewrite wording; browser print rendered a newly styled text document and had no original LaTeX source to preserve.

Changes: local conservative copy edits plus existing within-block ordering; optional Groq evidence-linked wording plans using the complete resume and pasted description, explicit sharing consent, strict lexical/number/negation/structure guards and visible failures. Unsafe changes are retained as original with an explanation. Human review remains essential; lexical guards are not semantic proof. `relevance-v1` uses identical weights for original and proposed text, computes the exact delta, handles unavailable/zero/negative values, and displays actual line changes. Sentence punctuation and dotted technology names are normalized without inventing skill matches.

V21 stores original LaTeX source and per-version immutable source snapshots. Original imports/save and version edits preserve distinct records. Source-span edits retain preamble/macros/layout and recognized inline formatting/hyperlinks. LaTeX edits do not reorder bullets. Unsupported inline commands are preserved rather than flattened. Reviewed revision-specific PDF/TEX endpoints enforce ownership and reject stale/unapproved exports. The optional Docker compiler has no network or host mounts, runs unprivileged with resource limits, and uses no shell escape. PDF checks cover text extraction/order, page count/dimensions, off-page text and overfull compiler warnings. The initial overflow test found a grep escaping defect, corrected before acceptance.

No real user LaTeX file was supplied. A synthetic original/tailored fixture with a custom resumeItem macro, bold text, code, links, and special characters was compiled, extracted, rendered and visually compared. General multi-file/custom-font/template support is not claimed. PDF-only imports cannot preserve a missing original .tex template; the UI clearly identifies plain-text printing for those versions. See RESUME_STUDIO.md for operation and limits. Production compiler-host hardening, distributed quotas, representative user-template validation and the prior application-wide release roadmap remain open.

Verification so far: full package passed 134 backend tests including two actual Docker compiler integration tests; frontend production build/lint passed. Final focused/browser/live-provider results follow below. No commits, pushes, data resets, existing-migration edits or external job submissions.

Final scoring/template focused package: **21 tests passed**, zero failures/errors, including punctuation and Node.js normalization and real compiler checks. Full suite before these final normalization fixes: **134 passed**. Final browser/live-AI verification pending below.

Live acceptance — 2026-10-24: **16/16 Playwright tests passed** against the rebuilt application. This includes actual .tex import/source update persistence, local wording changes, score arithmetic, approval, compiler-backed download, exact source export, stale revision and cross-user export rejection, original preservation and existing discovery/application/workspace regressions. A real Groq request using the user's configured provider and synthetic resume data produced one accepted wording change with zero relevance delta (correctly reported, not inflated); original content remained intact and unsupported-terms checks passed. No personal resume was sent for this test. Frontend production build, lint and E2E type checks passed. Backend health is UP; local UI runs on 5173 and backend on 8080 with the optional PDF compiler enabled for this process. Compiler fixture original/tailored PNGs and desktop/mobile UI screenshots were visually inspected. User-specific template compatibility still requires their original .tex input.

## Production audit remediation — 2026-10-25

The supplied production audit was checked against the existing implementation; see PRODUCTION_READINESS.md for the addressed/partial/open matrix. Preserve all earlier working-tree changes and V1–V23 migrations.

This batch repairs Docker build contexts and same-origin frontend API configuration, excludes secrets and generated data from image/source contexts, restricts global catalog operations and diagnostics to database-backed ADMIN roles (V22), validates production JWT/CORS configuration, bounds legacy reads and request rates, and returns safe API errors. The dormant browser-automation scaffold denies all destinations until an authorized adapter exists. Production PDF remains disabled pending a separately isolated worker; the UI now reports that capability accurately.

Application creation serializes through a per-user database lock and is idempotent. V23 prevents duplicate user/job applications and aborts safely if preexisting duplicates need manual reconciliation; the local preflight found zero duplicate pairs. Referenced original resume deletion returns a conflict without deleting data. Resume relevance-v2 retains the strongest evidence position once, correcting the min/max defect without guaranteeing a positive score or presenting the estimate as ATS prediction.

Live verification uncovered a servlet error-redispatch defect missed by MockMvc: authenticated forbidden requests became 401 after sendError(403). Explicit JSON security responses now preserve 403; regression coverage checks that no servlet error dispatch is requested. Fresh production containers passed migrations, frontend same-origin API routing, public health privacy, ordinary-user denial, administrator OpenAPI generation and the container health executable. The smoke script uses disposable tmpfs databases, never development volumes.

The source archive allowlist test checked 255 entries without local environment files or database dumps. Both application container images built successfully. A Windows JAR file lock during packaging was resolved by stopping the known local backend process before repackaging, then restarting it. No real AI credentials were used for this audit's tests; optional live AI browser coverage remains separately opt-in.

Acceptance results for this batch: final backend `mvn -o test -Dresume.pdf.integration=true` passed **146 tests, zero failures/errors/skips**; frontend build and lint passed. The earlier complete browser run passed **15 tests with one opt-in live-AI test skipped**; after the security-response fix, the added PostgreSQL/browser regression passed six simultaneous application creations with one persisted ID/event and verified ordinary-user 403. Production image smoke and Compose syntax validation passed. Local backend health is UP and frontend returns HTTP 200 on port 5173.

Verification caveat: Surefire reported a fork-JVM shutdown timeout after tests completed (30 seconds after System.exit), despite Maven BUILD SUCCESS. Investigate test context/resource shutdown before treating CI as clean release evidence. The final package was rebuilt successfully after releasing the running JAR's Windows file lock. Browser testing did not exercise a real AI provider in this batch. Full prior browser coverage and the new focused regression were separate runs, not a single 17-test run.

Remaining public-release blockers include hosted PDF isolation, session refresh/revocation and account recovery/verification, distributed abuse controls, semantic AI evaluation, licensed feed expansion, notifications, privacy/data lifecycle, restore drills, observability, load/vulnerability/accessibility review and operational ownership. No commits or pushes were made and no existing database volumes were reset or removed.

## Obsidian & Electric Blue frontend — 2026-10-25

Implemented the supplied visual direction incrementally on existing API-backed workflows. See FRONTEND_REDESIGN.md for component ownership, behavior, verification and explicit boundaries. Added separate anonymous landing experience, shared Sora/Inter blue/obsidian tokens and outlined navigation icons, lazy page chunks, a restrained workspace shell/dashboard, collapsible discovery filters and side drawer, real-data application board/list, responsive resume workflow path, account-scoped spotlight tour, document import summary/drop handling, saved-analysis requirement chips, individual change review/restoration and mobile document comparison. The actual validated PDF remains embedded using the browser's document viewer.

Existing originals, version revisions, approvals, exports, authentication, ownership checks, application transition validation and employer-site handoff are retained. Illustrations are labeled conceptual. No invented testimonials, job counts, matching guarantees, automatic submissions, artificial processing percentages or unverified per-requirement evidence ratings were added. Application board updates use the existing detail editor; drag-to-update is intentionally not advertised. Saved-date sorting awaits reliable API timestamps. Native PDF toolbar support varies by browser.

Final regression run: **19 Playwright tests passed, one opt-in live-AI test skipped**. Coverage includes landing keyboard navigation/reduced motion/mobile overflow, tour replay/dismissal, mobile original/proposed comparison and restored wording, responsive secondary pages, discovery suggestions/errors, application persistence/history/concurrent creation, registration, private-route gating, original import, optimistic revisions/ownership, and actual LaTeX save/approval/PDF export. Backend suite rerun: **146 passed, zero failures/errors/skips** including real compiler integration. Surefire's existing post-test 30-second fork shutdown warning persists despite BUILD SUCCESS; this is not resolved by a frontend redesign. Frontend production build and lint passed.

Visual checks inspected desktop/mobile landing, desktop/mobile Resume Studio and desktop dashboard screenshots. Vite reports initial JS 78.12 KB gzip versus pre-redesign 89.47 KB; lazy Landing/ResumeStudio/Workspace chunks add 2.83/8.71/8.71 KB gzip as needed. CSS increased to 17.24 KB gzip from 12.11 KB. These artifact measurements do not certify runtime performance or WCAG conformance. No paid/live AI provider was called during redesign verification. Local dependencies and app were restarted after interruption without resetting existing database volumes.

Final follow-up: after formatting the new components, the landing and resume tour/import tests both passed again, this time exercising actual single-file drag-and-drop. Production build and lint passed again; final CSS gzip is 17.25 KB (initial JS remains 78.12 KB). Local health returned UP and frontend HTTP 200. No commits or pushes were made.

## Motion verification follow-up — 2026-10-26

Implemented cinematic hero orchestration, SVG brand/path drawing, reversible scroll storytelling and interactive labeled discovery/resume/tracking examples using Motion for React. Resume workflow progress reflects actual saved/context/generated/reviewed state; the tour follows real controls; review, score refresh and export feedback preserve API and PDF behavior. Navigation, dialog/toast presence and persisted application-card transitions share the same easing/reduced-motion configuration. See FRONTEND_REDESIGN.md for file ownership.

Visual review caught and corrected the inherited overflow-hidden rule that prevented sticky storytelling. Browser tests now assert viewport positioning as well as path progression. Initial and lazy landing surfaces use Obsidian. Hero transforms use explicit transform values; anonymous landing visits defer catalog fetching until discovery. Inter and Sora variable fonts are bundled locally (with licenses) instead of a render-blocking external Google Fonts CSS import. Vite's local preview has a loopback API proxy for testing the same-origin production build; deployed routing remains nginx's responsibility.

Full production-build regression after motion/navigation changes: **23 Playwright tests passed, one opt-in live-AI test skipped**. It covers initial/refresh/return hero entrance, SVG progression/reversal, interactive demos, reduced motion, mobile overflow, actual resume progression/import/restore/save/approval, account switching, real LaTeX compilation/export, application persistence and other existing workflows. Backend regression: **146 passed**, zero failures/errors/skips, with the existing Surefire post-test shutdown timeout despite BUILD SUCCESS. No backend business logic changed. Build/lint passed; Motion's client-only directives produce benign Vite warnings. No live AI request was made.

Performance is measured, not certified: initial JS is about 126.55 KB gzip (previous redesign 78.12 KB); the motion runtime adds approximately 48 KB. Pre-font-optimization production sampling recorded a 66.6 ms median frame interval and 150 ms p95 versus a 16.7 ms blank-page control. This does not support a claim of consistent 60 fps; further device/renderer profiling remains necessary. Layout shift was negligible in that sample. Final font and focused visual results are recorded below when available. The prior public-release roadmap remains open. No commits, pushes, database resets or applied migration edits.

Final follow-up — 2026-10-26: after bundling fonts, **6 focused browser checks passed** (hero initial/refresh/return and deferred catalog fetching, sticky path/reversal and demos, reduced-motion/mobile, landing keyboard controls, real resume tour/import/progress/restore/save/approval). The preceding complete production-build run passed **23 tests with one live-AI skip**. Final sampled cadence: median 50 ms, p95 133.3 ms, maximum 316.6 ms; blank control median 16.7 ms; CLS 0. These figures are a remaining performance concern, not proof of 60 fps. Font assets total 81.91 KB; initial JS 126.56 KB gzip, CSS 19.65 KB gzip. Build and lint passed. Recorded hero and scroll demonstrations and desktop/mobile/resume screenshots were visually inspected; the corrected sticky journey remains visible. Local font licenses are included under public/fonts. Local backend/frontend restarted after session interruption; existing data preserved.

## Unified Pathwise implementation — 2026-10-26

The latest request unifies Home, discovery, reviewed application preparation and Resume Studio. See UNIFIED_PRODUCT_PLAN.md for the audit and file map, JOB_SOURCES.md for permitted coverage and source operations, and APPLICATION_ASSISTANCE.md for the employer adapter contract and deployment limits.

Home now remains available to visitors and authenticated accounts, with actual saved roles, application counts, review work and follow-ups. A shared ProductHeader and dark page headings connect existing specialized pages. Existing Home/Overview/Resumes hash links and private deep links remain compatible; successful authentication returns to the requested route or Home. Cinematic landing motion is preserved.

Resume Studio has four animated panels: original, job description, review and export. Parent editor state survives backward/forward movement. Unsaved originals block progression; unreviewed or edited drafts block export. The tour follows newly mounted controls. Originals, revision checks, saved snapshots, local/optional AI wording, comparison/relevance and real LaTeX exports retain their existing backend contracts. No AI request was made in this batch.

Discovery includes source/work arrangement/employment/known experience/application-method filters, persistent source health, publication-versus-check timestamps and provenance. New V24–V26 migrations add health/metadata, reviewed attempts/audit and origins; existing migrations were preserved. Public Ashby Notion and Lever Meesho/CRED feeds were verified before configuration. The first successful live unified refresh fetched 2,898 postings: Ashby 141, Greenhouse 2,692, Lever 65; RSS remains disabled. It added 73 rows, updated four and closed 12 missing Greenhouse postings following a complete refresh. Source health was UP across configured feeds and all six Greenhouse boards. Live public searches returned 164 Greenhouse, 64 Lever and two Ashby India listings. Counts can change.

Exact known ATS posting URLs deduplicate mirrored origins; similar titles and generic application URLs are deliberately not merged. Employer availability takes precedence over RSS mirrors. Incomplete sources retain unseen records; successful Greenhouse/Ashby boards can reconcile separately. Unauthorized LinkedIn/Internshala scraping and guessed board IDs were not added. PhonePe's considered board returned 404 and was excluded. Broader licensed India coverage remains an external dependency.

Application preparation stores a private immutable snapshot of contact details, the exact resume attachment, optional letter and user-supplied answers. Revision/hash-bound approval precedes a durable attempt claim. Actual authorized API and static-form Chromium adapters submit only the reviewed payload, require a definitive receipt, avoid automatic retries and preserve uncertain outcomes. Confirmed receipts update the same tracker entry; external handoffs never claim submission. Ownership is security-context derived. The full UI → servlet → database → owned employer API/browser fixture journeys passed, including file upload, single submission, receipt persistence and reopening without a second request. No real employer application was submitted. No real employer adapter is configured by default.

Additional integration findings resolved: PostgreSQL's null partition binding broke complete refresh reconciliation (H2 missed it); explicit string scope plus real PostgreSQL regression now covers provider and board closure. Source totals aggregate legacy and origin-backed rows. Application selects now have explicit accessible labels. Unchanged skills keep their database rows. SQL logging is opt-in, and bounded persistence-context batches prevent growing dirty-check work while preserving source transaction atomicity. Older Spring tests now use isolated test profiles with AI disabled, rather than inheriting development settings. CI builds the frontend, installs matching Java Playwright Chromium and runs the complete UI fixtures.

Verification and timing for the final restart are recorded below. Current screenshots/videos and redacted reports are under ignored target/. No commits, pushes, database resets, volume deletion or edits to applied migrations were performed. Public-release certification remains withheld: employer permissions, hardened hosted browser/PDF workers, licensed coverage, auth/privacy/retention, distributed scheduling/limits, notifications, monitoring, restore drills and independent security/accessibility/load assessment remain open.

Final verification — 2026-10-26:

- Backend: **176 tests passed**, zero failures/errors/skips, with `spring.profiles.active=test`, real LaTeX compilation and full application UI integration enabled. Includes real PostgreSQL migrations, complete/partition closure, provider employment aliases, bounded batch ingestion, ownership/approval/concurrency, actual API and Chromium form submissions to owned fixtures, and receipt persistence. Final full runs did not reproduce the historical Surefire shutdown timeout; retain CI lifecycle monitoring before treating that old concern as permanently resolved.
- Frontend: production build and lint passed. Final production-build browser run: **26 passed, one opt-in live-AI skip**. Covers Home/auth/private links, all specialized workspace pages at desktop/mobile sizes, four resume panels, failure/retry/ownership/revision protections, real LaTeX export, reviewed external handoff, native search and hero/scroll/tour/reduced-motion behavior. The final admin refresh client permits ten minutes to avoid a misleading two-minute timeout during the measured bounded catalog operation.
- Native live browser verification: 230 India listings (Greenhouse 164, Lever 64, Ashby two); the corrected full-time filter returns 57 Lever India roles. Actual console/page errors: none. Desktop/mobile source/filter screenshots are in target/native-*.png; redacted result: target/native-source-browser.json.
- Live source repeat: 2,898 fetched, zero additions, zero content updates, zero skips; configured providers healthy, RSS explicitly disabled. Duration 266.21 seconds under concurrent checks. First completed refresh was 231.48 seconds under a different load, so no overall performance improvement is claimed. Scheduled synchronization had already imported Notion before manual verification; persisted health survived subsequent restarts. Detailed reports: target/live-source-verification.json and target/live-source-batched-verification.json.
- Final motion cadence: 50 ms median, 116.7 ms p95, zero CLS, versus a 16.7 ms blank control. This remains below the performance target. Recordings: target/motion-video/pathwise-hero.webm and pathwise-scroll-story.webm. Application fixture screenshots: target/application-ui/api-confirmed.png and browser-confirmed.png. Human handoff and responsive review evidence: target/application-review-desktop.png, target/application-handoff-mobile.png and target/unified-resume-mobile.png.
- Local backend health UP; localhost:5173 returned HTTP 200. No temporary synthetic ADMIN grants remain. Cleanup revoked one historical temporary test-administrator grant discovered during the audit; the account and existing user data were retained. Git whitespace check passed. Existing data/volumes and unrelated working-tree work were preserved. No commits or pushes.

Remaining release blockers include real employer authorization/partner contracts, isolated hosted browser and PDF workers, broader permitted India feeds, auth/session/privacy/retention work, notification delivery, distributed scheduler/limits, source performance and async operations, device-level motion profiling, vulnerability/accessibility/load assessment, monitoring and restore exercises. This is tested local functionality, not public-production certification.

## Discovery expansion and simplified workflows — final verification (2026-10-26)

Implemented the targeted request in WORKFLOW_SIMPLIFICATION.md without rebuilding the existing product. Resume library trash/Undo/restore protects original dependencies and immutable application attachments; the Applications default is a compact list with an accessible details drawer and optional narrow board; Interview Prep is a guided question/answer/practice/save journey preserving legacy answers. Existing design, motion, authentication, AI review and saved-revision LaTeX/PDF export remain connected to real APIs.

New sequential migrations V27 (recoverable versions and historical attachment reference backfill) and V28 (provider budgets and country/snippet metadata) applied successfully to local PostgreSQL and fresh PostgreSQL test containers. No earlier migration was rewritten. No database reset, volume deletion, commit, push or real employer submission occurred.

Tide/Groww Greenhouse, Paytm Lever and Sarvam Ashby boards were verified from employer careers pages and added alongside the existing boards. Live refresh: 3,246 employer postings fetched; the initial expansion added 362. Final repeated refresh added zero and updated 732 existing records in place, including corrected employment labels. Live India provider counts: Greenhouse 215, Lever 253, Ashby 46 = **514 provider listings**, excluding local synthetic/manual fixtures. New company counts at verification: Tide 40, Groww 10, Paytm 186, Sarvam 44. Counts can change and source filters may include multiple retained origins for a canonical posting. Do not cite the overall local India total as all-real employer listings: the development catalog also contains manual test fixtures.

Jooble India is implemented/default-off with a server-only regional key, explicit terms/allowance gate, durable per-key request budget/query cursor, bounded pagination/retries, persistent Retry-After cooldown, safe errors and finite search-snapshot expiry. No key was available and no live Jooble request was sent. A successful bounded query is not a complete inventory; unseen results are not immediately closed. Updates are never publication dates; snippets and original Jooble links are labeled. Setup and official permission boundaries for LinkedIn, Internshala and Adzuna are in JOB_SOURCES.md. No unauthorized scraper or private API was added.

Fixed a real live accuracy bug found visually: company descriptions mentioning internship programs had classified unrelated Greenhouse roles as internships. Employment now uses explicit role title/provider metadata; Lever/RSS no longer fall back to generic descriptions. A final live Senior Product Designer sample correctly has unknown employment type rather than internship. India normalization respects explicit foreign countries; unknown locations/experience stay unknown. Relevance ordering is database-backed before pagination and uses only the current user's profile terms, separately from the displayed match estimate.

Verification:

- Final `mvn -o test -Dspring.profiles.active=test -Dresume.pdf.integration=true -Dapplication.ui.integration=true`: **196 tests, zero failures/errors/skips**, BUILD SUCCESS. Real isolated PDF compilation, owned local application-adapter browser fixtures, fresh PostgreSQL migrations/ranking/restore and quota tests included. The historical Surefire fork-shutdown warning did not recur in this final invocation; broader release assurance remains open.
- Frontend production build and lint passed. All **30 enabled browser cases have passing final results**: final broad run 29 passed/one live-AI skip, with one test-only Ashby capitalization assertion corrected and its expanded discovery test rerun successfully. That final focused test additionally checks source-failure display, missing credentials, real employer coverage, relevance requests, internship filtering, 44px controls, no horizontal overflow and no page errors. Logs retain the intermediate failure honestly: `target/workflow-final-browser.log` and `target/expanded-discovery-browser.log`. An earlier deletion-test race was fixed by waiting for the persisted library update before checking repeat deletion; the final broad run passes that case.
- Desktop/mobile screenshots visually inspected: `target/simplified-applications-desktop.png`, `target/simplified-interview-desktop.png`, resume library/mobile captures, and `target/expanded-discovery-desktop.png` / `target/expanded-discovery-mobile.png`. Native in-app browser checked landing/discovery; historical network errors there correspond to the deliberate backend restart. Browser automation exercised all private journeys with synthetic users.
- Final backend health UP; frontend dev 5173 and production preview 4173 available; backend 8080. Redacted source reports: `target/expanded-source-final.json`, `target/expanded-india-final.json`. Jooble disabled with zero requests. Source refresh took about 386 seconds under concurrent verification load (initial expanded run about 230 seconds). One aborted client response logged a socket timeout during concurrent browser/test load; source refresh itself completed and health stayed available.

Residual limitations: company boards are a bounded subset of India hiring; Jooble live access awaits an India key and an authorized finite allowance. LinkedIn/Internshala need approved redistribution access; Adzuna India/commercial entitlement remains unverified. Referenced originals remain deliberately protected, including versions in recoverable trash; no destructive purge/retention policy was introduced. Skill extraction still uses a bounded vocabulary and broad terms can need review. Refresh remains synchronous/single-instance and needs queued/distributed operations for public scale. Motion still misses a 60fps target under automated concurrent load (latest median about 66.6ms vs 16.7ms blank control, CLS 0); no performance or public-production certification is claimed. Preserve all uncommitted work.
