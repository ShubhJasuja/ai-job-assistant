# Job synchronization and coverage

All configured connectors publish into the same database-backed discovery feed. Filters include keyword, company, location, skills, work arrangement, employment type, posting age, supplied experience level, source and supported application method. A feed is not a guarantee that an employer offers an authorized submission integration.

Employment filtering recognizes explicit provider formats such as `FULL_TIME`, `Full Time Employee`, `Full-time` and `FullTime`, plus the corresponding part-time variants and the explicit `Intern` label. Explicit internship/contract labels in a role title are accepted; descriptions and candidate profiles do not supply employment type. The provider's stored label is preserved for display.

## Configured public feeds

The current defaults contain 111 verified employer boards: 77 Greenhouse, 18 Lever and 16 Ashby. See [the evidence registry](JOB_SOURCE_REGISTRY.md) and `job-sources.registry.json`. Existing private environment overrides replace defaults; this workspace was extended with the verified additions. Salary enrichment uses a separate durable queue with a shared daily allowance; see [compensation contracts](JOB_METADATA.md).

- Greenhouse: existing verified boards retained, including Razorpay, plus Tide and Groww.
- Lever: Meesho, CRED and Paytm public posting sites, verified before configuration.
- Ashby: Notion and Sarvam AI public per-board posting APIs, including actual India listings.
- RSS: optional explicitly configured feeds; none supplied by default.

Configuration uses `GREENHOUSE_BOARDS`, `LEVER_SITES`, `ASHBY_BOARDS` and `RSS_FEEDS`. Board entries follow the existing `identifier=Display name` convention. Never guess identifiers. PhonePe's previously considered Greenhouse board returned 404 and was excluded.

The scheduler polls every five minutes after the initial delay. Successful sources use their configured cadence (default one hour; RSS three hours), while failed sources become eligible again after fifteen minutes. `job-sources.source-intervals-ms` supports individual cadence overrides. A running refresh rejects overlap. Health persists in `job_source_syncs`, including attempts, last success and consecutive failures. Public `/api/v1/public/job-sources` exposes redacted status; the discovery source panel distinguishes failures, disabled connectors and last successful synchronization. Restricted operational details remain admin-only.

The administrative UI creates a durable background refresh with POST `/api/v1/job-sources/refresh/start`, then reads `/refresh/status`. Closing/reloading the page does not cancel collection. Manual and automatic requests share one active request; clicking during an automatic run joins that run instead of forcing a second complete pass. Expired worker ownership can be reclaimed after a crash. The legacy synchronous `/refresh` endpoint remains compatible for administrative clients; ordinary discovery is separately paged and never waits for refresh completion.

V40 provides shared per-provider leases, a durable request and a short catalog-write mutex. Two provider workers run concurrently. Greenhouse, Lever and Ashby publish each completed board as it becomes available; inventory commits in batches of at most 200 with a 30-second transaction bound. A two-minute lease renews every 30 seconds; expired/replaced workers cannot persist, reconcile or publish completion. Canonical URL deduplication is serialized only for the bounded batch, without holding a database connection during HTTP. Source health is published transactionally with completion and reads current persisted status across replicas. Run replicas with consistent UTC time configuration. The notification scheduler remains independent.

## Accuracy and reconciliation

Publication dates are used only when supplied by the provider. Last observed/checked timestamps are separate; a recent refresh does not make an old posting new. Missing salary and experience are not inferred. Descriptions are decoded to plain text before display.

Requests have bounded size/time, gzip handling, transient retry backoff and Retry-After deferral. A complete successful source refresh closes absent origins. Greenhouse, Lever and Ashby can reconcile successful boards independently when another board fails; incomplete RSS snapshots retain unseen postings. A persistence failure retains earlier committed batches and prevents unsafe closure. Malformed oversized rows are counted as skipped and prevent a complete-source claim. V41 preserves legitimate multi-location lists up to 4,000 characters instead of truncating them; the existing trigram index remains available. Source outages remain visible. There is no age-only deletion of potentially valid vacancies.

Unchanged skill sets retain their stored rows during observation updates. SQL logging is off by default in development as well as production; opt into local diagnostics with `HIBERNATE_SHOW_SQL`, `HIBERNATE_FORMAT_SQL` and `HIBERNATE_SQL_LOG_LEVEL` when needed. Do not leave verbose SQL logging enabled for routine catalog synchronization.

`job_origins` retains source provenance. Exact known ATS posting URLs with stable IDs deduplicate across mirrors; generic application URLs and similar titles are deliberately not merged. Employer feeds take precedence over RSS summaries. An RSS mirror cannot reopen a posting closed by its authoritative employer feed. Records remain stored when inactive.

## Access boundaries

Ashby's [public posting API](https://developers.ashbyhq.com/docs/public-job-posting-api) operates per known board; it is not a whole-market search API. LinkedIn's [documented job-posting API](https://learn.microsoft.com/en-us/linkedin/talent/job-postings/api/sync-job-postings) is partner-oriented publishing infrastructure, not unrestricted candidate job-search access. Internshala has no authorized feed supplied to this project. Both remain secondary browsing links, not claimed native coverage.

[Adzuna terms](https://developer.adzuna.com/docs/terms_of_service) require checking the commercial license/permission and attribution requirements. No Adzuna connector or key has been enabled. Broad Indian job-market coverage remains dependent on permitted/licensed sources; current verified boards offer narrower coverage.

## Operations still required

Configure source-specific SLOs, provider terms review and operational ownership before public release. Durable distributed ownership, failure visibility and recoverable background requests are implemented; their final verification is recorded in PROJECT_REVIEW.md. Recheck feed access and coverage over time. Multiple replicas must share the same database and request-limit store. An unavailable worker/database cannot fetch jobs; public hosting remains deferred by the owner.

## India expansion and Jooble setup — 2026-10-26

The verified board configuration now includes Tide and Groww (Greenhouse), Paytm (Lever), and Sarvam AI (Ashby), retaining all previous boards. Verification starts at the employer career pages: [Tide](https://www.tide.co/careers/), [Groww](https://groww.in/careers), [Paytm](https://paytm.com/careers/), [Sarvam](https://www.sarvam.ai/careers). These are public company posting feeds, not employer partnerships or complete ATS-wide coverage. Counts change and closed posts remain stored/inactive.

Jooble India is implemented but **disabled until explicitly configured**. Its official [India API request form](https://in.jooble.org/api/about) asks for your name, position, email, website and phone. Request an India-specific key: a US key does not unlock India. Review the provider agreement and your actual account allowance. The current [REST documentation](https://help.jooble.org/en/support/solutions/articles/60001448238-rest-api-documentation) describes **500 total lifetime free requests per key, not a monthly allowance**. There is no claim of unlimited free synchronization.

Put the following in the backend's private `.env`, then restart the backend. Never put the key in a `VITE_` variable or paste it into chat:

```dotenv
JOOBLE_API_KEY=your-india-regional-key
JOOBLE_TERMS_ACCEPTED=true
JOOBLE_REQUEST_BUDGET=100
JOOBLE_ENABLED=true
JOOBLE_REQUESTS_PER_REFRESH=4
JOOBLE_PAGES_PER_QUERY=2
JOOBLE_QUERIES=internship,fresher,accountant,sales
JOOBLE_REFRESH_INTERVAL_MS=86400000
JOOBLE_STALE_DAYS=14
```

`100` is an example conservative local ceiling, not a provider quota. Set it to an amount you authorize within your actual remaining allowance. Every attempted HTTP request, including retries, reserves one persistent unit before sending. The counter is cumulative for the key fingerprint, survives restarts and is not reset by raising the ceiling. Account usage from other clients is unknown: reconcile your provider dashboard before changing the allowance. Four requests per daily refresh would exhaust 100 after about 25 successful refreshes; retries can shorten this. Manual admin refreshes also consume the allowance. Use a longer cadence or disable the connector when evaluating. Rotating configured queries share the bounded request cap; this does not retrieve every India job or every query page on each refresh. A 429 persists its Retry-After cooldown; invalid keys do not retry. No real Jooble request was made during implementation because no India key/allowance was supplied.

The connector posts JSON to `https://in.jooble.org/api/{key}` server-side. Health responses and errors omit the key, URL and response body. Jooble's `updated` is stored as a source-update timestamp, never a publication date. Its `snippet` is explicitly marked as incomplete; users open the original listing for full requirements. Unknown publication dates are excluded from posting-age windows and follow dated results in date order. Keep the source label Jooble; the provider's unverified `source` string does not authorize LinkedIn/Internshala attribution.

Bounded Jooble queries are not authoritative inventory snapshots. Unseen results remain active until their last observation exceeds the configured 14-day window; expiry occurs on the next due/manual synchronization, including disabled or failed checks. This is quarantine of unverified search snapshots, not proof the employer closed the role, and never deletes resumes/applications. Complete company boards retain their existing exact inventory reconciliation.

India normalization now uses supplied country fields where available, India city/state names, and explicit foreign-country exclusions (for example Hyderabad, Pakistan). Unknown locations stay unknown. Internship/seniority filters use explicit title/provider evidence, not candidate experience or invented years. Search uses database filters and stable ordering before pagination. Relevance ranks keyword title/company matches plus bounded saved profile skills/role terms for the current user. It is distinct from the displayed deterministic fit estimate and is not an ATS/hiring prediction.

Exact known ATS URLs deduplicate cross-source mirrors while retaining origins. Similar titles or a Jooble redirect alone do not prove two listings are identical; these are deliberately not aggressively merged. Public health shows per-source status, last success, sanitized failure type, disabled configuration and local Jooble budget usage.

## Providers requiring approval

- **LinkedIn:** [official API access rules](https://learn.microsoft.com/en-us/linkedin/shared/authentication/getting-access) distinguish open sign-in/share permissions from approved partner products. A standard developer account does not provide the job database. Supply an approved recruiting/search-feed agreement, scopes and redistribution rights before a connector can be enabled.
- **Internshala:** no documented public job redistribution API or approved partner feed was supplied. [Terms](https://internshala.com/terms) do not establish permission for Pathwise to ingest/redistribute listings. Obtain written feed/API and display/storage permission from Internshala; no scraper or private API is implemented.
- **Adzuna:** an API exists, but [commercial terms](https://developer.adzuna.com/docs/terms_of_service) limit evaluation and require a licence for ongoing commercial product use after the trial, with attribution requirements. Supply an approved India-data entitlement, app ID/key, allowed limits and commercial/display terms first. India coverage has not been live-tested without credentials; no operational Adzuna connector is claimed.

No paid access was purchased, no credentials generated, and no application submitted to any real employer.

## Precise publication and pay — 2026-10-28

See JOB_METADATA.md for the end-to-end audit, V31 fields, source contracts, disclosure parsing, cache limits and date-window behavior. Greenhouse/Ashby/RSS publication retains source precision; Lever creation and Jooble updates are not publication. Disclosed compensation can come from structured official fields or conservative exact description wording, including adjacent salary-heading/value lines. OTE/location qualifications are preserved. No currency conversion or estimated replacement values are used.

Optional Greenhouse detail enrichment defaults to GREENHOUSE_PAY_REQUESTS_PER_REFRESH=12, is clamped to 0–20, and starts no requests after 20 seconds. It caches known and absent disclosures for 24 hours and respects source updates/429 cooldowns. This is partial enrichment, not a thousands-of-jobs detail crawl. Source refresh defaults are unchanged. If provider limits and measured latency permit, existing GREENHOUSE_REFRESH_INTERVAL_MS, LEVER_REFRESH_INTERVAL_MS and ASHBY_REFRESH_INTERVAL_MS overrides can use 3600000 for hourly refresh. Do not apply that cadence to Jooble's finite allowance.
