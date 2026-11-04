# Resume tailoring mechanism correction — 2026-11-04

## Confirmed causes

- Both paths ended in `ResumeRevision.apply`. Its original gate required every source concept to remain and every replacement word to come from the original/cited vocabulary. It could accept synonyms and ordering, but rejected many concise, natural explanations of the same work.
- The AI prompt repeated that vocabulary restriction and supplied the local engine's own suggestions as an anchor. The configured provider's response was then passed through the same lexical gate. This explains why a successful provider call could resemble local output. The application calls Groq's configured model, not an xAI/Grok endpoint.
- Local mode is a deterministic editor and ranker. It has no language model or general semantic reasoning. It can safely improve supported phrasing, terminology and presentation, but cannot independently deliver the same contextual writing as an LLM.
- Relevance-v3 compared word coverage/aliases, literal terminology and bullet prominence. It rewarded permutation, could reject natural new prose as unsupported qualifications, and did not assess whether related requirement evidence was explained together.
- Diff matching partly depended on position and exact concept sets. A moved, substantially rewritten statement could be paired with the statement originally at its destination.
- Live synthetic tracing additionally exposed nonbreaking hyphens being treated differently from ordinary hyphens, and a partial-plan early return that skipped repair whenever even one proposed edit passed. These rejected useful edits for punctuation or incomplete citations while retaining less useful ones.

## Implemented correction

AI generation receives the complete resume, job description and editable IDs. Its new prompt requests precise statements about the action, object, method and evidenced purpose/result. Local suggestions no longer anchor it. A separate provider request assesses each proposed edit for factual support and substantive usefulness against the original resume. Only approved edits receive internal semantic provenance; provider-supplied provenance is ignored during JSON parsing. Deterministic clarity edits can supplement untouched lines after useful AI edits pass review; they never overwrite those edits. If the provider/evidence review fails or no reviewed rewrite survives document checks, a local-only result is not saved as successful AI output.

The shared editor accepts that provenance while retaining deterministic structure, citation/block, named technology/identifier, number, negation and assistance/scope safeguards. Quantified noun phrases and qualifiers must remain intact: "20 clients" cannot become "up to 20 concurrent clients" even if a model approves it. Tool-name capitalization and ordinary API/API plural wording do not change candidate facts. Equivalent typographic hyphens are understood during validation; generated nonbreaking hyphens are normalized for compiler compatibility. The server restores the known original prefix and self-citation; other references remain validated. Obvious action-verb/connector-only substitutions are filtered before model review. A partial plan gets one repair pass with specific validation feedback, retaining already approved edits. Initial generation/review failures do not save a draft or fall back to local output. If only the optional repair pass hits provider quota, already reviewed edits may be saved with a prominent **Partial AI draft** warning; unreviewed suggestions are discarded. Each provider request has a 20-second read timeout, with at most two generation and two evidence-review calls. The two-pass approach uses additional provider requests and remains subject to the configured account's allowance. A model-based evidence check reduces risk; it cannot prove the truth of a candidate's claims. Human review remains mandatory.

Local mode gains structural removal of recognized project narration and redundant phrases, rather than only verb substitutions. Clear capitalized PDF continuations following unfinished prepositions are eligible, while headings and contacts remain protected. Already precise or unsupported content can remain unchanged. An unchanged final result returns an actionable response and does not save a duplicate draft. Contribution-level checks inspect assistance statements rather than confusing product capabilities with personal assistance. Explicitly evidenced safe concurrent access permits the corresponding thread-safe wording; an inferred sweeper/worker thread remains blocked.

Relevance-v4 uses the same formula for both versions: required coverage 30%, preferred coverage 15% (45% required when there are no preferred terms), requirement context within statements 35%, exact terminology 15% and binary concept similarity 5%. Only original-evidenced concepts contribute to coverage/context. Reordering and repetition alone earn no additional points. Natural grammar does not automatically count as a new qualification; newly introduced recognized skills are flagged. Concurrency noun/adjective forms and short plurals such as API/APIs and key/keys no longer create false gaps. This is a disclosed lexical relevance estimate, not an employer ATS score, semantic fact verifier or hiring prediction. Clearer writing can legitimately have the same score.

Diffs reserve exact matches first, then match remaining statements within their original blocks using concept overlap and metric associations. Candidate work is bounded for dense blocks. Matching remains a heuristic for arbitrary manual edits; users should inspect the complete document when changing structure.

Original snapshots, unreviewed version creation, revision checks, manual approval, retained PDF downloads, structured design export and original LaTeX template compilation remain in their existing workflows. No provider replacement, dependency, schema migration or application automation change is part of this task.

## Verification

- Final all-enabled Java 21 backend package: **427 passed**, zero failures/errors/skips, including actual PostgreSQL, owned application UI and LaTeX compilation (`tailoring-mechanism-final-release.log`).
- Focused generation, grounding, comparison, quota and real LaTeX checks: **57 passed** (`tailoring-mechanism-quota-focused.log`).
- New actual browser journeys: **3 passed**, including a real configured-provider call, original snapshot preservation, approval, rendered PDF/text verification, reload persistence and unchanged-result handling (`tailoring-mechanism-live-verified.log`).
- Existing Resume Studio/builder/PDF regression: **13 passed / 1 optional live-provider skip**, then the ownership/revision case passed separately after changing its fixture to make an actual supported edit (`tailoring-mechanism-browser-regression.log`, `tailoring-mechanism-ownership-regression.log`). The original case had deliberately replaced the source with the non-resume text "Updated original" and assumed an unchanged draft would be generated; its authorization and stale-write assertions remain intact.
- Working frontend and isolated staged frontend: production/type build and lint passed. The staged browser tests also pass TypeScript checking. The isolated build excludes unrelated pending interface changes (`tailoring-mechanism-scoped-final-*.log`).
- The actual saved PDF was visually inspected. Its page text equals the approved version, and the representative export occupies one page. Evidence: ignored `target/contextual-tailoring/{local,ai}.json` and `{local,ai}.png`.

Synthetic resumes were used for external-provider tests; no private candidate resume or real employer application was sent. Temporary browser-test accounts were deleted through the account API, returning the live database to its original 908 resumes.

The representative backend PDF scored **52 → 54 locally** and **52 → 55 with AI**. The AI run retained four independently reviewed rewrites, including:

```text
Original: I wrote code with ConcurrentHashMap so multiple clients can read and write keys safely.
Tailored: Implemented thread-safe key-value storage using ConcurrentHashMap to allow concurrent read/write by multiple clients.
```

The 20-client fact was retained, and Docker/Kubernetes remained missing evidence. This is a concrete fixture result, not an ATS-score promise or a claim to have tested the owner's unseen PDF. Earlier live runs exposed unsafe capacity wording, Unicode/citation rejection and provider rate limits; they were retained in ignored logs and prompted the guards and explicit partial-result handling above. Browser assertions allow different valid technical explanations rather than requiring one exact sentence construction.


## November 5 follow-up

See CONTACT_AUTOFILL_UPDATE.md and the newest PROJECT_REVIEW.md entry. Generation now supplies the complete numbered source only once and explicitly prioritizes evidence synthesis within a project/employer block. Provider Retry-After prevents repeated requests during a cooldown; it does not increase account limits. Failed attempts clear the active result while retaining saved history. Possible PDF continuation text is protected during evidence reordering.

The final real-provider synthetic PDF run retained two independently reviewed contextual edits plus deterministic cleanup and measured 52 to 58. For example, existing endpoint/authentication/order evidence was combined with its documented Java and Spring Boot REST implementation. Local refinement measured 52 to 54. The original, 20-client fact, missing Docker/Kubernetes qualifications and rendered saved export were retained. These fixture results do not guarantee any ATS score or verify the owner's still-unselected PDF. Full gates and corrected intermediate failures are recorded in the review.
