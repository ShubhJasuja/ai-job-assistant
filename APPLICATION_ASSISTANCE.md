# Reviewed application assistance

Application preparation is available to authenticated users from a job's details or its tracker entry. Select a saved original or approved tailored version, optional cover letter and user-supplied screening answers. Saving stores a private immutable snapshot, including the actual attachment bytes. Review displays the destination, candidate information, answers and exact saved resume content; PDF attachments can be previewed before approval.

## Supported methods

- **External Apply:** the default for valid HTTPS employer links. Review records a handoff, then the user completes the employer site. This never claims submission or advances the tracker to Applied.
- **Direct Apply:** an explicitly authorized partner endpoint accepts the reviewed JSON payload with an `Idempotency-Key` and returns a definitive JSON receipt: `{"status":"submitted","receipt":"partner-reference"}`.
- **Assisted Apply:** an explicitly authorized static employer form implements the contract below. An isolated browser context fills and verifies the reviewed fields, attaches the saved file, submits once and requires a visible receipt.
- **Unavailable:** closed postings, missing destinations and unsupported insecure URLs cannot submit.

No real employer submission integration is configured by default. Greenhouse, Lever and Ashby job-feed access does not itself authorize submitting applications through their private APIs.

## Authorization and configuration

`application-assistance.enabled` defaults to false. Supply `application-assistance.targets` through private deployment configuration only after obtaining employer authorization. Each target requires an id, exact source, optional source-job-id prefix, HTTPS origin, application path prefix, mode (`DIRECT_APPLY` or `ASSISTED_APPLY`) and nonempty authorization reference. Optional API bearer credentials stay on the server. Never put credentials in frontend environment variables.

Production destinations require public HTTPS on port 443. Connections validate the resolved address at connection time; private networks, redirects, encoded traversal and unapproved origins are denied. Loopback HTTP is allowed only in the test profile for owned fixtures, never in prod.

## Static browser integration contract

The initial HTML must contain `form[data-pathwise-application]`, POST to the reviewed destination and use only supported fields: `full_name`, `email`, `phone`, `cover_letter`, `resume`, `answer_<question-key>` and hidden `_csrf`. Resume file types must match the selected reviewed attachment. Unknown fields, passwords, CAPTCHA, frames and missing required answers pause for human action. Successful response HTML must contain a visible `[data-pathwise-receipt]` with an actual employer confirmation reference. JavaScript and service workers are disabled. Every network request is mediated by the server's destination policy; the browser has no shared login state.

This contract deliberately supports a small authorized surface. It does not support arbitrary ATS pages, login flows, CAPTCHA bypass or universal auto-apply.

## Persistence and uncertainty

Ownership is derived from Spring Security. A revision and canonical payload hash bind approval to the saved snapshot. Editing invalidates approval. A database transaction claims a unique attempt before networking; another request cannot claim it concurrently. Confirmed receipts update the user's existing tracker entry. Submission timeouts, missing receipts and interrupted claims become uncertain, block retries and require external confirmation. There are no automatic submission retries. State changes retain hash/attempt audit events without logging resume contents or credentials.

## Verification and deployment boundary

`ReviewedAdaptersTest` exercises actual API requests and actual Chromium filling/upload/submission against local fixtures. `ApplicationPreparationServiceTest` checks snapshot integrity, revisions, ownership, claiming and tracker outcomes. Build the frontend, then run `mvn test "-Dtest=ApplicationUiIntegrationTest" "-Dapplication.ui.integration=true"` for the complete interface → servlet → database → owned employer journey. No real employer applications are sent by these tests.

Browser assistance currently runs in the backend host with separate browser contexts, bounded concurrency and mediated networking. A separate hardened browser worker, resource quotas, operational reconciliation and partner-specific certification remain prerequisites for enabling hosted browser submissions. Keep integrations disabled until those deployment requirements and employer permissions are evidenced. This implementation is not public-release certification.
