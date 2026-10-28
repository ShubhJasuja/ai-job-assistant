# Publication freshness and disclosed compensation

Updated 2026-10-28. This extends the existing provider → Job → ingestion writer → JobResponse/JobDiscoveryResponse → discovery/job-panel flow. It does not change resume, authentication, tracking or application execution behavior.

## Audit findings

`Job.postedDate` and both response projections used LocalDate. Greenhouse `first_published`, Ashby `publishedAt` and RSS publication timestamps were reduced to dates by their connectors. Lever `createdAt` became a posting date; RSS could substitute `updated` for publication. Frontend formatting used days/Today and could not recover the discarded precision. Recent filtering used calendar dates rather than a rolling duration, and same-day ordering used ingestion time.

Lever's documented optional salaryRange/salaryDescription were ignored. Ashby already requested compensation but only used its tier summary. Jooble already retained its raw salary field. Greenhouse's board list does not guarantee pay ranges; its separate pay-transparency detail endpoint had no implementation. Cards hid null pay and used the same badge style as minor metadata. No provider-independent salary estimation is introduced.

## Timestamp contract and migration

V31 adds nullable `published_at` and `source_created_at` timestamp-with-time-zone columns and `publication_basis`. It retains existing posted dates and records. Existing Lever dates are marked CREATED and legacy RSS dates UNVERIFIED until a source refresh re-establishes their meaning. No midnight publication timestamps are fabricated from historical dates.

- Greenhouse first_published, Ashby publishedAt and RSS pubDate/Atom published preserve valid source offsets as Instant and serialize with an explicit UTC offset.
- Source creation and publication remain separate. Lever createdAt is labelled Created, never Posted, and does not qualify for publication-age filters.
- Jooble updated remains an update, never publication. Offset-free update values do not justify minute-level display. RSS updated is no longer a publication fallback.
- Date-only publication remains date-only in the browser; no missing hours are inferred. Invalid/future precise publication does not become newly published. Refresh/first-observed timestamps are never publication fallbacks.
- Known publication dates sort before unknown dates, precise times order same-day postings, and ingestion time is removed as a publication tie-breaker. Past 24 hours uses a real rolling Instant window and excludes date-only/unknown/creation-only listings. Longer windows retain approximate calendar-day inclusion for date-only sources; their original calendar can be one date ahead of UTC in a positive-offset region. This is not presented as hour precision.
- Frontend relative labels update each minute, use elapsed instants for minute/hour/day boundaries and browser-local dates for readable dates and timestamp tooltips. Unknown publication can show explicitly labelled creation or update context.

## Compensation

- Lever: currency/min/max/interval are formatted without conversion or annualisation. Missing bounds remain From/Up to; absent/invalid ranges can retain disclosed salaryDescription wording.
- Ashby: tier summaries retain employer wording about zones, equity, bonuses and estimates. Salary-only structured summary components are a fallback with their supplied currencies/intervals. Equity/bonus amounts are never silently treated as salary.
- Greenhouse: parses actual pay_input_ranges, including cents, currency and range title. The API does not specify a period in these fields, so the display explicitly says period not specified. The title is preserved rather than assuming annual base pay.
- Jooble: preserves the supplied salary wording without guessing its period. RSS has no standard structured salary field.
- A conservative fallback retains source-description sentences or directly adjacent label/value blocks containing an explicit salary/stipend/base-pay/compensation label and a monetary amount. It does not synthesize amounts, periods or currencies; employer estimate, location restrictions and OTE/commission notes remain intact. Salary-history/expectation/scam/fee statements and benefit-only allowance/bonus statements are excluded. Ambiguous or overly long multi-zone text is left for the complete description. Lever also checks its official closing description. This is important in the live Notion feed: structured compensation objects can be empty even when the official description discloses pay. Several Greenhouse employers place an annual-pay heading and amount on separate lines.
- Currency remains original. INR uses Indian digit grouping. Malformed, negative, reversed or unbounded numeric payloads do not manufacture normalized ranges. Missing pay is a quiet indicator, not zero or an estimate. Internship pay is identified separately from other pay.

## Durable Greenhouse compensation enrichment (2026-10-28)

V32 adds a persistent task queue, a shared request-limit row and `jobs.compensation_checked_at`. Inventory refresh no longer calls optional pay details. Undisclosed active Greenhouse jobs are enqueued atomically with ingestion; existing jobs are backfilled without resetting the catalog. A dedicated scheduler processes one claim per tick (default five seconds). Greenhouse detail requests have three/five-second connect/read timeouts, a two-MB body limit, fixed validated destinations, no redirects and no inline retries. Structured ranges and actual detail-description disclosures retain their source wording. Explicit Rs./rupees and LPA/lakhs-per-annum description formats are retained verbatim without inventing a currency or converting amounts.

The shared source row reserves every attempt, spaces request starts by at least two seconds across processes, and defaults to 500 attempts per database calendar day (configurable 0–5,000). Worker restarts do not reset usage, successful negative observations, leases or cooldowns. New/changed India jobs lead the queue, followed by other unchecked jobs and then rechecks; old negative India observations cannot indefinitely starve unchecked overseas jobs. Publication is only a secondary ordering hint, never fabricated from ingestion time.

Claims use `FOR UPDATE SKIP LOCKED` and a two-minute lease. Provider calls run outside transactions. Successful detail observations become eligible for rechecking after 24 hours within the shared budget, including positive values so withdrawn pay can be cleared. Fresh inventory disclosures take precedence over older detail observations; failures retry after five minutes with exponential backoff capped at six hours. A 429 applies the provider's Retry-After with a minimum one-hour source-wide pause. Invalid responses and failed requests never become an absent-pay observation or close an inventory posting. A source/description fingerprint invalidates stale work even when the employer update timestamp is absent. Expired/old claims cannot apply results. Ingestion and completion lock the job before its queue row to preserve concurrently retrieved pay and avoid inverse lock ordering.

Public/private job projections carry `compensationCheckedAt`. Greenhouse missing pay is shown as not retrieved until an actual successful observation, then not disclosed. Existing positive pay is retained through unchanged inventories; changed source content clears old detail evidence and schedules fresh work. Amounts are never estimated, converted or silently annualised. Salary disclosed and Internship pay disclosed filters run in the database before pagination. The latter means a disclosed amount, not a promise of positive pay or a minimum stipend; explicit unpaid wording is retained and never described as paid internships. Ambiguous all-zero structured provider ranges are treated as unavailable, rather than advertising a zero-salary offer.

Administrator-only `GET /api/v1/job-sources/compensation` exposes queue counts, the daily allowance/usage and next permitted request time, without candidate data or credentials. Disable the worker using `COMPENSATION_ENRICHMENT_ENABLED=false`, or set the daily allowance to zero. `GREENHOUSE_PAY_REQUESTS_PER_REFRESH` is retired. Increasing the daily ceiling requires reviewing provider allowances; this is not unlimited full-catalog detail collection. The initial backlog can take days within the default ceiling.

## Refresh cadence and coverage

Company-board defaults are now one hour for Greenhouse/Lever/Ashby, three hours for RSS and one day for Jooble. The scheduler still checks eligibility every five minutes, and sources run sequentially; this is not an exact one-hour posting-to-discovery guarantee. Existing environment overrides take precedence. Jooble's finite allowance is unchanged and no paid aggregator has been enabled.

[Verified registry](JOB_SOURCE_REGISTRY.md) records the 24 added employer boards, taking defaults from 13 to 37. A 100-company registry remains a target, not a delivered coverage claim. Boards that failed access verification were excluded. A larger registry and faster source-specific polling should follow measured latency, request allowances and source health. Inventory refresh ownership is still process-local; compensation claims/budgets are database coordinated, but multi-replica inventory scheduling remains separate operational work.

## Sources and verification

Official formats reviewed: [Greenhouse Job Board API](https://docs.greenhouse.io/job-board), [Lever Postings API](https://github.com/lever/postings-api/blob/master/README.md), [Ashby public posting API](https://developers.ashbyhq.com/docs/public-job-posting-api), [RSS specification](https://www.rssboard.org/rss-specification), [Jooble response contract](https://help.jooble.org/en/support/solutions/articles/60001448238-rest-api-documentation). Lever's public documentation does not establish createdAt as publication; no such equivalence is assumed.

The newest PROJECT_REVIEW.md entry records test results, measured catalog coverage, live refresh timing and screenshots. Browser examples use explicit fixtures; no real job application is submitted.
