# Discovery and workflow simplification — 2026-10-26

Preserve the current design, motion, authentication, private data and all uncommitted work. No commits, resets or applied migration edits.

## Audit and order

1. ResumeStudio only exposes tailored deletion in Export; original deletion is absent from the library. ResumeService relies on FK failure and the legacy Resume.versions mapping cascades deletes. Application preparations keep immutable JSON snapshots but do not populate their existing resume_id reference. Add library actions, recoverable tailored deletion and explicit original dependency protection; retain application snapshots and LaTeX sources.
2. Workspace defaults to six Kanban columns and renders editing details alongside the list. Default to a searchable compact list with a focused accessible drawer; retain optional persisted server-validated board transitions.
3. InterviewPractice opens the question bank and four STAR fields immediately. Replace the initial surface with a guided start, optional job context, category/question choice, one answer editor, optional STAR hints, focused timed practice and the existing private library. Preserve legacy STAR JSON and plain-text answers.
4. Greenhouse, Lever and Ashby return live jobs; RSS is optional/unconfigured. Existing health, scheduling, deduplication and reconciliation are reusable. Investigate Jooble India and provider permissions, implement a default-off credentialed connector with bounded quota-aware synchronization; do not treat finite search pages as a complete provider inventory. Expand only verified public company boards.
5. Focused security/persistence/query tests, complete backend and frontend gates, real desktop/mobile browser journeys and honest credential/performance limits.

## External boundaries

Jooble India requires its own regional key; official documentation describes a finite free lifetime request quota. Do not spend that quota without explicit configuration. Ashby is already implemented per verified board. LinkedIn/Internshala require approved access; standard developer registration is not full job-database access. Adzuna requires India coverage and commercial licensing review before enabling. Sources and setup instructions will be recorded in JOB_SOURCES.md.

## Implementation completed

- Resume library rows now have named, keyboard-focusable trash buttons. Original deletion confirms intent and rejects references to workspace versions (including trash), preparation attachments, cover letters, interview records and legacy resume children. Existing application snapshots stay byte-for-byte intact. V27 backfills the existing attachment foreign key and adds recoverable version deletion. Undo/Recently deleted restores content, original snapshots, approval state and LaTeX with an advanced revision. No purge or automatic expiry is introduced; referenced originals intentionally remain protected.
- Applications opens in List view on every visit. Search, stage filtering, active/follow-up counts and next actions lead into an accessible focus-trapped details drawer. Notes, contact/tags, status events, source, resume attachment and actual receipt state are secondary details. Optional narrow Board columns retain explicit server-validated transitions. No unsupported drag submission or employer confirmation is simulated.
- Interview Prep starts with one CTA, optional job/topic context, categorized single-question selection, one answer editor, optional STAR hints, focused practice and an optional elapsed timer. Legacy STAR JSON/plain text remains unchanged until the user explicitly saves an edit; saved role context is retained. Saving, revisiting and deleting use existing private workspace APIs. No audio recording or AI evaluation is claimed.
- Verified new boards: Tide/Groww (Greenhouse), Paytm (Lever), Sarvam (Ashby). Existing boards and source provenance are retained. V28 stores durable provider budgets and country/snippet metadata. Jooble India remains default-off behind regional credentials, terms and a finite authorized request allowance. Rotating bounded search, pagination, retries, persistent cooldown and stale snapshot quarantine differ deliberately from complete employer-board reconciliation.
- Country normalization avoids Hyderabad/Pakistan ambiguity and recognizes additional India cities/states. Explicit role seniority is separate from unknown experience. Fixed a live mapping bug: Greenhouse company boilerplate mentioning internships no longer makes unrelated senior roles internships. Only title/provider employment metadata supplies those labels. Lever/RSS description fallbacks were removed for the same reason.
- Date/relevance ordering executes in the database before pagination. Private profile terms stay scoped to the authenticated user. Relevance order is not the fit score or an ATS score. Jooble updates are not publication dates; snippets and original-listing links are labeled honestly.

## Verification evidence

Focused deletion tests cover unused originals, retained version/LaTeX/application snapshots, legacy cascade protection, cross-user denial, already-deleted records and restoration. PostgreSQL container tests apply all migrations through V28 and exercise native restoration, persistent quota enforcement, country filtering and private profile ranking before pagination. Browser checks cover library trash/Undo/source export, default list/drawer/board persistence and a full guided interview session with legacy answers.

See `target/workflow-final-backend.log`, `target/workflow-final-browser.log`, `target/workflow-final-build.log`, `target/workflow-final-lint.log`, `target/expanded-source-final.json` and `target/expanded-india-counts.json` for the final run results. Final totals are recorded in PROJECT_REVIEW.md once these gates finish.

## Remaining boundaries

Jooble has not been live-tested without an authorized India key; the official free limit is currently 500 lifetime requests, not monthly. LinkedIn/Internshala redistribution permission and Adzuna India/commercial entitlement remain external requirements; see JOB_SOURCES.md. Company-board coverage is a useful but incomplete subset of India vacancies. Exact ATS URLs deduplicate known mirrors; redirect-only/similar-title matches are not aggressively merged. Provider refresh still takes minutes and needs an asynchronous/distributed operations design before public-scale release. Existing motion frame-cadence and broader release-assurance gaps remain; this change is not a public-release certification.
