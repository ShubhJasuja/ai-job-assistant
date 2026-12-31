# Pathwise production remediation

This records the local work against the production-readiness audit. Verification used disposable accounts, containers and employer fixtures. See [the deployment runbook](DEPLOYMENT.md) for the exact Vercel and OCI setup.

## A. Findings and fixes

| Finding | Cause and change | Evidence and status |
| --- | --- | --- |
| F1 · Vercel API routing | A bare static deploy served only SPA assets. `frontend/vercel.json` and `scripts/build-vercel.mjs` generate a same-origin external API route, a separate static directory, and browser headers. `deployment/Caddyfile.oci` and its Compose overlay restrict the OCI origin. | Route tests, real Build Output API build, isolated Caddy forwarding and full Compose validation. Vercel-hosted route pending. |
| F2 · Hosted session continuity | The application's host-only Strict cookie requires the website's origin. The proxy preserves the path, cookies and browser origin. Production account mail validates its link origin against the trusted CORS list. | Local HTTPS sign-in, reload, rotation and sign-out passed. Hosted cookie forwarding and cache behavior pending. |
| F3 · CI and sandbox | The previous runner depended on an apt transaction during Playwright install. `.github/workflows/verify.yml` pins the Ubuntu image, fetches the required browser revisions and adds the browser suite. `ResumePdfWorker.java` reports distinct startup checks and requires a sentinel from the network-isolation probe. | The hardened worker passed locally. Exact-SHA GitHub checks, the historical Linux sandbox failure, and the actual OCI kernel/architecture require release-runner verification. |
| F4 · PDF fidelity and export | A PDF upload supplies exact original bytes, and a supported LaTeX source supplies the editable layout. The production renderer stays in the private worker. `ResumePdfWorker.java` strengthens isolation checks, and `deployment/RESUME_PDF_WORKER.md` defines the host gate. | Actual compilation, text/page checks, reviewed HTTPS export and outage/retry passed with synthetic sources. Verify representative real templates on the intended host. |
| F5 · Persistence and recovery | Named volumes survive a container restart. Host-loss recovery needs independent storage. `deployment/operations/sync-oci.sh` and its systemd units copy only approved ciphertext and signature objects. `restore.sh` commits restoration and privacy reconciliation together and rejects future ledger timestamps. | Transfer fixture and existing restore protections exercised locally. The real bucket and a fresh deletion ledger after complete host loss remain launch gates. |
| F6 · Resume AI activation and budget | The production Compose service hardcoded the opt-in off. `docker-compose.prod.yml`, `ResumeAiRanker.java`, and `DistributedRequestLimiter.java` wire opt-in server credentials, shared minute/day budgets and two concurrent provider calls per API process. Every provider generation, evidence check and repair consumes budget. | Mock-provider tests exercise evidence review, rejection, 429 and zero provider sends after budget denial. Real provider quality, quota and data terms remain unverified. |
| F7 · Extension production identity | The unpacked archive had an exact origin and fixed ID, while a signed item can use its own identity. `browser-extension-id.ts`, `BrowserConnection.tsx`, and `scripts/package-extension.mjs` support an explicitly configured signed ID and exact origin packaging. | ZIP and owned HTTPS extension fixture exercise the unpacked identity. Publisher review and signed installation on the hosted origin remain pending. |
| F8 · Resume import bounds | Profile and Studio advertised different limits and Studio sent LaTeX twice. `resumeImport.ts`, `ResumeStudio.tsx`, `ApplicationProfile.tsx`, and `ResumeService.java` enforce the matching type, byte and text limits and preserve the original LaTeX source. | Browser import regression covers invalid UTF-8, an oversized TXT and a valid LaTeX source above the TXT limit. |
| F9 · Origin trust and request bounds | External proxying requires verified client identity and a body limit. `Caddyfile.oci` requires the shared credential, replaces the caller IP and strips ingress headers. `nginx.conf` uses the same 2,000,000-byte request cap as the API. | Local origin, cookie, body and denial fixture. Hosted spoofing and distinct-client rate limits remain a release gate. |
| F10 · API resource contention | PDF parsing previously collected all extracted text before checking the result size. `ResumeTextExtractor.java` limits output as it is written and permits two active parsers. Existing provider fetch limits and feed concurrency remain in place. | Compressed PDF extraction regression and existing bounded read smoke. Representative host load, queue lag and peak heap remain unmeasured. |
| F11 · Browser portability and safe data | Tests assumed the development API and the runner wrote fixture accounts into the development database. `frontend/playwright.config.ts`, `frontend/e2e/`, and `scripts/Test-LocalBrowser.ps1` use a configurable API and an isolated HTTPS production stack with disposable volumes. | Browser suite and isolated restart tests. Exact-SHA CI remains pending. |
| F12 · Mail launch | The sender requires verified SMTP and public DNS. `AccountMailService.java` rejects untrusted production link origins. `monitor.sh` reports aggregate stale and failed queue counts, and the owned monitor fixture tests alert and recovery. | Test mail transport and owned webhook coverage. Brevo delivery, DNS and OCI SMTP access remain pending. |
| F13 · PDF preparation timeout | The Java fixture used a 30-second default while the application allows 100 seconds for preparation. `ApplicationUiIntegrationTest.java` applies the intended timeout to the draft save and PDF review wait. | All three owned application UI integrations passed in the first full suite. Hosted preparation latency remains unmeasured. |

The cleanup also defers landing-page suggestion calls, removes the unused React Query dependency and obsolete general-provider configuration examples, and consolidates the frontend test command.

## B. Verification

| Check | Local result |
| --- | --- |
| Backend suite | 449 run, 448 passed, one owned PDF fill-only browser-worker timeout, zero skipped. The isolated rerun passed all three application UI integration cases, including the timeout case, and produced the executable backend JAR. |
| Frontend checks | Production Vite and Vercel builds, ESLint and Playwright TypeScript checks passed. Vercel routing tests passed 2/2 and encrypted account export tests passed 3/3. The fixture ingress key was absent from the static output. |
| Browser suite | 99 cases passed across the full and focused isolated HTTPS runs. Three live-provider cases were intentionally skipped. The first run had eight failures. After the synthetic catalog and stale expectations were corrected, seven cases passed together and the final discovery case was split into two independently verified API and UI checks. |
| Browser extension | 19 standalone cases and both connected HTTPS cases passed. Pairing, replay denial, contact and profile-link fill, and manual upload and submission boundaries were exercised. |
| Application worker | The existing local Linux worker image passed outer chroot denial and its sandboxed browser self-check. All three owned application UI integrations passed on the isolated rerun. The backend suite also passed the 26 real PostgreSQL Testcontainers cases. |
| PDF worker | Built the current renderer on local Linux container layers. The sandbox, authenticated original and tailored compilation, page and text checks, invalid input recovery, and replay/tamper denial passed. A local HTTPS browser exported an approved version. The stopped worker returned 503 and the same revision exported after restart. |
| Production-container smoke | Local API and web artifacts ran on existing Linux runtime layers. Fresh migrations, paging beyond 10,000 records, cookie rotation, role isolation, Redis failure and recovery, and saved application persistence after PostgreSQL and API restarts passed. The final Maven package used a separate target directory because the development JAR was locked. |
| Recovery and operations | Actual encrypted backup and restore, deletion replay, transaction rollback after reconciliation failure, tamper and non-empty denial, immutable OCI transfer fixture, and mail/source alert and recovery checks passed. |
| Security and configuration | Local OCI ingress checked query, origin, trusted IP, cookie and cache headers, access denial and the 2 MB request limit. Full Compose overlays validated with synthetic values. Dependency gates reviewed all six npm package findings and two Maven advisory matches across 127 Maven runtime coordinates. |
| Read-load fixture | Initial 15-second read timeout. The isolated rerun returned HTTP 200 for 96/96 requests at concurrency eight, with 215 ms p95 on the small synthetic catalog. |

## C. Deployment verdicts

| Component | Verdict | Release gate |
| --- | --- | --- |
| Vercel frontend | READY PENDING HOSTED VERIFICATION | Hosted rewrite, trusted proxy headers, cookies, auth and CDN cache behavior |
| Oracle backend | READY PENDING HOSTED VERIFICATION | OCI TLS, reachability, client IP attribution and representative capacity |
| PostgreSQL | BLOCKED | Real independent backup retrieval and a current deletion ledger after loss of the primary host |
| Redis | READY PENDING HOSTED VERIFICATION | Persistent volume, readiness and failure recovery on OCI |
| PDF and LaTeX worker | READY PENDING HOSTED VERIFICATION | Actual runner and OCI kernel/architecture preflight, plus representative templates |
| Resume AI | READY PENDING HOSTED VERIFICATION | Provider credentials, quota, consent and synthetic quality evaluation |
| Browser extension | READY PENDING HOSTED VERIFICATION | Owner-controlled signed extension and pairing on the public website origin |
| CI/CD | BLOCKED | Green checks for the exact release SHA and confirmation of the worker sandbox on that runner |
| Overall application | BLOCKED | Hosted API/session verification, safe recovery drill, release checks and operational sign-off |

## D. External requirements

- A Vercel project, OCI host and database, stable staging and public DNS, and an independently generated ingress credential.
- Private OCI Object Storage, a scoped instance principal, independent recovery credentials, and an authoritative recovery source for fresh account-deletion receipts. Verify archive retrieval and restore on a separate environment.
- External uptime monitoring and an owner for alerts, provider failures, backup freshness and recovery.
- A verified Brevo sending domain, SMTP access from OCI and an owned test inbox. Optional AI requires its own configured credentials and authorization for synthetic provider tests.
- An owner-controlled browser extension publisher account and a signed staging or release installation.
- An authorized release SHA on GitHub with a compatible runner and complete checks.

## E. Deployment instructions

Follow [the Vercel and OCI deployment runbook](DEPLOYMENT.md). The linked operations, mail, PDF and extension guides describe each optional service and its acceptance checks.

## F. Release decision

The release remains blocked. Local testing covers application behavior, ingress policy, isolation, and restoration into a disposable database. A safe public launch still requires the exact release CI run, actual hosted sessions and proxy behavior, representative OCI performance and worker checks, and an independent recovery drill that preserves recent account deletions.

## Backend dependency review

The December 31 runtime inventory matched 16 Maven advisories. Tomcat 10.1.62 and HttpClient 5.6.4 remove two matches. Pathwise's JWT parser now accepts only bounded, uncompressed signed tokens. It rejects encrypted token shapes before parsing. The remaining version matches are recorded with the specific Pathwise configuration or code path that excludes each affected feature in [dependency-advisory-review.json](../dependency-advisory-review.json). The release audit still fails for any match without a current exact-version review. Review these entries again by January 31, 2027, or when any cited dependency or feature changes.
