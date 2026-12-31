# Resume tailoring and application autofill — 2026-11-03

Scope: improve the existing PDF/backend-role tailoring and the actual application-assistance workflow. The approved visual identity is unchanged. No database migration, authentication change, new dependency, employer permission or production deployment is introduced.

## Root causes

1. Local editing handled a small set of phrases and literal bullet ranking. Equivalent job terminology such as SpringBoot/Spring Boot, Postgres/PostgreSQL and REST/RESTful was not aligned to the description.
2. AI's conservative vocabulary guard rejected equivalent multiword spellings as new evidence. The provider received no concrete supported edit candidates and an empty plan was accepted immediately.
3. PDF physical line wrapping and bullets without spaces could leave relevant statements outside the editable units. Ambiguous headings/contacts must remain protected.
4. Relevance-v2 normalized synonyms before comparison, so useful job-language alignment could never improve that component. General description/benefit prose also diluted the requirement list.
5. A moved and rewritten bullet could be compared with an unrelated line at its destination. Restoring that line's wording could restore the wrong evidence.
6. Connected autofill already fetched and inspected automatically, but the job's instructions were hidden. The extension repeated approval controls and used multiline editors even for names/phone numbers, making a straightforward task look much longer.

## Tailoring changes

- Shared equivalent-term normalization makes supported terminology changes pass the same facts guard used for local and AI editing. Replacements occur only when the original contains the equivalent term; a JD cannot supply missing experience.
- Local mode aligns those terms to the description, improves supported responsibility phrases, and ranks existing bullets using normalized requirement concepts. Unrelated statements are not rewritten merely to create activity.
- The legacy job-selected local endpoint now delegates to the same editor, removing its separate rank-only implementation.
- Obvious lower-case wrapped PDF continuations inherit editability from their preceding statement. No-space bullet markers are recognized. Continuations stay in place; ambiguous capitalized lines, contacts, headings and unsupported source formatting are preserved.
- AI receives the complete evidence, editable line IDs, role concepts and deterministic supported suggestions. If an initial plan produces no accepted changes despite supported opportunities, or its wording is rejected, one bounded correction pass is available. Both attempts use the same facts validation; there is no silent local substitution, model score, or unconditional second request. The UI timeout covers the two bounded provider reads.
- Original concepts, assistance/seniority scope, line IDs, ownership, saved revision checks and template checks remain. Numeric expressions preserve order and occurrence counts, including signs/currencies; negation preserves repeated occurrences. Swapped/duplicated metrics and lost repeated negation are rejected. Lexical validation is a conservative heuristic, not a proof of semantic equivalence or every numerical relationship; the candidate must review every change.
- Moved/reworded evidence is identified within its original editable block using a precomputed evidence map. Restore uses that statement's original wording, preserving its new position, instead of inserting an unrelated bullet.
- The Studio exposes actual changed-line counts and requirements not evidenced in the original. Missing qualifications are not inserted. Already aligned or unrelated evidence may correctly remain unchanged; no score increase is manufactured.

### Relevance-v3

The score remains an internal job-relevance estimate. It is not an employer ATS score, a hiring prediction, or a promise of an interview.

| Component | Weight |
| --- | --- |
| Required concept coverage | 45% |
| Explicitly preferred coverage | 15% (combined with required if no preferred terms) |
| Evidence prominence | 20% |
| Exact job terminology | 15% |
| Binary concept similarity | 5% |

The same formula and original evidence vocabulary apply to both versions. Equivalent spellings count as the same evidence, while exact job wording is measured separately. Repetition has no additional value. Explicit requirement sections take priority over company introductions; benefit sections and common filler are excluded. Unsupported additions make comparison unavailable. Zero and negative deltas remain visible. Old saved versions are compared using the named current algorithm; their original snapshots and content are not rewritten.

## The actual application workflow

### Set up once

1. In **Profile**, confirm your application details and choose a default resume.
2. Download and install the extension in Chrome/Edge; pin it. The current distribution uses **Load unpacked**. The in-app browser cannot install it.

### For a supported job

1. Choose **Apply on employer site**. On the hosted Greenhouse or Lever page, click the Pathwise toolbar extension.
2. On the first job of a session, choose **Connect Pathwise**, review the signed-in account/default resume in the opened portal tab and authorize **Connect this session**. Leave the connection tab open. Subsequent jobs in that session load the saved details and inspect the form automatically when invoked from the toolbar.
3. Review the proposed values and resume. Choose **Approve and fill N selected fields**. This button is the explicit, per-form authorization; a redundant separate fill-consent checkbox is removed. No write occurs just by connecting, inspecting, selecting fields or opening a job.
4. Check the employer page, answer remaining questions and submit there. On returning to Pathwise, explicitly confirm that you submitted if you want an Applied tracking entry.

The extension now shows this three-stage path, the real ready/manual field counts, compact appropriate input controls and the single explicit fill action. Job details show the workflow directly; Settings has the one-time instructions. A recording and screenshots are produced by the owned connected-extension regression.

### Boundaries that remain

- Only supported hosted Greenhouse/Lever pages are filled. Custom-domain embeds, unsupported controls, sign-in/MFA/CAPTCHA and ambiguous/unknown answers remain manual. Employer rules still apply.
- The extension uses the **confirmed default resume** shown in the connection. It does not silently replace it with an arbitrary tailored draft. Review the selected attachment before filling; a different tailored PDF can be attached manually on the employer page. Legacy reviewed-package selection remains an optional fallback.
- Fill approval remains exact and single-use; current details/destination/expiry are rechecked. Existing values are protected. Account tokens and cookies stay in the portal. No persistent permissions or candidate storage are added.
- Filling does not submit, create a receipt, or mark Applied. Server-side partner submission remains a separate default-off, explicitly authorized integration. This change does not claim universal auto-submission.
- A Chrome/Edge store listing and real employer integration certification require owner/provider actions. No such publication or permission was claimed.

## Verification

Only synthetic candidate data and owned employer forms were used for provider and fill verification; no real employer application was submitted.

| Gate | Result |
| --- | --- |
| Focused editing/integrity/legacy tests | 28 passed |
| Final Java 21 backend suite, with PostgreSQL, owned application UI and real LaTeX integration enabled | 401 passed; zero failures, errors or skips |
| Production frontend build / TypeScript / lint / diff check | Passed |
| Fresh selected production-build browser suite | 81 passed; two opt-in provider tests skipped in that broad run |
| Unpacked extension, including real connected portal/API | 12 passed; zero skips, cancellations or fixture submissions |
| Distributed extension ZIP | Confirmed current compact controls, explicit per-form approval and no legacy fill-consent checkbox |

The broad browser selection excludes two pre-existing live-source/count assumptions (“expanded authorized India feeds” and “real public and personalized compensation pagination”). They were not weakened or represented as passing. The real configured provider was exercised separately, rather than enabled across the broad suite.

The representative backend-developer PDF contains Java/JUnit work and existing REST, SpringBoot and Postgres evidence; Docker/Kubernetes are deliberately absent. Both local and live AI runs produced **67 → 74 (+7 percentage points)**, actual persisted edits, an unchanged saved original, reviewed PDF download and reload persistence. For example:

```text
Before: Built REST APIs using SpringBoot and Postgres for 20 clients.
After:  Developed RESTful APIs using Spring Boot and PostgreSQL for 20 clients.
```

Relevant existing evidence also moves ahead of unrelated frontend work. The number of clients remains 20; Docker/Kubernetes remain gaps. This is a synthetic benchmark, not a claim to have tested the owner's unseen PDF or to increase every resume's score. Already aligned evidence can correctly yield no score gain.

Evidence: ignored `tailoring-release-*.log`, `tailoring-autofill-browser-final.log`, `tailoring-autofill-extension-release.log`; `target/backend-pdf-{local,ai}-evidence.json` and review screenshots; `target/extension-tests/connected-autofill.webm`, `connected-extension-review.png`, `connected-extension-result.png`, `connected-employer-filled.png`. The recording shows a working owned test form, not a live employer submission.

The first new PDF fixture needed ES2020-compatible escaping and an exact comparison with the saved API original, because HTML textareas normalize Windows PDF line endings. The export case now waits for completed approval rather than clicking the workflow while it is busy. An old broad-case expectation was updated from Built to the supported Developed wording; all original-snapshot and approval assertions remain. An extension repeat under simultaneous backend/browser memory pressure timed out; the serial repeat passed all 12. These intermediate failures were retained in ignored logs and do not count as passing gates.

New PDF/connection fixtures are removed through the account API, including the exact timed-out owned connection account. Existing application data and V1–V42 are preserved. The existing development compiler setting is retained; production/provider defaults are unchanged. No new provider/key, dependency, public deployment, real employer action, commit or push is part of this update. This is scoped functional verification, not public-release, universal-site or formal semantic/ATS certification.

## Changed files

- Tailoring: `ResumeTerminology.java`, `ResumeRevision.java`, `ResumeEvidenceOrder.java`, `ResumeAiRanker.java`, `ResumeDraftService.java`, `ResumeReview.java`, `LocalResumeTailor.java` under `src/main/java/com/jobassistant/service/`.
- Workflow feedback: `frontend/src/ResumeStudio.tsx`, `ResumeChanges.tsx`, `services/workspace.ts`, `JobWorkspace.tsx`, `BrowserAssistance.tsx`.
- Visible browser fill: `extension/review.html`, `review.js`, `review.css`, `test/autofill.test.mjs`. The shipping manifest, form-writing engine, permissions and session transport are unchanged.
- Regression coverage: `ResumeTailoringQualityTest.java`, `ResumeAiRankerTest.java`, `LocalResumeTailorTest.java`, `frontend/e2e/backend-resume-quality.spec.ts`, `pdf-fixture.ts`, and the existing PDF-import case in `resume-studio.spec.ts` now reusing that helper. `accuracy.spec.ts` expects the new job-aligned wording while retaining original-snapshot and approval checks.
- Usage/handover: `RESUME_STUDIO.md`, `CONNECTED_AUTOFILL.md`, `extension/README.md`, this report and the latest `PROJECT_REVIEW.md` entry.

Other outstanding worktree changes predate this task and are preserved. No visual-theme or unrelated feature redesign is included.
