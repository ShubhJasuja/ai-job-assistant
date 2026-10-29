# Pathwise release execution

Authorized 2026-10-28: complete the production and user-experience improvements discussed with the owner. This is a continuing implementation, not a claim that the whole product is finished. Preserve existing private data and human approval controls. Verified batches are delivered on main under the configured owner identity.

Owner clarification: **do not deploy now**. Complete implementation, local/container verification and deployment artifacts; defer public hosting, DNS/certification, real sender activation and externally invited beta runs. Do not request hosting accounts or publish the application during this implementation.

## Delivery sequence and acceptance

| Workstream | Current state | Completion gate |
|---|---|---|
| Revocable account sessions | In-memory access/bootstrap, cross-tab isolation, shared quotas and bounded response workers verified locally and through HTTPS containers | HttpOnly refresh cookies, hashed single-use credentials, replay/expiry rejection, device/logout-all revocation, trusted-origin guards, renewal preserving unsaved edits, cross-account isolation, PostgreSQL and real browser tests |
| Recovery and verified email | Verified with owned SMTP/browser; sender activation deferred with public deployment | Expiring single-use links, generic request responses, rate limits, durable delivery, password reset revoking sessions, account UI and local mail-fixture end-to-end checks; real delivery requires owner configuration |
| Private data controls | Verified API/PostgreSQL/browser/restore, including post-snapshot deleted-ID reuse protection | Owner-scoped complete export, reauthenticated deletion with active-execution safeguards, documented retention and tested deletion without affecting shared jobs or other users |
| Hosting and operations | Local HTTPS, encrypted/signed restore and monitoring verified; load/capacity and remaining worker checks pending; public deployment deferred | Repeatable TLS staging deployment, persistent storage, secret checks, backup plus restore drill, health/readiness, alerts, bounded workers and measured load checks |
| Resume Studio | Structured builder, autosave, three templates, reviewed PDF/DOCX and rendered viewer verified in browser/HTTPS containers; hosted original-LaTeX worker pending | Reviewed import, reliable save states/autosave, structured sections, a small polished template set, actual export preview, PDF and editable DOCX, revision/approval safety and hosted export verification |
| Onboarding and recommendations | Reviewed reusable identity/default resume, Home guidance, conservative resume-led ranking and job-tool reuse implemented; verification recorded in APPLICATION_PROFILE.md and PROJECT_REVIEW.md | Confirmed resume/profile extraction, reusable preferences/default resume, resume-led ranking before pagination, understandable support/gaps and complete first-session flow |
| Discovery ingestion | 111 verified boards, incremental bounded writes, shared leases/queue, measured live collection, closure/deduplication/recovery and HTTPS checks delivered locally | Incremental background collection, bounded/distributed ownership, measured latency and source failures, closure/deduplication tests, further verified India sources within access allowances |
| Connected application assistance | One-use session connection, confirmed default/PDF, owner audit and real extension/owned-form checks delivered; package transfer is an optional fallback | Secure one-time pairing, reusable confirmed details/resume, supported-site inspection/fill, no normal file transfer, visible review and final human submission |
| Saved searches and alerts | All filters/edit/reopen, explicit opt-in daily/weekly digests, daily reminders, unsubscribe, deduplication and SMTP/PostgreSQL/browser gates delivered locally; real sender activation deferred | Persist every supported filter, opted-in scheduled delivery with unsubscribe/frequency, duplicate suppression, monitoring and mail-fixture verification |
| Practice and progress | Technical/nontechnical tracks, transparent structure guidance, self-review, saved sessions, progress and conflict-safe copies verified in browser | Reviewed technical/nontechnical tracks, useful answer feedback, saved sessions, accessible practice and real progress summaries |
| Core navigation and finish | Existing calm shell and job-centred tools | Four primary destinations, relevant secondary actions, consistent save/loading/error/empty states, mobile/keyboard/reduced-motion checks and no dead-end or decorative-only features |
| Private beta feedback | Not yet run with actual participants | Privacy-respecting product events, feedback capture, defined activation/export/return metrics, staging acceptance and owner-invited user feedback; never invent participant results |

## External prerequisites

The owner has no hosting account, domain or email service yet and will set them up when given concrete steps. Prepare and verify the application/staging artifacts first. Do not buy services, create accounts accepting terms, activate paid providers, send messages to real recipients or publish candidate data without the appropriate owner action. No external keys or secrets belong in frontend code, documentation or commits.

## Scope boundaries

The registry now exceeds the source-expansion target with 111 public employer boards; it does not represent whole-market coverage or employer partnerships. Missing employer compensation remains unavailable, not estimated. Relevance is an internal estimate, not an ATS guarantee. Unsupported form controls and final employer submission remain human-controlled. Public production readiness requires evidence of the release gates, not simply passing a build or deploying a container.
