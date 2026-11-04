# Pathwise — Engineering Handover

## Product and engineering role

Pathwise helps candidates research and compare jobs, prepare applications, and track their search. It is a human-directed assistant, **not** an apply-everywhere bot. Work as a senior software engineer: inspect the existing implementation before changing it, verify claims against code and tests, identify risks and gaps, make small complete changes, and report what was and was not verified.

## Stack and repository map

- Backend: Java 21, Spring Boot (current Maven build: 3.5.x), Spring MVC/Security, JPA, PostgreSQL, Flyway, Redis; root `pom.xml`.
- Frontend: React 18, TypeScript, Vite; `frontend/src/`. Main screen: `App.tsx`; API clients: `frontend/src/services/`; design: `frontend/src/styles.css`.
- Backend packages: `src/main/java/com/jobassistant/` (`controller`, `service`, `entity`, `repository`, `dto`, `ai`, `security`).
- Schema changes: add a new sequential Flyway migration under `src/main/resources/db/migration/`. Never rewrite a migration that may have been applied.
- Local ports used by this workspace: frontend 5173, backend 8080, PostgreSQL 5433, Redis 6380. Confirm local configuration before assuming these values.

## Verified implementation snapshot (2026-10-21)

### Job discovery / MVP 1 — working foundation

- Public job listing and filtering through `GET /api/v1/jobs`; currently configured Greenhouse boards: Stripe, Anthropic, Datadog, Cloudflare, MongoDB.
- Greenhouse ingestion, opt-in Lever/RSS connectors, scheduled and authenticated manual refresh, normalized fields, update-in-place source deduplication, refresh summaries, and source update timestamps.
- Catalog had 2,678 listings at the last live check; this count can change as feeds refresh.
- Deterministic match scoring and match explanations exist in the backend. Discovery has per-user interested / not-interested / applied states.
- Search covers roles, companies, locations, descriptions and skills; developer/engineer terms are related. Keyword and location autocomplete use `GET /api/v1/jobs/suggestions`.
- Bounded search APIs `GET /api/v1/jobs/search` and authenticated `GET /api/v1/discovery/page` return `items`, `totalElements` and `hasNext` (`offset` + `limit`, max 100). The legacy array endpoints remain available. Job skills use Hibernate batch fetching to avoid an N+1 query during searches.
- Frontend includes job cards, filters, keyboard-accessible role/technology/location suggestions, match explanation, shortlist, add-job flow, refresh action for signed-in users, and an application list. Search fetches 24 jobs per page; mobile navigation moves to a bottom tab bar.
- Not yet complete: persisted saved searches/alerts, rich ranking controls, comprehensive source health/quality UI, job freshness moderation, or coverage of many providers. Current provider set is intentionally small; do not invent unverified board identifiers.

### Other MVPs — partial foundations, not complete product flows

- **MVP 2, resume tailoring:** backend AI analysis/tailoring abstractions and endpoints exist; AI defaults to the safe `NoOpAIProvider`. Frontend review/version history, side-by-side edits, accept/reject, job-specific saved versions, and export need implementation/verification.
- **MVP 3, application workflow:** application creation, status transitions, user ownership checks, event/audit data and statistics exist. Frontend dashboard/notes, follow-up dates, reminders/calendar, recruiter history, tags and full audit timeline remain incomplete or need verification.
- **MVP 4, assisted applications:** not a complete feature. Any future browser assistance must preserve site restrictions, URL validation, audit trails, explicit per-action user approval, and final human approval before submission. Never bypass these safeguards or claim universal support.
- **MVP 5, alerts:** not implemented as a production notification system. Saved-search alerts, email/webhooks, match-change notifications and reminder delivery remain.
- Interview-preparation and cover-letter backend areas also exist; verify their tests, persistence, approval UX and integration before representing them as production-ready.

## Security and behavior invariants

- Derive the current user from Spring Security's `SecurityContext`; never trust a client-supplied user ID. Keep private profiles, resumes, drafts and applications user-scoped.
- Public job reads are intentional; mutations and personal data operations require authentication.
- Keep AI disabled by default; do not enable paid providers or use real credentials without explicit user configuration.
- Never submit an application without explicit user review and approval.
- `.env`, secrets, database dumps, `node_modules`, and generated build output must not be committed. Do not print or copy local secret values into reports/context.
- Preserve existing data. Do not reset the database, delete volumes, or alter applied migrations.

## Setup and verification

- Copy `.env.example` to `.env`, provide local config, then use `docker compose up -d` for dependencies. Do not expose `.env` values.
- Backend: `mvn spring-boot:run`; tests: `mvn test` (run the focused tests first, then the full suite when appropriate).
- Frontend: `cd frontend`, `npm ci`, `npm run dev`; production/type build: `npm run build`.
- Frontend API default: `http://localhost:8080`; override with `VITE_API_BASE_URL`.
- Latest full verification: `mvn clean test` passed (77 tests, 0 failures/errors); `frontend` `npm run build` passed. Live local checks returned 24 of 2,678 jobs and Java suggestions; after ORM batching, first-letter suggestions and keyword search each completed in about 2 seconds. Earlier target artifacts compiled for Java 25 caused incremental Java 21 test failures; a clean Java 21 build resolved that stale-output issue.
- Live checks previously confirmed backend health and 2,678 jobs; the app process may have stopped since, so check health and ports before claiming it is running.

## Production-readiness work still required

Treat this as an audit and prioritized roadmap, not a claim that every item is definitely a defect. Inspect code/config and report evidence, severity, file/line and a concrete recommendation before changing high-risk behavior.

1. **Release and operations:** establish reproducible clean builds; full backend/frontend test gates; CI; supported deployment environments; safe DB migration/backup/restore; health/readiness checks; structured logs, metrics, tracing, alerting, source-feed failure visibility and recovery runbooks.
2. **Security/privacy:** audit auth, authorization and tenant isolation across every endpoint; validate CORS/CSRF/JWT expiry and secret rotation; rate-limit auth and expensive operations; validate/sanitize inputs and external job descriptions; prevent XSS/SSRF; secure file upload/storage and retention; review dependency/container CVEs and privacy/consent.
3. **Job data quality:** validate provider terms and source access; robust timeouts/retries/backoff/rate limits; move filtering/pagination into database queries (current bounded endpoints still filter in memory); malformed/duplicate/stale/closed listings; location/remote normalization; observability and source-specific health; indexes and bounded query work.
4. **MVP completion:** implement user-reviewed resume versioning/comparison/export, application notes/reminders/history, persisted saved searches and notifications; make assist-apply explicitly approval-gated and adapter-limited; document unsupported sites. Do not automate submissions in this handover task.
5. **Frontend quality:** finish user journeys for profile/resume/AI review/application details; accessible responsive navigation/forms/modals; loading/empty/error states; validate API failures and auth expiry; protect unsaved work; add component/interaction/E2E tests and realistic browser checks.
6. **Release assurance:** define acceptance criteria, supported browser/runtime matrix, accessibility target, privacy policy/data deletion behavior, threat model, operational ownership, and honest product limitations. Do not label the product production-ready until these are evidenced.

## Audit & Implementation Phases (2026-10-22)

**Working-tree review update:** consult `PROJECT_REVIEW.md` before acting on the historical findings below. Public database search, explicit-origin CORS, retries/health, and complete-refresh reconciliation are already present. The current review adds ownership, JWT-purpose, serialization, transaction, status-transition, and frontend search fixes. Personalized discovery pagination and the remaining production roadmap are still incomplete. Preserve all existing uncommitted work.

Evidence-based audit completed. Findings register and prioritized roadmap below. Order is chosen so each phase's output is trusted before the next phase builds on it.

### Confirmed findings (from audit)

| ID | Severity | File & line | Summary |
|---|---|---|---|
| F-01 | HIGH | `JobService.java:107` | `searchJobs()`/`searchPage()` filter and paginate entirely in memory via `jobRepository.findAll().stream()` + `.subList()`. Does not scale past the current ~2.7k catalog. |
| F-02 | MEDIUM | `SecurityConfig.java:80` | CORS allows `addAllowedOriginPattern("*")` with `setAllowCredentials(true)` on `/**` — credentialed cross-origin requests accepted from arbitrary hosts. |
| F-03 | MEDIUM | `JobSourceHttpClient.java` | No bounded retries/backoff/circuit-breaking on ATS feed calls; transient outages can stall the scheduler or trigger rate limits. |
| F-04 | LOW | `Job.java:36` | No stale/closed-listing cleanup; listings removed upstream accumulate as defunct active rows. |

### Phase order and rationale

1. **Database-backed job search** — biggest correctness/scalability risk; prerequisite for trusting the catalog. (F-01)
2. **CORS & security hardening** — critical fix, lower blast radius than search; runs after search is stable. (F-02)
3. **Source health & retry** — depends on the existing ingestion flow; follows once search is locked. (F-03)
4. **Stale/closed listing cleanup** — deferred deliberately; depends on a reliable "refresh completed" signal from Phase 3. (F-04)
5. **E2E / frontend coverage** — last mile for polish; only after backend behavior is locked. (AGENTS.md item 5)

### Phase 1 — Database-backed job search (start here)

- Add a `Specification<Job>` (or JPQL with dynamic predicates) to `JobRepository` covering keyword/company/location/remote/employmentType/active/skill. Keyword matches title+company+location+description plus an `EXISTS` on `jobSkills.skill_name`; use `distinct` to avoid duplicate rows when skills match.
- Rewrite `JobService.searchJobs` and `searchPage` to use the specification + `Pageable` (offset/limit, max 100). Preserve the existing response shape (`items`, `totalElements`, `hasNext`) so the frontend is unaffected.
- Rewrite `JobService.searchSuggestions` to use bounded prefix queries per field instead of a full-table scan; preserve existing sort and role-alias logic.
- New Flyway migration **V15** (V1–V14 untouched): indexes on `jobs(company, location, remote_status, is_active)` and `job_skills(skill_name)`.
- Extend `JobServiceTests` with: pagination boundary correctness, `hasNext`, skill filtering, keyword synonym matching.
- **Gate:** `mvn test -Dtest=JobServiceTests` passes; live search returns identical results to the pre-refactor behavior (regression check).

### Phase 2 — CORS & security hardening

- `SecurityConfig.corsConfigurationSource`: replace `addAllowedOriginPattern("*")` + `setAllowCredentials(true)` with explicit trusted origins (e.g. `http://localhost:5173`).
- Guard wildcard origins behind a `@Profile("prod")` check so they cannot silently ship to production.
- **Gate:** security test asserting a credentialed request from an untrusted origin is rejected.

### Phase 3 — Source health & retry

- Wrap `JobSourceHttpClient` calls with bounded retries + exponential backoff + jitter.
- Add a per-source failure counter exposed via a health indicator.
- **Gate:** unit test with transient 5xx asserting retry succeeds; unit test with persistent failure asserting fast failure without crashing the scheduler.

### Phase 4 — Stale/closed listing cleanup

- Scheduled task deactivating jobs whose `source_updated_at` is older than a configurable window.
- **Gate:** unit test on the deactivation logic.

### Phase 5 — E2E / frontend coverage

- Browser-based checks (Playwright, already in the build) for search → filter → apply, plus loading/empty/error states.

### Hard constraints for all phases (do not violate)

- No commits, no pushes, no resets/cleans of the database or volumes, no edits to already-applied Flyway migrations (V1–V14).
- AI stays disabled by default (`ai.enabled=false`, `NoOpAIProvider`); no paid providers, no real credentials.
- Use only authorized job feeds/APIs; do not invent provider identifiers or add unauthorized scraping.
- Never bypass application-submission safeguards (site restrictions, URL validation, audit trail, user review, explicit final approval).
- Add or update tests for every behavior change; run focused tests while iterating, then the full backend suite and frontend build.
- Do not label the product production-ready until acceptance criteria are evidenced.

## Engineering working agreement

First inspect the full repository (including Git status/history, manifests, controllers/services/entities/migrations, tests and frontend) without exposing secrets. Produce an evidence-based architecture/feature inventory, prioritized findings, and a gap-to-production roadmap. Then implement in small reviewable batches, beginning with correctness/security blockers and the user-facing frontend; add tests, run relevant builds/tests, and summarize residual risks. Preserve unrelated worktree changes, existing data and human-approval safeguards. Do not reset/clean the database, rewrite applied migrations, enable paid AI, commit, or push unless explicitly asked.

## Latest workspace handover (2026-10-23)

Consult the newest section in PROJECT_REVIEW.md before relying on the historical snapshot above. The working tree now includes V17 workspace documents/follow-up fields, private workspace/profile APIs, PDF text extraction, database-paged personalized discovery with freshness windows, expanded registration, and distinct frontend resume/application/cover-letter/interview/saved-search/profile/settings workflows. Interview preparation is a structured answer editor and practice library. AI remains disabled by default. Submission remains a human-controlled employer-site handoff. Backend verification passed 101 tests; production readiness and remaining gaps are documented in PROJECT_REVIEW.md. Preserve all uncommitted changes.

### Accuracy follow-up (2026-10-23)

The latest PROJECT_REVIEW.md section supersedes earlier scoring/tailoring notes: V18 stores explicit experience years; V19 snapshots original resume content for new versions. Descriptions are decoded to safe plain text; matching uses conservative evidence; India city filtering and the verified Razorpay feed are configured. Local resume tailoring reorders existing bullets without AI or invented claims. LinkedIn/Internshala are browsing links only. Backend package: 114 tests passed. Preserve these changes and all existing uncommitted work.

### Resume studio handover (2026-10-23)

ResumeStudio.tsx now owns the resume route; the old Workspace resume branch is removed. Imports save originals automatically. Pasted job descriptions replace catalog job selection; generated drafts save immediately and store original snapshots. V20 adds description storage and optimistic revisions; original PUT and resume-version edits/approval require revision values from the latest response. Groq resume-only AI is optional/default-off (`RESUME_AI_ENABLED`, `GROQ_API_KEY`, `RESUME_AI_MODEL`); it can reorder existing bullet IDs only, never write candidate claims. No live AI key was used. See RESUME_STUDIO.md and the latest PROJECT_REVIEW.md. Full backend: 124 tests passed. Preserve all prior work and migrations.

### Resume wording and LaTeX update (2026-10-24)

The user's later explicit request supersedes the rank-only snapshot above. Consult the newest PROJECT_REVIEW.md and RESUME_STUDIO.md: optional resume AI now returns evidence-linked wording edits; local mode makes conservative copy edits. Review remains mandatory. V21 stores LaTeX source/snapshots; optional isolated Docker compilation preserves supported single-file templates and validates saved-revision PDF exports. Relevance comparison is a deterministic internal estimate, never ATS/hiring prediction. Preserve all prior work and applied migrations. AI/compiler default off; the user has configured resume AI locally. Final verification details are in PROJECT_REVIEW.md.

### Production hardening handover (2026-10-25)

Consult the latest PROJECT_REVIEW.md and PRODUCTION_READINESS.md. V22 adds USER/ADMIN roles; shared catalog maintenance and diagnostics require ADMIN, registration remains USER. V23 enforces one application per user/job with idempotent creation and a per-user transaction lock. Production secret/origin guards, request bounds, safe errors, corrected relevance-v2 prominence, container builds and same-origin API routing are implemented. Live servlet checks exposed and fixed a forbidden-response redispatch from 403 to 401. Hosted PDF remains disabled until a separate isolated worker exists; local compiler configuration is preserved. Public release remains blocked by the documented operational/product/security gaps. Preserve all uncommitted work and applied migrations.

Final hardening verification: 146 backend tests passed including real PDF compilation; frontend build/lint passed; the prior full browser run passed 15 with one live-AI skip, and the added live PostgreSQL concurrency/admin-denial regression passed separately. Fresh production container smoke passed. Surefire still reports a post-test fork shutdown timeout despite BUILD SUCCESS; retain this as an unresolved release-assurance concern.

### Frontend visual redesign handover (2026-10-25)

FRONTEND_REDESIGN.md and the latest PROJECT_REVIEW.md describe the Obsidian/Electric Blue redesign. Anonymous root visits show Landing.tsx; hash navigation and authenticated workflows remain. Shared tokens/overrides live in design-system.css; ResumeTour.tsx and ResumeChanges.tsx extend the existing ResumeStudio. Pages are lazy-loaded. Board/list application tracking still uses explicit server-validated transitions. Detected requirements are real saved analysis terms, not fabricated support ratings. Final full regression: 19 browser tests passed, one opt-in live-AI skip; 146 backend tests passed with the previously documented shutdown warning. Preserve all existing uncommitted work and applied migrations. This is not a public-release certification.

### Cinematic motion handover (2026-10-26)

See latest PROJECT_REVIEW.md and FRONTEND_REDESIGN.md. Motion for React drives masked hero choreography, scroll-linked SVG storytelling, illustrative demos and real Resume Studio progress/review/tour feedback. Dialog/nav/toast/application-card motion preserves existing APIs and approval rules. Fixed inherited overflow-hidden breaking sticky; fonts now bundled locally with licenses; catalog fetching deferred until discovery. Full browser run: 23 passed / 1 opt-in live-AI skip; final font/visual follow-up: 6 passed; backend 146 passed with existing Surefire shutdown warning. Build/lint passed. Frame timing remains below target in automated Chromium (50 ms median vs 16.7 ms blank control); do not claim 60 fps or production certification. No backend business changes, commits, pushes, DB resets or migration edits. Preserve all existing work.

### Unified product handover (2026-10-26)

Consult UNIFIED_PRODUCT_PLAN.md, JOB_SOURCES.md, APPLICATION_ASSISTANCE.md and the newest PROJECT_REVIEW.md. Home is permanent for visitors and authenticated accounts, with real activity and compatible private/hash navigation. ProductHeader and product.css unify existing specialized pages. Resume Studio now has four sliding state-preserving panels with forward validation and a tour that follows mounted controls. Existing resume revisions, review, relevance, local/optional AI and LaTeX exports remain protected.

V24–V26 add persisted source health/metadata, reviewed application attempts/audit and job origins. Verified Meesho/CRED Lever and Notion Ashby feeds join Greenhouse in the native results feed; no LinkedIn/Internshala scraping or guessed boards. Provenance and exact ATS URL deduplication preserve authoritative availability. Source/arrangement/employment/known experience/capability filters operate before pagination. Employment aliases handle supplied provider formats. Complete/partition reconciliation has real PostgreSQL coverage; never edit these now-applied migrations.

ApplicationPreparation and service/assistance implement exact snapshot review, revision/hash approval, durable claims, authorized API/static-form browser contracts, receipts and uncertain-outcome protection. Complete UI-to-owned-employer API/browser fixtures verify submission and persistence; real employer adapters remain unconfigured/default-off. Hosted browser/PDF workers and partner permissions remain release prerequisites. Source diagnostics, ten-minute admin refresh timeout, opt-in SQL logging, unchanged-skill preservation and bounded persistence-context batches are implemented. Older Spring tests now use isolated test profiles with AI disabled. Java Playwright is 1.64.0; CI installs matching Chromium before UI fixture tests.

Final verification and operational/performance limitations are recorded in PROJECT_REVIEW.md. Preserve all existing work. No commits, pushes, database resets, volume deletes, applied migration edits, live AI calls or real employer submissions were made.

Final unified verification: 176 backend tests passed (including real PDF, PostgreSQL and full owned API/browser UI fixtures); production build/lint passed; final production-build Playwright run 26 passed / 1 opt-in live-AI skip. Final native browser checks confirm 230 India roles and 57 Lever full-time India roles, with no console errors. Repeat source refresh healthy but took 266.21 seconds; motion cadence 50 ms median vs 16.7 ms blank control. No public-production or 60-fps certification. Historical Surefire shutdown timeout did not recur in final full runs; continue monitoring in CI. No temporary test ADMIN grants remain.

### Discovery and guided-workflow handover (2026-10-26)

Consult the newest PROJECT_REVIEW.md, WORKFLOW_SIMPLIFICATION.md and JOB_SOURCES.md. V27/V28 are now applied: recoverable private resume versions/dependency-safe original deletion, provider budgets and job country/snippet metadata. Applications defaults to List with an accessible drawer and optional compact Board. Interview Prep guides one question/answer/practice/save while preserving legacy content. Added verified Tide/Groww/Paytm/Sarvam boards; live 3,246 postings fetched and 514 India provider listings (manual test fixtures excluded). Jooble India is implemented but default-off pending a regional key/terms/finite allowance; official free quota is currently 500 lifetime requests. Corrected description-driven false internship labels. Final backend 196 passed including real PDF, PostgreSQL and owned application-UI fixtures; build/lint passed; 30 enabled browser cases passed across broad/focused runs, one opt-in live-AI skip (intermediate test-only capitalization assertion retained in logs). Source refresh can take minutes; motion/performance and public release gaps remain documented. No commits, pushes, resets, applied migration edits or real employer submissions. Preserve all existing work.

### User-authorized Git delivery policy (2026-10-26)

The user explicitly authorizes committing and pushing verified project changes after each completed update, including on days when work is performed. This supersedes historical handover instructions that prohibited commits/pushes without an explicit request. Use focused professional commit messages, record relevant verification, and commit/push verified updates directly to `main`, as explicitly requested by the user. Do not create review branches unless the user requests one. Never rewrite published history without explicit authorization. Inspect the diff and exclude secrets, local environment files, databases, generated outputs and unrelated work. Do not commit incomplete or failing changes merely to meet a daily cadence. No background schedule is implied: perform this delivery step during authorized work sessions.

### Repository identity and attribution policy (2026-10-26)

Use `main` for verified deliveries. Use the repository owner's configured Git author and committer identity. Do not add automated assistant names, co-author trailers, generated-by credits or assistant-branded branch names to project documentation, contributions or commit metadata. Preserve technical integration identifiers and required third-party licence notices. The user explicitly requested removal of existing assistant attribution as part of this change.

### Reviewed application execution handover (2026-10-27)

Consult APPLICATION_ASSISTANCE.md, AUTOMATION_IMPLEMENTATION.md, deployment/APPLICATION_WORKER.md and the newest PROJECT_REVIEW.md. V29/V30 are applied locally: durable execution tasks, actual fill-only reports and exact expiring single-use approval. Never rewrite these migrations. The same static form engine powers inspection and approved submission; only a verified final response/receipt updates the existing tracker. Browser tasks use isolated bounded child processes. Production API execution is disabled; the optional non-web worker/container forces sandboxing and has resource limits. Real employer integrations remain unconfigured/default-off. Complex JavaScript, login/MFA/CAPTCHA and stateful POST wizards require manual completion. Hidden browser state never transfers to the user's browser. Preserve data, uncertainty/duplicate protections and unrelated work. Follow the user-authorized main-branch delivery policy above. See the latest review entry for final verification and host deployment limitations.

### Browser-tab autofill handover (2026-10-27)

The user's subsequent request adds visible browser autofill through `extension/` for hosted Greenhouse/Lever pages. Read extension/README.md and the newest PROJECT_REVIEW.md. Application preparation now exports an owned, revision/hash/consent checked private package with exact saved attachment bytes and a 30-minute expiry. No bearer credentials are exported. Candidate given/family names and phone country are explicit optional details, never inferred. The Chrome/Edge extension uses activeTab+scripting only, no persistent host/storage/cookie permissions, imports data into memory, inspects before writing and requires a separate one-use fill consent. It never submits or advances the tracker to Applied. Unknown/legal/verification questions and unsupported controls remain manual; existing values and wrong/changed/closed destinations are protected. No live employer application was filled/submitted during verification. The original supplied Razorpay job closed; a current posting was inspected read-only.

The download ZIP is generated by scripts/package-extension.mjs during frontend dev/build and included in the production frontend image. Do not commit generated ZIPs, candidate packages, browser profiles or unrelated skills/. Legacy server submission integrations remain default-off and retain their separate permission/approval requirements. The Linux worker now executes its pinned driver from read-only /opt, retains noexec temporary storage, and passes a sandbox preflight including an outer-chroot-denial check. The seccomp derivative permits the chroot syscall for the inner unprivileged Chromium namespace without granting container capabilities. Preserve this distinction; never disable the sandbox to make tests pass. Final verification is recorded in PROJECT_REVIEW.md.

### Faster application workflow handover (2026-10-27)

PRODUCT_DIRECTION_REVIEW.md records the public product comparison and prioritized implementation. The first batch adds direct Apply links to discovery cards and a dismissible return prompt. POST /api/v1/applications/report-applied requires explicit confirmation and derives ownership from SecurityContext. ApplicationReportingService serializes with the existing account lock, preserves notes/later stages/receipts and records USER_REPORTED without employer verification. No return/focus event changes status. Existing drafts lose unconsumed approval and retain their immutable snapshot; active/uncertain execution cannot be overridden. Already submitted/closed tracker entries cannot authorize new preparation or reuse an old draft. Job drawer stacking, body scrolling and sign-in focus were also corrected. No new migration or extension permission is needed. Connected extension pairing and the remaining roadmap are not delivered by this batch. Consult the newest PROJECT_REVIEW.md verification entry; preserve unrelated skills/.

### Feature comparison and calm interface handover (2026-10-27)

FEATURE_COMPARISON.md distinguishes working cores from partial journeys and missing features using the repository and Astra's public guide. Internal desktop navigation now uses one grouped sidebar and account header. Mobile has four primary bottom tabs and a complete Menu. Marketing Home keeps its existing motion and navigation. Search role and location stay visible; advanced filters start closed; real Internship/Entry level/Past week shortcuts and visible refinement chips/reset are available. Source diagnostics move below results, promotional tips are removed, and routine page titles use a quiet light treatment. Existing hashes and private-route gates remain. Test helpers explicitly open advanced company/skill controls; the account-switch regression now uses Main navigation. No backend business logic, migration or extension permissions changed. Saved searches still do not retain every advanced filter; connected autofill/default profile, deeper discovery and preparation remain outstanding. Consult the latest PROJECT_REVIEW.md for fresh verification and preserve unrelated skills/.

### Job-centred tools and direct outcome tracking (2026-10-28)

JOB_WORKSPACE.md describes the simplified default flow. JobWorkspace keeps role details, embedded real ResumeStudio and job-scoped InterviewPractice in one dialog; mounted tools retain edits across tab switches. Its root navigation guard protects dirty/busy editors and its focus trap excludes hidden controls. Tool sign-in returns to the same job without creating an application. Direct employer Apply remains available; default entry no longer requires the legacy preparation wizard. Existing preparations remain in collapsed tracker history, with all execution safeguards and exact saved snapshots retained. Standalone resume/library workflows remain compatible. The live resume paper is explicitly a content preview, not a structured template builder or a reconstruction of uploaded PDF formatting.

PATCH /api/v1/applications/{id}/tracking-status records confirmed owner-scoped outcomes directly, without fictitious intermediate phases or employer receipts. It preserves notes/receipts, invalidates unused preparation approval, retains snapshots and prevents closed-record regression or overriding active/uncertain execution. No new migration or extension permission is required. Structured resume templates/DOCX, secure connected autofill and reusable application identity remain outstanding. See the newest PROJECT_REVIEW.md entry for verification; preserve unrelated skills/ and follow the main-branch delivery policy.

Final job-workspace verification: 257 backend tests passed (including real PDF/PostgreSQL/owned application UI fixtures), frontend build/lint passed, and the full browser suite passed 43 with one optional live-provider skip. Desktop/mobile screenshots were inspected; zero temporary audit-admin grants remain. Details and known limits are in PROJECT_REVIEW.md.

### Publication precision and compensation (2026-10-28)

Read JOB_METADATA.md and the newest PROJECT_REVIEW.md entry. V31 is applied locally: published_at/source_created_at Instant fields and publication_basis retain legacy dates while separating actual publication, Lever creation and unverified legacy RSS update-derived dates. Greenhouse/Ashby/RSS preserve supplied publication offsets; Jooble updates never become posting times. Public/personalized DTOs and shared frontend freshness/pay components expose this consistently. Past 24 hours is a rolling source-publication window; date-only entries are not hour-precise.

Official compensation fields and conservative exact description/adjacent heading-value disclosures now populate existing salaryDisplay without estimates or conversion. Preserve employer estimate/location/OTE qualifications. Greenhouse optional detail requests are bounded/cached and source-update aware, not a full detail crawl. Missing Greenhouse pay says not retrieved. Final pay conditions are expandable; the value remains visible. Six-hour board cadences are unchanged; the hourly recommendation is conditional and does not change Jooble allowances.

Verification: full backend 272 passed; final provider/cache/qualifier/PostgreSQL follow-up 47 passed; full frontend 52 passed with one optional live-provider skip; final UI follow-up 11 passed; build/lint passed. Real catalog: 1,300/3,228 captured pay disclosures (40.27%), 1/510 known India rows (0.20%), and 2,966 precise publication timestamps. Counts change and are not a complete employer disclosure census. Final refresh 203.22 seconds, optional Greenhouse details 12 requests/4.394 seconds. Preserve all data and V31; consult the review for evidence/limitations and continue main-branch delivery under the owner's identity. Unrelated skills/ remains untouched.


### Expanded feeds and compensation queue (2026-10-28)

Consult JOB_SOURCE_REGISTRY.md, JOB_METADATA.md and the latest PROJECT_REVIEW.md. Defaults now contain 37 verified employer boards, including 24 additions; the proposed 100-company target is still outstanding. Company-board cadence defaults to one hour; RSS/Jooble budgets and cadence are unchanged. V32 is applied: durable Greenhouse compensation tasks, leases, shared daily pacing/allowance and actual successful-check timestamps. Never rewrite it. Details run separately from inventory, default to 500 attempted requests per database day, and preserve usage/cooldowns across restarts. Post-lock lease validation uses clock_timestamp so expiry during lock waits is respected. Source/description fingerprints and consistent lock order protect concurrent ingestion; current inventory pay overrides older detail evidence. Successful positive/negative detail observations can be rechecked after 24 hours within the allowance. No synthetic salary estimates or paid aggregator were enabled.

Database-paged pay filters and truthful retrieved/disclosed labels are live. All-zero structured provider ranges are unavailable; literal Indian pay formats and explicit unpaid wording are preserved. Final backend verification: 288 passed including real PostgreSQL/PDF/owned employer UI; final focused package gate: 54 passed. Full browser suite: 54 passed / one optional live-provider skip; post-restoration follow-up: 11 passed; build/lint passed. See the review for evidence and time-specific catalog counts. A host interruption was recovered using existing data/volumes; counters did not reset. Source refresh measured 544.29 seconds during concurrent verification, so do not claim real-time ingestion or public-production readiness. The app runs from a staged target/pathwise-local-server.jar so future packaging does not try to rename its running Windows JAR. Preserve unrelated skills/, existing data and approval safeguards; deliver verified changes on main using the configured owner identity.

### Revocable account sessions (2026-10-28)

Read ACCOUNT_SECURITY.md, RELEASE_EXECUTION.md and the latest PROJECT_REVIEW.md. V33 is applied locally: owner-bound revocable sessions, hashed rotating single-use opaque refresh credentials, authentication versions and case-insensitive email uniqueness. Never rewrite it. Refresh is HttpOnly/Strict/auth-path; production requires Secure. Replay revokes the device family; sign-out and sign-out-all revoke server credentials. Web Locks and account-bound response guards coordinate frontend renewal without remounting same-owner editors. Temporary renewal failure preserves unsaved resume text for retry. Existing sessionless access JWTs expire normally unless globally revoked; old JWT refresh credentials require sign-in again. Access JWTs still use localStorage; memory-only bootstrap, email recovery/verification, distributed abuse controls and the broader release register remain open. No hosting/mail account exists yet; prepare verified setup before requesting owner configuration. Full backend 299 passed; browser 57 passed with one optional live-provider skip; build/lint passed. Final production-container evidence is recorded in the review. Preserve unrelated skills/, all candidate data and applied migrations; deliver verified batches on main under the owner's identity.

### Account lifecycle and operations (2026-10-28)

Read ACCOUNT_LIFECYCLE.md, deployment/OPERATIONS.md, RELEASE_EXECUTION.md and the latest PROJECT_REVIEW.md. V34/V35 are applied locally and must not be rewritten. Recovery/verification use hashed single-use credentials, encrypted durable SMTP delivery and explicit link actions; password changes revoke sessions. Owner-scoped export/deletion and restoration receipts preserve shared/other-user data and guard active/uncertain execution. Local HTTPS, non-root encrypted/signed backup/restore and change-only monitoring are implemented and tested with owned fixtures. Public deployment is explicitly deferred by the owner; do not request hosting accounts or activate real external services now. Full backend 310 passed; broad browser 59 passed plus one recording-timing failure corrected with three passing motion follow-ups, one optional provider skip; final Settings follow-up three passed; build/lint passed. Fresh HTTPS browser cookies/headers and production migrations passed. See the review for exact remaining limits, startup timings and restoration verification. Continue remaining release rows in priority order; a verified commit does not finish the user's full request. Access-memory/bootstrap and stronger distributed quotas are next, then remaining product work. Preserve unrelated skills/, all data, applied migrations and human approval safeguards. Deliver verified batches on main under the owner's identity.

### In-memory sessions and distributed controls (2026-10-29)

Read ACCOUNT_SECURITY.md and the newest PROJECT_REVIEW.md. Access credentials now live in RAM with cookie bootstrap, account-bound responses and cross-tab coordination; legacy persisted credentials are removed. Production Redis counters separate password/renewal/read/write/expensive/logout budgets and block costly/mutating work on store failure; streaming workers are bounded. Recovery requests have rolling daily limits and obsolete pending messages are cancelled. Full backend 320 passed; nine account browser cases and fresh HTTPS/container checks passed; broad browser 62 passed/one provider skip/one navigation interruption, followed by a genuine inventory foreign-key lock wait under investigation in the next batch. Do not describe this as a green full-browser run. Structured resumes and the rest of RELEASE_EXECUTION.md remain in progress. No deployment is authorized. Preserve all data/migrations/unrelated skills/; deliver verified batches on main under owner identity.

### Structured resume editor and actual PDF viewing (2026-10-29)

Read RESUME_BUILDER.md, RESUME_STUDIO.md, RELEASE_EXECUTION.md and the latest PROJECT_REVIEW.md. V36 is applied locally: structured original designs and immutable tailored-version design snapshots. Never rewrite it. Debounced autosave/conflict copies/stale reload, three templates, real saved PDF/DOCX, and a lazy local PDF.js viewer are implemented. Native PDF frames were blank in visual inspection and have been replaced; tests require drawn pixels/text and page/zoom behavior. Existing review/revision/ownership/AI/LaTeX safeguards remain. Job inventory and compensation now use PostgreSQL NO KEY UPDATE so inventory does not block candidate application FK inserts; salary/lease serialization remains tested.

Verified: backend 330 passed; final full production-build browser 68 passed/one optional provider skip; focused viewer/legacy handoff eight passed; build/lint and fresh compiler-independent PDF/DOCX plus actual rendered HTTPS/CSP browser checks passed. Local cold fixture startup was affected by severe host memory pressure; no capacity certification or 60-fps claim. Hosted original-LaTeX worker and the rest of RELEASE_EXECUTION.md remain open. No public deployment is authorized.

Continue the user's full request rather than ending after this batch. Uncommitted application-profile/onboarding sources and V37 are next, unverified and not applied; preserve them. The future Profile insertion into Workspace.tsx is temporarily saved at target/profile-workspace-integration.tsx while the verified resume frontend is served. Restore it only when the profile backend is tested and ready. Preserve unrelated skills/, private data and all applied migrations; verified deliveries go to main under the configured owner identity.

### Reusable application profile delivery (2026-10-29)

APPLICATION_PROFILE.md and the latest PROJECT_REVIEW.md supersede the preceding source-only profile note. V37 is applied locally. Home guidance, explicit candidate details/default resume, reviewed skills, change-sensitive evidence, database ranking and job-tool reuse are implemented. Existing drafts retain their exact values and snapshots; no prefill grants approval. Default full backend: 331 executed, zero failures/errors, five opt-in skips; all 12 enabled integration cases were exercised separately with one timeout passing on isolated retry. Full production-build browser: 71 passed/one optional provider skip; final two live PostgreSQL/default follow-ups passed; build/lint passed. See the review for precise evidence and limits. Subsequent V38 notification/search sources are in progress and unverified; do not mistake them for this delivery. Preserve all data/migrations/unrelated skills/, continue RELEASE_EXECUTION.md, deliver verified batches on main, and do not deploy publicly.

### Saved-search delivery and practice progress (2026-10-29)

NOTIFICATIONS.md, INTERVIEW_PRACTICE.md and the latest PROJECT_REVIEW.md describe complete filter persistence/edit/reopen, default-off verified-address digests/reminders, durable deduplication/cursors, confirmation-based unsubscribe, dedicated scheduling and aggregate diagnostics. V38 is applied locally; never rewrite it. Practice has domain tracks, honest structure/self-review guidance, saved sessions/progress, legacy compatibility and revision conflicts with safe copies. Full notification backend: 341 passed with all integration flags enabled; practice/package follow-up: 31 passed. Final full production-build browser: 74 passed/one optional provider skip; build/lint passed. See the review for corrected fixture failures and exact limits. Real sender activation and public deployment remain deferred. V39/connected-default-autofill sources are in progress, not locally applied or delivered by this batch. Continue the remaining release rows, preserve data/approval controls/unrelated skills/, and push verified deliveries to main under owner identity.

### Connected browser session and export races (2026-10-29)

Read CONNECTED_AUTOFILL.md and the newest PROJECT_REVIEW.md. V39 is applied locally and must not be edited. The extension connects through a one-use exact-origin Chrome port, receives confirmed Profile/default PDF snapshots in RAM and keeps explicit per-form approval/final human submission. No normal package transfer, bearer export or fake application is required. Disconnect/expiry/account changes close the session. Minimal private browser-reported audit metadata exports/deletes per owner and expires after 30 days. Source packaging pins the public origin without new host/storage/cookie permissions; store publisher setup remains separate. Snapshot refresh fixes original/version PDF races during rendering. Full all-enabled backend 350 passed; production-build browser 74 passed/one optional provider skip; final extension 12 passed; build/lint passed. No public deployment or real employer action occurred. V40/incremental-ingestion changes are unverified subsequent work and are not yet applied. Continue remaining RELEASE_EXECUTION.md rows after this delivery; preserve skills/, data and all applied migrations.

### Incremental ingestion and expanded public coverage (2026-10-29)

Read JOB_SOURCES.md, JOB_SOURCE_REGISTRY.md and the newest PROJECT_REVIEW.md. V40/V41 are applied locally and immutable. Collection now uses a shared durable manual/automatic request, two provider workers, expiring/fenced ownership and bounded 200-row transactions; committed boards appear before completion. Partial failures retain data and prevent unsafe closure. Per-provider progress and persisted cross-replica health are visible; Lever supports successful partitions/board health. The registry contains 111 verified public boards; sync-job-source-defaults.mjs maintains public defaults, and private workspace feed lists were extended without key changes. V41 preserves long real locations and bounds malformed rows. Full backend 359 passed; full browser 75 passed/one optional provider skip; build/lint, fresh V41 production HTTPS and real connected-extension fixtures passed. Live inventory/search timing and intermediate fixture/schema failures are documented in the review. Counts are observations, not freshness/salary guarantees. No public deployment, paid provider, real employer action or DB reset occurred. Continue remaining RELEASE_EXECUTION.md work after delivery; preserve skills/, all data and migrations.

### Final local release completion (2026-11-02)

Consult RELEASE_EXECUTION.md, PRODUCT_FEEDBACK.md, ACCOUNT_LIFECYCLE.md, deployment/RESUME_PDF_WORKER.md and the newest PROJECT_REVIEW.md. V42 is locally applied and immutable. Private feedback and default-off limited day/action events have owner-scoped retention/export/deletion and administrator-only review/metrics. Account downloads encrypt locally with a user-held passphrase; local decryption is supported and secrets never reach the API. The browser archive limit includes authenticated framing.

Original-template LaTeX now supports a separate HMAC-authenticated worker with bounded replay-safe requests, Bubblewrap 0.12.0+ namespaces and no Docker socket/privileged fallback. Production rejects the in-process Docker compiler. Real sandbox, revision/review races, active-PDF checks, original formatting, HTTPS viewing and stopped-worker recovery are verified. Keep the private internal network, caps/seccomp/resource limits, no-shell-escape and final saved-revision checks. Existing local Docker compilation remains available for development only.

Final all-enabled backend: 371 passed. Full production-build browser: 76 passed/one optional live-provider skip; later account/feedback follow-up four passed, encryption unit checks three passed, unpacked extension 12 passed. Build/lint, owned HTTPS, V42 backup/restore, monitoring and populated-catalog bounded reads passed; detailed artifacts and limitations are in the review. Runtime Maven scan retains two exact-version, time-limited non-applicability reviews; worker OS scan retains 75 high matches/18 CVEs and zero critical. Never call these clean scans or public-release certification. Automated motion remains below a 60-fps target.

The authorized local release register is complete; public hosting, real sender activation and invited beta remain expressly owner-deferred. Do not request accounts or deploy without a new instruction. Preserve all data/migrations, unrelated skills/ and final human application submission. Continue verified Git delivery directly to main under the configured owner identity, without assistant attribution.

November 2 advisory follow-up: the final web backend/frontend OS scans have zero matches after stable frontend Brotli/curl updates; follow-redirects resolves 1.16.2. npm retains 16 moderate package entries for one minimatch advisory with exact-version reviews through November 30. Audit-FrontendDependencies.ps1 retains complete output and rejects unreviewed/expired/incomplete results; Test-FrontendDependencyAudit.ps1 passes six positive/negative cases. These are scoped reviews, not a zero-advisory or public-release claim. Compiler worker scan remains the documented October 30 assessment of its unchanged image.

### Supplied audit verification and request bounds (2026-11-02)

Read AUDIT_FINDINGS_REVIEW.md and the newest PROJECT_REVIEW.md. The supplied F-01–F-04 and most security/workflow claims were stale; do not undo existing database paging, origin restrictions, retry/health or guarded reconciliation. Narrow confirmed corrections add storage-aligned JobCreateRequest limits, stable bounded fallback IDs for long valid manual jobs, blank-ID omission, and explicit JobService 400/404/409 responses. Existing short/stored IDs, authorization, global safe-error policy and V1–V42 remain unchanged.

Verified: clean Java 21 all-enabled backend 386 passed/zero skips; frontend build/lint passed. Read-only desktop/mobile browser checks rendered 24 jobs and confirmed suggestions, CORS rejection/private-route authentication, zero page errors and no horizontal overflow. Detailed evidence and the corrected audit inventory are in the review. App runs from a staged target JAR; runtime logs are ignored root *.log files. Stop identified app processes before Windows clean builds. No database resets, public deployment, live model calls or real employer actions. Preserve skills/ and continue owner-authorized main-branch deliveries.


### Original PDF retention and bounded pagination (2026-11-04)

Read PDF_LAYOUT_FIXES.md. V43 is applied locally: original PDF metadata plus owner-scoped binary storage. Profile/Studio multipart imports retain exact source bytes; unchanged downloads and connected-autofill attachments preserve their original page count/layout. Changed content cannot reuse stale bytes. Plain-text generated exports compact blank spacing and attempt bounded one-page fitting (minimum 9.5 pt body/36 pt margins), retaining all text; genuinely longer documents remain multipage. Structured designs and original LaTeX compilation retain their selected layout. Older PDF imports need reimporting once; PDF-only uploads cannot reconstruct original .tex source. Legacy preparation/worker behavior is unchanged.

All-enabled backend 409 passed; frontend build/type/lint passed; new PDF browser checks two passed; existing Studio/builder/Profile checks 15 passed across the regression and admin-enabled follow-up, with one optional live-provider skip. Focused actual connected extension verifies exact attachment bytes, explicit fill and no submission. Wider extension replay checks were resource-bound, not a complete passing suite. Rendered original/compact/LaTeX PDFs and actual browser preview were inspected. Preserve applied V43, unrelated UI/tailoring work and existing data. The requested AI/local tailoring investigation is deferred by the user's latest instruction; no provider/prompt/scoring changes belong to this PDF update.


### Contextual resume tailoring and honest comparison (2026-11-04)

Read RESUME_TAILORING_MECHANISM.md. Shared lexical validation and an anchored AI prompt limited output to copy edits; live synthetic tracing also found Unicode/prefix/self-citation rejection and partial-plan early return. AI now proposes contextual, evidence-linked rewrites, separately reviews them and repairs rejected edits once while retaining approved edits. Internal provenance cannot be supplied by provider JSON. Numbers/quantified phrases, named tools, common contribution markers, negation and section boundaries remain guarded. Safe deterministic cleanup supplements untouched lines; it never overwrites approved AI edits. Initial provider/review failures save nothing. Quota during optional repair can retain already-reviewed edits only, with a visible Partial AI draft warning. No local-only result is presented as AI success; unchanged final results return 422 without duplicate drafts.

Local mode remains deterministic, with structural cleanup and clearer capability copy. Relevance-v4 measures coverage, requirement context and terminology; permutation/repetition alone earn no points. Natural grammar is not automatically flagged as a new skill. Diff matching stays within source blocks and respects metric associations. This is a lexical estimate, not an ATS score or semantic proof. Human review and existing original/template/revision safeguards remain required.

Final verification: 427 all-enabled backend tests passed, zero failures/errors/skips; 57 focused checks passed; three new browser journeys passed including a real configured-provider PDF run, saved rendered export and no-duplicate handling. Existing Studio/builder/PDF regression passed 14 across the main run and ownership-fixture follow-up, with one optional legacy provider skip. Working and isolated staged frontend build/lint/type checks passed. Synthetic backend PDF: local 52 to 54; AI 52 to 55 with four reviewed contextual edits. Rendered PDF inspected; source snapshots, 20-client fact and missing Docker/Kubernetes evidence preserved. Provider rate limits were observed and are explicitly handled. All temporary browser fixtures were removed through the account API; live resume count returned to 908. No provider/key/dependency/schema change, public deployment or real employer action. Preserve unrelated pending interface work. Runtime uses the staged target JAR; verified deliveries use main under the owner identity.


### Contact-only autofill and tailoring recovery (2026-11-05)

Read CONTACT_AUTOFILL_UPDATE.md and the newest PROJECT_REVIEW.md entry. V44 is applied locally and immutable: contact-only browser snapshots are explicitly marked and never inferred from a missing legacy resume. Extension 1.1.1 fills saved contacts/LinkedIn/portfolio, never file inputs; default resumes are unnecessary. Keep legacy package compatibility, exact destination/revision/expiry checks, explicit fill approval and human submission. Original PDF downloads and LaTeX exports remain separate.

Failed tailoring cannot show an old draft as its new result. AI source duplication is removed; same-block evidence synthesis is prioritized, independently reviewed, and subject to the existing factual guards. Provider Retry-After drives a process-local cooldown; account quota itself is unchanged. Local mode remains rule-based and can honestly return no supported edits. Wrapped PDF bullet starts are not detached from trailing text.

Broad backend: 432 passed; final prompt/package follow-up: 47 passed. Five focused and thirteen existing browser cases passed across main/focused runs; nineteen extension cases passed across main/focused runs. Build/lint/types pass in working and isolated staged frontend. Synthetic PDF: local 52 to 54, AI 52 to 58, with original facts and missing qualifications preserved. The owner's private PDF remains unselected in the signed-out accessible browser and is not verified. Sixteen legacy browser test accounts were removed through the normal account API; live resume count returned to 908. See the review for intermediate failures and exact evidence. Preserve unrelated pending interface changes and skills/; no deployment or real employer submission. Continue verified main-branch deliveries under the owner's identity.
