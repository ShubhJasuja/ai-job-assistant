# Pathwise unified product implementation — 2026-10-26

## Audit evidence
- App.tsx initializes landing only without a JWT, hides it on auth-token changes, and defaults successful auth to Overview/Profile. Logo and hash restoration have separate routes. Existing Home aliases must converge without dropping private deep links or unsaved-work guards.
- JobSourceRefreshSchedule is enabled by default and @EnableScheduling is present; default fixed delay is six hours. Latest local scheduled run: four Greenhouse boards failed, 408 postings fetched from remaining boards, two added, 406 updated. Incomplete refresh correctly retained unseen listings. Database: 2,821 Greenhouse rows, 2,696 active; no populated Lever/RSS source. Counts are observations, not guarantees. Provider timestamps must not be presented as publication dates when they are merely updates.
- Health registry is process-memory only and provider-level. HTTP Retry-After is truncated to two seconds (can retry before permission). Board failures are aggregated; a single failed board prevents reconciliation of every board. Job upserts count every observation as updated and rewrite skills. Public feed lacks source/capability filters and source-health presentation.
- ApplicationAutomationService always rejects automation. PlaywrightSessionManager always denies navigation and returns placeholder field detection; it does not retain/close Playwright itself. ApplicationDraftService has no complete ownership-derived controller/review/submission integration and accepts caller hashes. Do not expose that scaffold directly.
- ResumeStudio keeps correctness in shared editor state but renders all sections together. Step navigation scrolls; the spotlight assumes all targets are mounted. A panel workflow must preserve revisions/dirty state, gate export and update tour navigation.

## Ordered implementation and gates
1. Audit and this plan. Preserve all dirty files, existing data, applied migrations and human submission safeguards.
2. Permanent Home for visitors and authenticated users; real account summary/saved jobs/reminders, compatible hash aliases, shared navigation. Gate routing/auth tests.
3. Cohesive branded page headers and common controls across existing surfaces, preserving specialized editors and tracker. Gate desktop/mobile snapshots and existing journeys.
4. Four animated resume panels with persistent editor state, validated navigation and adapted tour. Gate upload/save/local tailoring/review/approval/LaTeX export, back navigation, unsaved state and reduced motion.
5. Source-specific schedules/observability, correct publication/check timestamps, new documented Ashby connector, verified board configuration, common filtered feed, safe duplicate/expiration handling. Add sequential migrations only. Gate source fixtures, DB query/pagination tests, live authorized public-feed checks and failure UI.
6. Persisted application preparation, exact-payload approval, durable attempt claiming/idempotency, uncertain-result safety and tracker linkage. Server-derived ownership. Typed API and browser adapter contracts, deny-by-default capabilities, strict destination/network restrictions and lifecycle cleanup. Controlled employer fixtures prove real form filling/submission/receipt handling. No real employer submission during tests. External fallback for unconfigured employers.
7. Focused tests per batch, full backend and frontend gates, browser journeys, desktop/mobile visual review, operational/permission limits documented honestly.

## External integration boundary
Ashby documents a public per-board postings API; this is not whole-ATS discovery. LinkedIn's documented Job Posting API is partner-oriented posting infrastructure, not an unrestricted job-search feed. Internshala ingestion needs explicit permitted access; no authorized feed has been supplied. Neither will be scraped or represented as native ingested coverage. Broad India coverage and real employer submission may require separately licensed feeds/partner permissions. Continue implementing/test-driving independently of those credentials.

Primary references: https://developers.ashbyhq.com/docs/public-job-posting-api and https://learn.microsoft.com/en-us/linkedin/talent/job-postings/api/sync-job-postings . Deployment remains blocked by the existing production-readiness roadmap and any new unverified integration requirements.

## Implementation delivered

| Area | Principal files | Result |
| --- | --- | --- |
| Shared Home and navigation | `App.tsx`, `ProductHeader.tsx`, `Landing.tsx`, `HomePersonalization.tsx`, `product.css` | Root/Home/Overview aliases converge for visitors and signed-in users; private deep links survive authentication. Real account activity, saved roles, draft review and follow-ups sit alongside the preserved cinematic landing. |
| Resume panels | `ResumeStudio.tsx`, `ResumeProgress.tsx`, `ResumeTour.tsx`, `resume-flow.ts` | Four sliding panels retain parent editor state. Forward validation protects unsaved originals and unreviewed exports. Guided tour follows mounted panels. Existing snapshots, revisions, comparison, scoring, local/optional AI and LaTeX exports remain connected to the same APIs. |
| Unified discovery | `SourceStatus.tsx`, job services/controllers/DTOs/repositories, `AshbyJobSource.java`, source HTTP/health/scheduler/writer | Database filters, provenance, supplied salary/experience, real check/publication timestamps, persisted health and per-source cadence. Verified Meesho/CRED/Notion coverage. Exact ATS deduplication and safe complete-refresh closure. |
| Reviewed applications | `ApplicationPreparation.tsx`, `Workspace.tsx`, `ApplicationPreparationController.java`, `service/assistance/` | Private immutable payload/attachment snapshots; revision/hash-bound approval; durable attempt claim; actual authorized API/static browser contracts; receipt-backed tracker updates; uncertain outcomes block retries; unsupported sites use honest human handoff. |
| Persistence and gates | New migrations V24–V26, backend fixture/PostgreSQL tests, frontend browser tests, CI | Source health/metadata, reviewed attempts/audit and provenance. Real PostgreSQL covers complete/partition closure, beyond H2. Java Playwright upgraded to 1.64.0; CI installs its matching Chromium and runs the full UI integration fixtures after building the frontend. |

## Additional verified defects

- PostgreSQL bound the nullable whole-source partition as binary in a string-position expression. Replaced the null sentinel with an explicitly typed empty-string scope; real PostgreSQL now verifies both complete-source and board closure.
- Development configuration logged every SQL statement twice, substantially slowing ingestion. SQL diagnostics are opt-in. Unchanged skill rows are preserved, and the persistence context is flushed/cleared in bounded batches without committing partial source transactions.
- Several older Spring tests inherited the development profile. They now use isolated test configuration, and tests explicitly disable resume AI. PostgreSQL migration tests validate actual migrations with the PostgreSQL dialect.
- Select labels in application preparation included option text in their accessible names. Explicit labels make the controls reliably accessible and testable.

Verification outcomes and current release limitations are recorded in the newest PROJECT_REVIEW.md entry. Detailed source and employer integration boundaries are in JOB_SOURCES.md and APPLICATION_ASSISTANCE.md. No real employer submission, live AI request, commit, push, database reset or applied migration rewrite was performed.
