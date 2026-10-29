# Reviewed application assistance

Application preparation is available to authenticated users from a job's details or its tracker entry. Select a saved original or approved tailored version, optional cover letter and user-supplied screening answers. Saving stores a private immutable snapshot, including the actual attachment bytes. Review displays the destination, candidate information, answers and exact saved resume content; PDF attachments can be previewed before approval.

## Supported methods

- **Fast employer handoff:** job cards and job details expose a direct HTTPS employer link. Opening it requires no preparation wizard or package transfer and never changes application status. On returning, a dismissible prompt lets the candidate explicitly report submitting. Reports use the authenticated account, retain later tracking stages and confirmed receipts, and are labeled `USER_REPORTED` without an employer receipt. Active or uncertain executions must be resolved first. Existing materials remain available, but a reported/submitted/closed application cannot authorize another preparation or reuse an old approval.

- **Browser autofill in your own tab:** the optional Chrome/Edge extension fills supported hosted Greenhouse/Lever forms after you review and authorize the exact local plan. Export an owned, current application package from Pathwise, import it into the extension and inspect the actual page. This path needs no server browser worker or model key. It never submits or claims a verified receipt. See [installation and supported controls](extension/README.md).

- **External Apply:** the default for valid HTTPS employer links. Review records a handoff, then the user completes the employer site. This never claims submission or advances the tracker to Applied.
- **Direct Apply:** an explicitly authorized partner endpoint accepts the reviewed JSON payload with an `Idempotency-Key` and returns a definitive JSON receipt: `{"status":"submitted","receipt":"partner-reference"}`.
- **Assisted Apply:** an explicitly authorized static employer form implements the contract below. A queued, isolated browser worker fills real fields and returns a private review report without submitting. A separate exact approval permits one submission, followed by receipt verification.
- **Unavailable:** closed postings, missing destinations and unsupported insecure URLs cannot submit.

No real employer submission integration is configured by default. Greenhouse, Lever and Ashby job-feed access does not itself authorize submitting applications through their private APIs.

## Authorization and configuration

`application-assistance.enabled` defaults to false. Supply `application-assistance.targets` through private deployment configuration only after obtaining employer authorization. Each target requires an id, exact source, optional source-job-id prefix, HTTPS origin, application path prefix, mode (`DIRECT_APPLY` or `ASSISTED_APPLY`) and nonempty authorization reference. Optional API bearer credentials stay on the server. Never put credentials in frontend environment variables.

Production destinations require public HTTPS on port 443. Connections validate the resolved address at connection time; private networks, redirects, encoded traversal and unapproved origins are denied. Loopback HTTP is allowed only in the test profile for owned fixtures, never in prod.

## Static browser integration contract

The initial HTML must contain exactly one `form[data-pathwise-application]`. Deterministic names/labels map name, email, phone, location, profile links, education, experience, skills, cover letter and resume. Screening fields use `answer_<question-key>` and explicit user answers. Text, textarea, single-select, radio, checkbox and checkbox-group controls are supported. A single checkbox requires `true`/`false`; a group requires a JSON array of exact option values. Hidden `_csrf` is allowed. Required fields and native validity are inspected. Unknown fields, passwords, CAPTCHA, frames and missing answers pause for human action.

Static multi-page forms can use one `a[data-pathwise-next]` GET link per step, at most five steps within the authorized destination policy. The final form must accept the reviewed candidate material and answers and POST to the exact reviewed destination. Its sole submit control must unambiguously say Submit, Send application or Apply; submit-level method/action/encoding/target/validation overrides require manual completion. Stateful POST wizards and JavaScript/login flows are unsupported. Resume file types must match the exact selected attachment.

JavaScript and service workers are disabled. Every network request is mediated by the destination policy; the browser has no shared login state. Filling permits GET only and never clicks Submit. Submission reopens/refills the form, verifies its observed schema, permits at most one final POST and requires a unique visible `[data-pathwise-receipt]` also present in the successful POST response. Merely clicking a button or seeing an old receipt is insufficient.

This contract deliberately supports a small authorized surface. It does not support arbitrary ATS pages, login flows, CAPTCHA bypass or universal auto-apply.

## Persistence and uncertainty

Ownership is derived from Spring Security. A revision and canonical payload hash bind approval to the saved snapshot and exact attachment. Browser review binds the actual field report, which expires after ten minutes. Submission approval expires after five minutes and is consumed once when queued. Editing invalidates approval. A database transaction claims a unique attempt before networking; another request cannot claim it concurrently. Confirmed receipts update the user's existing tracker entry. Submission timeouts, missing receipts and interrupted claimed tasks become uncertain, block retries and require external confirmation. There are no automatic submission retries. State changes retain hash/attempt audit events without logging resume contents or credentials.

Users may cancel a queued operation or filling, but cannot cancel a submission already claimed by a worker. Eligible inactive drafts can be permanently discarded through an ownership/revision/hash checked action; original resumes and tracker entries are preserved. Confirmed/uncertain evidence cannot be discarded this way. Apply deployment-specific retention and account deletion policies to private application snapshots and backups.

Manual continuation supplies the actual field report and exact saved attachment. The server browser is closed: its filled state does not transfer to the user's browser. Users must re-enter values and upload the file on the employer site. This action leaves submission unconfirmed.

## Verification and deployment boundary

`ReviewedAdaptersTest` exercises actual API requests and actual Chromium filling/upload/submission against local fixtures. `ApplicationPreparationServiceTest` checks snapshot integrity, revisions, ownership, claiming and tracker outcomes. Build the frontend, then run `mvn test "-Dtest=ApplicationUiIntegrationTest" "-Dapplication.ui.integration=true"` for the complete interface → servlet → database → owned employer journey. No real employer applications are sent by these tests.

Production API processes enqueue work with execution disabled. The opt-in non-web execution role launches bounded child processes with fresh browser contexts, restricted inherited environment and deadline cleanup. The dedicated container runs non-root with Chromium sandboxing, resource quotas, a read-only filesystem and pinned seccomp policy. See [deployment instructions](deployment/APPLICATION_WORKER.md) for build, host sandbox checks, egress and recovery requirements. Development can execute locally; hosted execution must use the isolated role. Keep integrations disabled until destination permission, runtime sandbox/egress checks and partner-specific certification are evidenced. No real employer is enabled by this implementation, and it is not public-release certification.

The default browser workflow is now the session connection documented in CONNECTED_AUTOFILL.md. Confirm Profile/default resume once, connect the extension tab and review/fill each supported employer form. No application preparation or file transfer is required for that default flow. Legacy saved-preparation packages and server execution retain their separate safeguards. A browser fill report never proves submission or changes Applied automatically.
