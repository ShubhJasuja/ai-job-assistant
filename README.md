# Pathwise

Multi-user platform for job/internship management with deterministic matching, AI-powered analysis, resume tailoring, and application tracking with audit events.

## Problem Statement

Candidates need a clear way to compare opportunities, prepare truthful application materials and track their search. Pathwise connects employer listings with explainable relevance, reviewed resume tailoring and simple application outcomes.

## Current Product Status — 2026-11-02

Pathwise brings employer-sourced discovery, confirmed application details, job-centred resume/interview tools and simple outcome tracking into one workspace. Open a role, optionally tailor a resume or practise in the same panel, then apply on the employer website. Record the actual outcome without stepping through internal preparation phases. See [job workspace](JOB_WORKSPACE.md).

Discovery uses 111 verified public employer boards, incremental bounded collection, cross-instance leases, source health and a rate-limited compensation queue. Publication, creation and last-check timestamps remain distinct; pay is shown only when disclosed. [Source registry](JOB_SOURCE_REGISTRY.md) and [compensation contracts](JOB_METADATA.md) explain coverage and allowances. No paid aggregator or whole-market coverage is implied.

Resume import, reviewed description-based tailoring, autosave/conflict protection, a section editor, three templates, real PDF viewing and PDF/DOCX export retain saved revisions. Optional original-template LaTeX exports use a [separate isolated worker](deployment/RESUME_PDF_WORKER.md); the web service never needs its Docker socket. See [Resume Studio](RESUME_STUDIO.md) and [structured builder](RESUME_BUILDER.md).

[Connected Chrome/Edge autofill](CONNECTED_AUTOFILL.md) pairs once per session and reuses confirmed Profile details and the saved default PDF on supported forms. Inspection and explicit fill approval remain required; final submission stays with the user. The [file package](extension/README.md) remains an optional legacy fallback. Queued server execution is restricted to explicitly configured authorized adapters and is disabled for real employers by default; see [application assistance](APPLICATION_ASSISTANCE.md).

Revocable in-memory sessions, verification/recovery, complete saved-search filters, opt-in digests/reminders, practice history, encrypted account downloads/deletion, private feedback and default-off limited usage measurement are implemented. Local HTTPS, isolated exports, backup/restore, monitoring, browser and extension checks have passed. Optional services require explicit configuration; no real recipient emails, live model calls or employer submissions are implied by owned fixtures.

The authorized local implementation is complete in [the release register](RELEASE_EXECUTION.md). Public hosting, real sender activation and invited beta are owner-deferred. The newest [project review](PROJECT_REVIEW.md) records actual test evidence, scoped advisory reviews, performance limits and remaining public-release prerequisites. Historical foundation descriptions below do not supersede that register. Relevance is an internal estimate, never an ATS or hiring guarantee.

## Historical foundation features

- **Auth & Profile Foundation** (Phase 1 / 2 — `484d9ec` / `f86ad21`): JWT auth (`jjwt` 0.12.6), `CandidateProfile`, `Preferences`, `Education`, `Experience`; `SecurityConfig` with public GET; env-driven Docker (no hardcoded secrets).
- **Job Ingestion & Management** (Phase 3 — `f46654a`): `ManualJobIngestion`, `V2/V6/V7` migrations, `Application` + `ApplicationStatus` + audit events (`V4`).
- **Personalized Job Matching** (Phase 4.1 — `4f262cd`): deterministic weight-based engine (skills 40%, experience 20%, location 15%, education 10%, remote 10%, role keywords 5%). Duplicate prevention via `source + sourceJobId`. Public `GET /api/v1/jobs` only.
- **AI-Powered Job Analysis** (Phase 4.2 — `233e8bc`): `AIProvider` interface; `NoOpAIProvider` default (disabled); `OpenAIProvider` via `RestTemplate` with Bearer auth from env `AI_API_KEY`. Structured JSON output with parse fallback; `sanitize()` defense; disabled by default (`ai.enabled=false`). Endpoint: `POST /api/v1/ai/analyze/{jobId}`.
- **AI-Powered Resume Tailoring** (Phase 4.3 — `394e5e0`): `POST /api/v1/ai/tailor/{resumeId}/{jobId}`. Uses existing `Resume` entity (`content` field — actual resume text, not metadata only). Current-user isolation via `SecurityContext`; AI disabled default; structured JSON + sanitize.
- **Application Tracking Status Automation** (Phase 4.4 — `bba1721`): `PUT /api/v1/applications/{appId}/status`. Explicit transition rules enforced in `ApplicationService` (see rules below); audit events (`ApplicationEvent`) recorded. User ownership enforced (`app.getUser().getId()` vs `SecurityContext`).

## Technology Stack

- Java 21 / Spring Boot 3.5.16
- Spring Data JPA / Flyway / PostgreSQL (Docker Compose uses PostgreSQL 15)
- Spring Data Redis / Spring Security / JWT (`jjwt` 0.12.6) / Lombok
- Maven 3 / Docker Compose / nginx
- OpenAPI (springdoc-openapi-starter-webmvc-ui 2.6.0)

## Repository Structure

```
src/main/java/com/jobassistant/
  controller/     AuthController, JobController, MatchController, AIAnalysisController,
                  ResumeTailoringController, ApplicationController, ProfileController
  service/        JobService, MatchService, AIAnalysisService, ResumeTailoringService,
                  ApplicationService, CurrentUserService, MatchingEngine
  entity/         Job, Resume, User, Application, CandidateProfile, Education, Experience,
                  Project, Skill, Preferences, ApplicationEvent
  enums/          ApplicationStatus
  ai/             AIProvider, OpenAIProvider, NoOpAIProvider, JobAnalysisResult,
                  ResumeTailoringResult, CoverLetterResult
  repository/     JobRepository, ResumeRepository, ApplicationRepository, etc.
  dto/            UpdateStatusRequest
```

## Prerequisites

- Java 21
- PostgreSQL (or Docker Compose)
- Redis (optional; default localhost)
- Maven 3
- PowerShell / bash for commands

## Setup Instructions

Copy environment template (no secrets exposed):

```powershell
cp .env.example .env
# or on Windows PowerShell:
Copy-Item .env.example .env
```

Edit `.env` to set placeholders (defaults already present in `application.yml`):

```bash
DB_HOST=localhost
DB_PORT=5433
DB_NAME=jobassistant_db
DB_USER=jobadmin
DB_PASSWORD=<set-your-password>
REDIS_HOST=localhost
REDIS_PORT=6380
JWT_SECRET=change-me-at-least-32-characters-long
# AI optional and disabled by default:
AI_ENABLED=false
AI_API_KEY=
```

Run with Maven (tests use embedded DB / test profile):

```powershell
mvn clean test
```

Docker Compose (env-driven, no hardcoded credentials):

```powershell
docker compose up -d
```

Run application:

```powershell
mvn spring-boot:run
# or after packaging:
mvn clean package
java -jar target/ai-job-assistant-0.0.1-SNAPSHOT.jar
```

Run the frontend in a second terminal:

```powershell
Set-Location frontend
npm ci
npm run dev
```

The frontend defaults to `http://localhost:8080` for the API; set `VITE_API_BASE_URL` to override it.

Job discovery ingests a verified starter set of public Greenhouse boards by default:
Stripe, Anthropic, Datadog, Cloudflare, and MongoDB. Refresh runs at startup and every
six hours. Override `GREENHOUSE_BOARDS` with comma-separated `board=Company` values.
Lever and RSS sources are opt-in via `LEVER_SITES` and `RSS_FEEDS`. Authenticated
users can trigger a refresh with `POST /api/v1/job-sources/refresh`.

## API Endpoints

Public (no auth):
- `GET /api/v1/jobs` — legacy job list; `GET /api/v1/jobs/search?offset=0&limit=24` — bounded search results with total and next-page metadata
- `GET /api/v1/jobs/suggestions?query=java&field=keyword` — keyword or location suggestions
- `GET /api/v1/jobs/{id}` — single job; `GET /api/v1/jobs/duplicate-check`

Public authentication endpoints:
- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`

Auth required (JWT via `Authorization: Bearer <token>`):
- `POST /api/v1/job-sources/refresh` — refresh configured public job sources and return ingestion counts
- `GET /api/v1/discovery/page?offset=0&limit=24` — personalized, bounded job discovery results
- `POST /api/v1/applications` — create (user derived from SecurityContext; never from request body)
- `PUT /api/v1/applications/{appId}/status` — update with transition rules (Phase 4.4)
- `GET /api/v1/applications/{appId}/events` — audit trail
- `GET /api/v1/applications/stats`
- `GET /api/v1/matches` / `POST /api/v1/matches/recalc` / `POST /api/v1/matches/recalc/me`
- `POST /api/v1/ai/analyze/{jobId}` — AI job analysis (disabled by default)
- `POST /api/v1/ai/tailor/{resumeId}/{jobId}` — resume tailoring (disabled by default)
- `GET /api/v1/profile` / `PUT /api/v1/profile`

## Status Transition Rules (Phase 4.4 — verified in service layer)

Enforced by `ApplicationService.isValidTransition()`:

- DISCOVERED → SHORTLISTED / WITHDRAWN
- SHORTLISTED → REVIEWING / WITHDRAWN
- REVIEWING → READY_TO_APPLY / WITHDRAWN
- READY_TO_APPLY → APPLIED / WITHDRAWN
- APPLIED → OA / INTERVIEW / REJECTED / WITHDRAWN
- OA → INTERVIEW / REJECTED / WITHDRAWN
- INTERVIEW → OFFER / REJECTED / WITHDRAWN
- OFFER → WITHDRAWN (terminal exit only)
- REJECTED / WITHDRAWN → terminal (no outbound transitions)

Rejection from any active stage is supported (e.g., APPLIED → REJECTED). Withdrawal allowed from any non-terminal state.

## Authentication

Stateless JWT (`jjwt` 0.12.6); `SecurityConfig` allows CORS with credentials; `HttpMethod` import fixed; `SecurityContext` holds principal (email string for JWT). User derived exclusively from `SecurityContext` — never from request parameters (`userId` never accepted by controllers).

## AI Configuration

Disabled by default (`ai.enabled=false`; `AIProvider` is `@ConditionalOnProperty`). To enable with real OpenAI:

```bash
AI_ENABLED=true
AI_API_KEY=<your-key-only-if-enabled>
```

Live OpenAI integration with real API key has not yet been verified in this environment. `OpenAIProvider` uses `RestTemplate` with `SimpleClientHttpRequestFactory` (connect 5000ms / read 15000ms), structured JSON output, and `sanitize()` for untrusted input defense. API key passed via `headers.setBearerAuth()` and never logged.

## Tests

Verified: `mvn clean test` → **77 tests pass**, 0 failures, `BUILD SUCCESS` (2026-10-21). From `frontend/`, `npm run build` type-checks and produces the production bundle.

Mocked tests for Phase 4.2 (`AIAnalysisTest`) and Phase 4.3 (`ResumeTailoringTest`) and Phase 4.4 (`ApplicationStatusTransitionTest`) use `@MockBean`; no external API calls.

## Security Considerations

- User isolation via `SecurityContext`; no client `userId` params accepted.
- `sanitize()` filters embedded instruction strings; structured JSON with parse fallback; not guaranteed injection-proof (defense-in-depth only).
- No hardcoded secrets in repository (`docker-compose.yml` uses env vars; `.env.example` template provided).
- Public job reads/search/suggestions are intentional; personal discovery and mutations require auth.
- `ApplicationService` enforces ownership (`app.getUser().getId()` matching `currentUserId`); missing / wrong-owner / inactive resources return `RuntimeException` (existing error convention).

## Known Limitations

- Live OpenAI API verification with real `AI_API_KEY` not performed.
- Job entity has no `user/owner` field (only `isActive`); user isolation not possible for jobs.
- `ApplicationStatusTransitionTest` uses generic assertions (full transition matrix already enforced by service layer; mock tests cover valid/invalid/rejection paths).
- Resume uses `content` string for tailoring (no invented fields); no external scraping / cover-letter generation implemented.
- Frontend covers job discovery and basic application tracking; resume-tailoring review and the full application workflow are not yet integrated end-to-end.
- `MiniRedis-Sandbox` is preserved untouched.

## Completed Phases

| Phase | Commit | Scope |
|---|---|---|
| 1 | `484d9ec` / `f46654a` | Auth (JWT), Candidate Profile, Job Ingestion & Management |
| 2 | `484d9ec` / `f86ad21` | Security hardening (remove hardcoded DB creds), Docker/env setup |
| 3 | `f46654a` | Job ingestion, matching base, application tracker schema |
| 4.1 | `4f262cd` | Personalized Job Matching |
| 4.2 | `233e8bc` | AI-Powered Job Analysis |
| 4.3 | `394e5e0` | AI-Powered Resume Tailoring |
| 4.4 | `bba1721` | Application Tracking Status Automation |

## Future Roadmap (not completed)

- Live OpenAI integration verification (optional, separate task)
- Complete resume-tailoring review/version comparison/acceptance/export UX
- Application notes, follow-up reminders, recruiter history and notification delivery
- Persisted saved searches and job/match alerts
- Production-grade source monitoring, observability and deployment/restore runbooks
- Full accessible frontend coverage and browser-based end-to-end journeys
- Phase 4.4 mocked test expansion (explicit missing-app / withdrawal paths if desired)
- Coverage for all transition matrix paths via mocked tests (current service layer already enforces rules)

## Current Implementation Plan (2026-10-22)

The full audit, findings register, and phased plan live in [`AGENTS.md`](AGENTS.md) — "Audit & Implementation Phases". Summary:

1. **Database-backed job search** (in progress) — replace in-memory `findAll().stream()` filtering/pagination in `JobService` with a JPA Specification / JPQL query plus `Pageable`; add index migration V15. Currently the biggest scalability/correctness gap.
2. **CORS & security hardening** — tighten `SecurityConfig` wildcard-origin-with-credentials configuration.
3. **Source health & retry** — bounded retries/backoff/circuit-breaking on ATS feed calls.
4. **Stale/closed listing cleanup** — scheduled deactivation of listings past their refresh window.
5. **E2E / frontend coverage** — Playwright journeys for search → filter → apply.

Hard constraints: no commits/pushes, no DB/volume resets, no edits to applied migrations (V1–V14), AI stays disabled by default, only authorized feeds, and application submission always requires explicit user review and approval.

## Latest working-tree status (2026-10-23)

Consult PROJECT_REVIEW.md for the current verified inventory; the historical implementation plan above is superseded. Database search, explicit CORS, feed retries/reconciliation, private workspace pages, resume review/versioning, application notes/history, and saved searches are implemented locally. Notification delivery and full production release assurance remain outstanding.

India is the initial discovery filter, with an all-countries switch. The configured Greenhouse boards now include Razorpay. LinkedIn and Internshala links open those services directly; their listings are not scraped or imported. Listing dates depend on provider metadata and may reflect updates.

Evidence fit scores use profile skills, explicit experience years, location, role and disclosed job requirements. Enter actual experience years in Profile; missing evidence receives no points. Scores are not hiring probabilities.

Use the Resume studio workflow below. The older selected-job tailoring flow is superseded.

## Resume studio (latest flow)

Open Resumes and import PDF/TXT, the original single-file .tex source, or pasted text. Paste a job description, generate a separate draft, review the actual wording changes and relevance comparison, save, and approve before export. LaTeX versions compile the retained template using the isolated optional Docker compiler; PDF-only imports cannot recover that source. Local editing is conservative; optional Groq AI produces contextual rewrites with a separate evidence review. See [RESUME_STUDIO.md](RESUME_STUDIO.md) for setup, privacy, scoring, supported templates and limitations. AI and original LaTeX compilation default off; structured/text PDF export does not need that compiler. See [RESUME_BUILDER.md](RESUME_BUILDER.md) for autosave, actual PDF viewing, templates and editable DOCX.

PDF imports retain their exact uploaded layout for unchanged downloads and connected autofill. Regenerated text resumes use bounded compact typesetting with complete extractable text. Reimport older PDF-only originals once to retain their source file; use `.tex` imports to preserve a LaTeX template when tailoring. See [PDF fidelity and pagination](PDF_LAYOUT_FIXES.md).

## Production deployment and audit status

See [PRODUCTION_READINESS.md](PRODUCTION_READINESS.md) for the verified remediation scope, environment requirements, administrator provisioning, staging checks and remaining public-release blockers. Shared catalog mutations require ADMIN; new and existing accounts default to USER. The production frontend uses the same-origin API proxy. Optional hosted original-template PDF export uses the separate [isolated PDF worker](deployment/RESUME_PDF_WORKER.md); it stays off until explicitly configured. Use `scripts/New-SourceArchive.ps1` for source-only distributions instead of zipping the working directory. Public deployment is currently owner-deferred.

### Latest workflow improvements

Resume Studio has per-item trash actions, protected original deletion and recoverable tailored versions. Applications opens as a compact list with a details drawer; Board remains optional. Interview Prep now guides question selection, a single answer editor, practice and saving. Discovery adds verified Tide, Groww, Paytm and Sarvam boards, country normalization and server-side date/relevance sorting. Optional Jooble India setup and its finite lifetime request budget are documented in [JOB_SOURCES.md](JOB_SOURCES.md). See [WORKFLOW_SIMPLIFICATION.md](WORKFLOW_SIMPLIFICATION.md) and the newest [PROJECT_REVIEW.md](PROJECT_REVIEW.md) for verification and remaining limits.
