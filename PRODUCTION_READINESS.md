# Production-readiness remediation — 2026-10-24

Public release remains blocked. This is a verified incremental hardening batch, not completion of the entire supplied audit or a penetration-test certification.

Latest status (2026-11-02) is tracked in RELEASE_EXECUTION.md and the newest PROJECT_REVIEW.md entry. The authorized local implementation and acceptance checks are complete, including memory-only revocable sessions, recovery/verification, shared abuse controls, private data controls, isolated original-template export, product journeys, optional feedback and local operational fixtures. Public hosting, real sender activation and invited beta remain owner-deferred. Recorded framework/npm/compiler advisories, actual-host isolation/operating ownership and performance limits still require public-release review. The findings and open-item lists below describe historical batches and are superseded by that register; they are not a current assertion that these software flows remain missing.

## Confirmed and addressed in this batch

| Audit | Evidence / change | Acceptance |
|---|---|---|
| A/B | Root Dockerfiles now build using Maven image and correct root contexts; runtime installs curl. Production frontend defaults to same-origin `/api/v1`. Compose requires DB/JWT/CORS values and binds exposed services to loopback for a separate TLS ingress. | Fresh container builds and local smoke checks; results recorded in PROJECT_REVIEW.md. |
| C | V22 adds USER/ADMIN roles, all existing and newly registered accounts default USER. SecurityConfig restricts shared job mutations, source refresh, global recalc and diagnostics to ADMIN. UserDetails reloads role from the database for each authenticated request. | Denied USER / allowed ADMIN regression tests. UI hides catalog maintenance from ordinary users; API remains authoritative. |
| D (partial) | Production startup rejects absent, predictable, too-short signing secrets and invalid/non-HTTPS CORS origins. | Guard tests; session rotation/revocation/reset/verification still open. |
| F | Resume prominence now retains the strongest position once, using max rather than min. `relevance-v2` makes the changed algorithm identifiable. Later repetitions no longer lower scores. | Repetition, zero/negative delta and reproducibility tests. Still an uncalibrated lexical estimate, not ATS or hiring probability. |
| I | V23 adds unique(user_id,job_id). Creation serializes per-user via a transactional database row lock and returns an existing application idempotently. Migration aborts on preexisting duplicates without deleting records. | Six concurrent creates return one ID and one event. Local duplicate preflight: zero duplicate pairs. |
| J | Referenced-original deletion returns 409 with a clear keep-or-delete-dependent-versions explanation; the transaction rolls back. | Conflict test. Recoverable archive UX remains future work. |
| K | Duplicate registration and data conflicts return 409, invalid transitions 409, inaccessible applications 404; unexpected failures use a generic correlated response. Malformed input 400 and access denial 403 are mapped. | Targeted API/security/error tests. A full endpoint-by-endpoint business-error audit remains open. |
| L | Legacy job/discovery lists use DB pagination capped at 100; offsets max 10,000; GET query values max 200 chars and query string 2,000. Match pages bounded. Application limiter caps auth/read/write/expensive operations with bounded identity storage; Nginx adds IP rate/body limits. | Query/rate limiter tests. Distributed quotas and representative load tests remain open. |
| Packaging | `.dockerignore` excludes secrets/dumps/generated output. scripts/New-SourceArchive.ps1 builds a source allowlist archive including uncommitted source, excluding local environment/data. Test libraries now use test scope. | Archive entry checks and container builds. No local secrets/dumps deleted or uploaded. |
| Docs/scaffolds | Springdoc upgraded from 2.6.0 to 2.9.1 following its official Boot 3 documentation. Browser automation scaffold now denies every target until an authorized adapter exists. | API documentation smoke test and denied-target regression. Main-source Playwright dependency remains deliberately packaged for the scaffold. |

Already fixed before this audit: LaTeX original save includes both format and source; dedicated template/revision/relevance/PDF tests exist; Docker-based local PDF compilation was visually and programmatically verified; a synthetic live Groq rewrite passed. The uploaded audit reflects an older snapshot in those areas.

## Deployable configuration is not public-release approval

Use an independently generated secret of at least 48 bytes and trusted HTTPS CORS origins in the deployment secret manager. Do not copy the development fallback. Run `docker compose --env-file <private deployment environment> -f docker-compose.prod.yml config --quiet`, then build and start on a controlled staging host. Place TLS ingress in front of loopback frontend port 8088. Databases/Redis have no published production ports. Do not print resolved Compose configuration because it includes secrets.

Provision an administrator only through trusted database operations after checking the intended account. Example parameterized operator action: `UPDATE users SET role='ADMIN' WHERE email=:verified_email;` Check exactly one affected row, record the grant, then sign in again for the UI role claim. Registration cannot grant roles; existing users are not automatically promoted. For browser catalog fixtures, use a dedicated temporary administrator token in E2E_ADMIN_TOKEN. Keep personal journeys under ordinary-user tokens.

The base production Compose disables legacy AI, resume AI and original-template PDF compilation. Local resume AI remains an explicit user configuration. The optional [isolated PDF worker](deployment/RESUME_PDF_WORKER.md) supplies authenticated, resource-limited hosted compilation without a Docker socket in either service. Its explicit overlay remains off until configured. Verify the target host's namespace/seccomp support before enabling it. Disabled capability must be documented in any release.

## Still open before public launch

- Dedicated production PDF worker and representative real-template visual regression coverage.
- Session refresh rotation/revocation, logout revocation, email verification/reset, stronger account abuse controls and secure refresh-token storage.
- Consistent consent records across all legacy AI endpoints; stronger semantic evidence validation and independently evaluated relevance datasets.
- Licensed India feed selection, cross-source deduplication, structured geography, calibrated skills taxonomy, source health/freshness operations and globally ranked best-match queries.
- Real notification delivery, reminders, account data export/deletion and retention policy. Application submission remains human-controlled employer-site handoff; no automation is advertised as completed.
- Distributed request limits, load/chaos tests, vulnerability scans, TLS/security-header review, accessibility and privacy review, managed secrets, monitoring/alerting, backup restore drills and operational ownership.
- Source archive exclusions prevent future distribution mistakes but cannot retract a previously shared archive or rotate its credentials. Credential rotation decisions require knowing whether live secrets were exposed.

Official Springdoc reference: https://springdoc.org/v2/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot

## Acceptance update — 2026-10-25

- Final backend suite: 146 passed, zero failures/errors/skips, including real LaTeX/PDF compilation. Maven succeeded but reported a 30-second fork-JVM shutdown timeout; test lifecycle cleanup remains unresolved.
- Frontend production build and lint passed. Earlier full browser run: 15 passed, one opt-in live-AI test skipped. Additional live PostgreSQL/browser regression after the authorization response fix passed: six concurrent creates produced one application/event; ordinary-user catalog writes returned 403.
- Both Docker images built; disposable production-container smoke passed fresh migrations, health privacy, same-origin API routing, USER denial and ADMIN OpenAPI. Compose syntax validated with synthetic configuration. Existing development volumes were not mounted by the smoke test.
- Local app restarted and checked: backend health UP, frontend HTTP 200 on localhost:5173. No real AI request was made in this audit batch.

## Unified product update — 2026-10-26

Home, sliding Resume Studio, source provenance/health and reviewed application preparation are implemented. Exact ATS deduplication is present, but broad licensed coverage, geography/taxonomy quality and global ranking still need work. Authorized API and static-browser submission contracts are verified against owned fixtures only; real employer adapters remain unconfigured/default-off. A separate bounded non-web application worker and opt-in hardened container overlay now exist; hosted browser assistance still requires deployment-host sandbox/egress verification and partner certification (see deployment/APPLICATION_WORKER.md). Hosted PDF compilation remains disabled pending its isolated worker.

See APPLICATION_ASSISTANCE.md and JOB_SOURCES.md. The newest PROJECT_REVIEW.md records final gates. Earlier statements that all submissions are external-only are historical; unsupported employers still use explicit human handoff. No universal automation or public-release readiness is claimed. Prior container smoke results must not be assumed to certify this new integration batch. The existing security/privacy/operations/notification roadmap remains open.

Final performance boundary for this batch: the repeat live refresh processed 2,898 supplied postings with zero additions/content updates/skips and healthy sources in 266.21 seconds under concurrent verification load. Bounded persistence-context work does not establish an overall speed improvement: the earlier refresh took 231.48 seconds under a different concurrent load. Source synchronization still needs profiling and asynchronous operation management before scaling. The final browser sample measured 50 ms median frame intervals, 116.7 ms p95, zero CLS and a 16.7 ms blank-page control. This does not demonstrate 60 fps. Keep these as release gaps rather than claiming production performance.
