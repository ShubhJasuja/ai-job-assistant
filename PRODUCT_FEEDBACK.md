# Private feedback and optional measurement

Settings offers private feedback independently of usage consent. Candidates can save at most 20 messages (2,000 characters each), view their own messages and delete them. Free-form text is displayed as text, never interpreted as HTML. Avoid including credentials, contact information or resume content. This is not an urgent support or employer-contact channel.

Usage measurement starts off. Enabling it records only the account's UTC day and a fixed event type; it does not record document text, job descriptions, job IDs, URLs, IP/device fingerprints or third-party analytics identifiers. Turning it off deletes that account's events in the same serialized transaction as consent. It leaves separately submitted feedback intact. There is no retrospective backfill of actions taken before consent.

## Definitions

The authenticated administrator endpoints `/api/v1/product-insights/metrics` and `/review` are private and non-cacheable. Ordinary users cannot access them. Review returns the latest 50 messages without email/name enrichment. Metrics contain counts, not candidate identities:

- `optedInAccounts`: accounts currently allowing measurement.
- `visitedAccounts`: distinct opted-in accounts with an observed authenticated portal visit during retained history. Repeat visits on the same UTC day deduplicate.
- `confirmedProfileAccounts`: distinct accounts that confirmed reusable application details with a current default resume while opted in. This is the defined activation action, not a hiring outcome.
- `exportedAccounts`: distinct accounts for which the server successfully generated a PDF/DOCX after ownership, revision and review checks. Preview generation counts. This does **not** prove that the user saved, read, sent or submitted the document.
- `returnedOnLaterUtcDay`: accounts with observed visits on at least two different retained UTC days. This is an observed return count, not a cohort retention percentage.
- `feedbackMessages`: currently retained messages; independent of usage consent.

Visits can be blocked by the client or lost during outages. Optional recording failures preserve the user's operation and produce only a generic operational warning. Measurements are incomplete by design and must not be promoted as all-user conversion figures. Browser-reported application outcomes remain separate from verified employer receipts.

## Retention and privacy

An hourly-start/daily maintenance job removes usage older than 90 days and feedback older than 180 days. Account export includes preferences, events and feedback. Reauthenticated deletion removes them without changing another account or shared jobs; database cascades provide a second ownership boundary. Existing encrypted-backup retention and deletion-ledger rules still apply to restored data. V42 is additive; older migrations are untouched.

## Beta acceptance

Local verification uses owned synthetic accounts, not claimed participant results. Before an owner-invited beta: confirm hosting/privacy contact, test the actual host's isolated compiler, activate and verify a sender, complete operating ownership/runbooks, and invite people explicitly. Ask participants to discover a role, import/review a resume, generate/inspect an export, open the employer site and report feedback. Do not automatically submit applications or present synthetic checks as user feedback.

Public hosting and participant invitations remain owner-deferred. This implementation supplies the collection/measurement controls; it does not claim a completed external beta.
