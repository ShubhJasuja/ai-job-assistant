# Application automation implementation

## Initial scoped audit — 2026-10-26

The integrated path is ApplicationPreparationService → ApplicationAdapterRegistry → authorized API/static-form adapters. ApplicationAutomationService and phase5 PlaywrightSessionManager are legacy fail-closed scaffolds, not the active submission path. They must not be made into unrestricted URL automation.

Chromium launch, isolated contexts, exact-origin/path/DNS-checked networking, saved attachment bytes, payload hashes, transactional submission claims, receipt checks and tracker updates already work against owned fixtures. Existing submission opens/fills/clicks in one synchronous HTTP call. Checkbox/radio and multi-page handling are absent. There is no independently reviewable filled-form result or expiry on approval. Hosted worker isolation is documented as missing. No real employer submission adapter is configured.

Implementation order: (1) real fill-only browser report and safe manual continuation, with owned-form tests proving zero final submissions; (2) exact, expiring, single-use approval and reuse of the same browser preparation for submission; (3) durable queued execution in bounded child processes, cancellation/recovery, integration UI and regression evidence. Keep live employer integrations disabled without authorization. No real applications are sent during tests.

The supported browser surface remains an explicitly authorized static form contract. Unsupported JavaScript/login/CAPTCHA workflows must pause honestly. Manual continuation cannot transfer a hidden server browser's state into the user's browser; provide the actual field report and exact attachment, and explain re-entry is required. No interactive remote desktop is claimed.

## Stage 1 verified

Fill-only execution now uses durable V29 queue tasks and a short-lived child JVM. The worker has a separate browser context, bounded request/response sizes and wall-clock deadline, validates the exact saved attachment hash, and mediates all networking. Final POSTs and submit controls are unavailable during filling. Real input/select/checkbox/radio/file elements are inspected; exact user answers are required. Static multi-page contracts may use a single `a[data-pathwise-next]` GET link, at most five pages; the final form must accept all reviewed material and POST to the reviewed destination. JavaScript/login/CAPTCHA/unsupported controls pause for manual work.

The application UI now exposes Job → Details → Documents → Fill → Review → Submit stages, optional verified details, actual field reports, explicit fill consent, cancellation and manual continuation. Reports are private; the closed worker does not transfer state to the user's browser. Users re-enter reviewed values and attach the exact downloadable file on the employer site. This never marks an application submitted.

Verification: 17 focused service/browser tests passed; the complete Stage 1 UI → servlet → database → child worker → owned form/PDF/manual continuation test passed. Build/lint passed. Screenshots are under `target/application-stage1/` and `target/application-ui/stage1-*`. A Windows stdout-encoding failure found during integration was fixed with a framed UTF-8 worker protocol. Stage 2 approval expiry and queued submission are the next batch; integrations remain default-off.

## Stage 2 verified

V30 adds five-minute approval expiry, consumed-at and observed-form binding. Approval requires the current payload, exact saved attachment and (for browser workflows) a ready form report inspected within ten minutes. Submission consumes that approval once and enqueues a durable task. Claims revalidate expiry, job availability, destination, capability and payload integrity before any networking. API submission runs in the task executor; browser submission runs in the same isolated child process/field engine used for Stage 1. The old inline browser adapter was removed.

The browser refills the actual form and compares its schema with the reviewed one, rechecks validity and sends at most one final POST. Confirmation requires both the actual final POST response and one visible matching employer receipt. A stale receipt present on the original page cannot confirm a new submission. Explicit validation rejection is distinct from uncertain responses. Interrupted claimed submissions become uncertain and cannot be edited or automatically retried. Only confirmed receipts update the existing tracker entry.

Verification: 15 service tests and six adapter tests passed; ten real form-engine tests and all three complete UI/API/browser/manual journeys passed. Build/lint passed. Exact PDF multipart bytes, schema drift, one-shot requests, missing receipts, approval expiry, interrupted tasks and duplicate claims are covered. The earlier CI runner lacked the PDF compiler image; its workflow now builds the image before running PDF-dependent UI tests. Full regression and deployment hardening follow this milestone.
