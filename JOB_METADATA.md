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

## Bounded Greenhouse enrichment

The board refresh obtains its inventory as before. Optional detail enrichment rotates across its listings, uses a default 12-request ceiling (configuration 0–20), starts no requests after 20 seconds and uses bounded connect/read timeouts of 3/5 seconds. It has no immediate retries, accepts no redirects, bounds responses to 2 MB, and limits the in-process cache to 8,192 entries. Positive and absent-pay responses cache for 24 hours; failures back off five minutes without claiming pay was absent. HTTP 429 stops further detail requests and respects Retry-After with at least an hour of cooldown. Pay failures do not invalidate a successfully fetched inventory or close jobs. Existing saved pay is retained when a refresh has not rechecked that posting's optional detail.

This intentionally does not retrieve pay for thousands of postings in one refresh. A missing Greenhouse value says Pay/Stipend not retrieved, rather than claiming the employer never disclosed pay. Cache entries are invalidated when the employer update timestamp changes; fresh description wording takes precedence over cached pay. An unqueried changed posting cannot retain an old detail range, and removed description pay is cleared. Coverage statistics measure captured source disclosures, not the actual proportion of all employers disclosing compensation. Cache/cooldown/cursor are process-local; persisted pay survives restarts, but cache and rotation restart. Distributed/source-wide detail request budgets would be needed before multi-replica deployment.

## Refresh cadence

Existing defaults remain six hours for Greenhouse/Lever/Ashby, three hours for RSS, one day for Jooble, with a five-minute scheduler poll. A precise timestamp cannot make a listing arrive before a source refresh. After measuring feed latency and provider allowances, a one-hour cadence for public company boards is a reasonable operational next step, using the existing per-source environment overrides. It is not enabled automatically in this change. Jooble's finite configured allowance and daily cadence are not increased.

## Sources and verification

Official formats reviewed: [Greenhouse Job Board API](https://docs.greenhouse.io/job-board), [Lever Postings API](https://github.com/lever/postings-api/blob/master/README.md), [Ashby public posting API](https://developers.ashbyhq.com/docs/public-job-posting-api), [RSS specification](https://www.rssboard.org/rss-specification), [Jooble response contract](https://help.jooble.org/en/support/solutions/articles/60001448238-rest-api-documentation). Lever's public documentation does not establish createdAt as publication; no such equivalence is assumed.

The newest PROJECT_REVIEW.md entry records test results, measured catalog coverage, live refresh timing and screenshots. Browser examples use explicit fixtures; no real job application is submitted.
