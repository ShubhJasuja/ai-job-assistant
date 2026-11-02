# Pathwise feature comparison and interface audit

Current delivery status (2026-10-30): see RELEASE_EXECUTION.md and the latest PROJECT_REVIEW.md. The historical comparison below predates structured resume templates/PDF/DOCX, reusable confirmed details/default resume, connected autofill, complete saved filters and opted-in delivery, practice progress, distributed collection, the isolated PDF service and private feedback/measurement. Those journeys now have their own implementation and verification documents; the original competitor review is retained as dated context.

Reviewed 2026-10-27 against the current repository and [Astra's public guide](https://useastra.in/guide). Functional baseline: `b28250a`; the interface cleanup described below is included in this delivery. Astra's public descriptions were read in a real browser. Its authenticated/paid features, proprietary data, extension connection and content quality were not tested. This is not a claim of feature-by-feature quality equivalence or production certification.

## What is working, partial and missing

Working means the stated Pathwise behavior exists and has regression evidence. Partial means a foundation exists but the complete comparable journey does not. A backend endpoint or a static editor alone is not a completed product feature.

| Feature in Astra's public guide | Pathwise status | What remains |
| --- | --- | --- |
| Account and preferences | Working foundation | Email/password registration, profile, target roles/locations, experience and skills exist. Goal-based onboarding, social/code login and reusable application identity/default attachment are missing |
| Jobs and internships | Working foundation | Real authorized employer feeds, India filtering, pagination, date/type/seniority/remote/company/skill filters exist. Broader verified India coverage and clearer category/region browsing remain |
| Fast external Apply | Working | Card-level direct employer link and return confirmation are implemented. Opening a page never means submitted; candidate reports are distinguished from verified receipts |
| Save jobs and track applications | Working | Persistent shortlist; list/board; notes, history, follow-ups and status transitions. Pinning and a faster review/skip/Undo deck are not equivalent features yet |
| Quick Apply swipes | Missing | The reference describes swiping to save/skip, not automatic application submission. Pathwise currently offers Save and Not interested controls, without the dedicated deck/Undo journey |
| Personalized job matching | Partial | Profile-based evidence scores, explanations and database relevance ordering exist. Selecting a resume and ranking the full eligible catalog from its reviewed evidence is not implemented |
| Resume import, editing and tailoring | Working core; partial breadth | Saved originals/versions, job-description tailoring, review decisions, revision checks, relevance comparison, optional configured wording assistance and LaTeX-aware PDF exports exist. A polished structured template builder and DOCX export are missing |
| Resume readability / ATS check | Partial foundation | Text extraction and job relevance analysis exist. A dedicated, evidence-based document-readability audit is missing. Existing relevance estimates must not be renamed an ATS pass score |
| Cover letters | Working drafts; partial assistance | Private editing, saving and export exist. Rich role/evidence-led writing guidance and a continuous job-to-letter flow need improvement and further verification |
| Browser autofill | Partial | Real hosted Greenhouse/Lever field adapters, exact attachment handling, inspection and approved fill exist. Package download/import is cumbersome; one-time secure pairing and reusable profile/resume are still missing. No universal site support or automatic final submission |
| Tracker analytics | Partial | Actual activity, counts, status events and follow-ups exist. Dedicated dated trends, conversion analysis and weekly goals remain |
| Saved searches and alerts | Partial | Saved searches and in-app reminders exist. Saving/restoring every advanced filter still needs completion; the current saved-search payload covers only the main search fields. Reliable email/push delivery, scheduling, opt-in controls and delivery monitoring also remain |
| Interview preparation | Partial | Guided questions, answer editing, optional STAR hints, timer and saved practice history exist. The small prompt set is not equivalent to deep role/company tracks or evaluated mock interviews |
| Company discovery and map | Missing as product pages | Company filtering is available; company profiles, open-role summaries and location map are not a completed journey |
| Tech/non-tech learning tracks; company/campus preparation | Missing | Requires reviewed content, provenance, learning progress and role-specific question banks |
| DSA, SQL, aptitude, timed mocks and flashcards | Missing | Requires real content, answer validation, sessions and progress. Executable code additionally requires a properly isolated runner |
| Study planner and revision | Missing as a learning feature | Application follow-up reminders do not constitute a preparation planner or spaced revision system |
| Recruiter directory and outreach | Missing | Private recruiter notes exist, but not a licensed/verified contact directory or integrated outreach drafting workflow. Messages must remain reviewed and user-directed |
| Public portfolio / professional-work analysis | Missing | A profile link field is not a portfolio builder. Publishing, consent, preview, unpublish and retention controls are required |
| General career assistant/chat | Missing | Specialized analysis/tailoring endpoints are not a conversational product with reliable job context and saved sessions |
| Employer/candidate marketplace | Missing | A separate major initiative: recruiter verification, consented discovery, requests, messaging, assessments and employer workflow |
| Payments, subscriptions and credits | Missing | A separate business decision, not necessary to make the core candidate workflow usable |

Sources for the reference feature categories: [discovery](https://useastra.in/guide#find), [applications](https://useastra.in/guide#apply), [resumes](https://useastra.in/guide#resume), [preparation](https://useastra.in/guide#prepare), [outreach](https://useastra.in/guide#reach), [assistance](https://useastra.in/guide#ai). The guide explicitly describes human submission on the employer website. Public marketing claims, salary values, job counts, guarantees and private implementation details were not independently verified or copied.

## Why the existing interface felt complicated

1. The application repeated route navigation in both the sidebar and the top bar, with two visible brands and a broad Workspace menu.
2. Source synchronization diagnostics appeared before the actual page heading and search controls.
3. Nine advanced controls were exposed immediately, competing with the main search. Location was buried alongside technical filters.
4. Large dark page-title panels consumed space across routine editor and research pages, obscuring each screen's useful content.
5. Saved searches, cover letters, settings and interview preparation appeared as an undifferentiated list rather than related tasks.
6. Selected criteria became hard to understand when the advanced panel was hidden.
7. The former job drawer sent users into separate resume and preparation routes. The 2026-10-28 job workspace now keeps role details, actual resume editing/tailoring and role-scoped practice together. Its optional tools do not block direct Apply. The separate resume library remains available; structured templates and connected autofill are still outstanding.

## Interface direction and current cleanup

Keep Pathwise's identity. Use a quiet light work area, one clear page title, restrained blue actions, readable text, consistent cards and deliberate spacing. Expressive animation belongs primarily on the marketing Home; ordinary work must remain calm and responsive.

- Desktop: a single grouped sidebar for Jobs, Resume, Prepare and Account. The top bar keeps account access rather than repeating every route. Existing hashes and private-route sign-in behavior remain compatible.
- Mobile: compact brand/account controls, an explicit Menu for all destinations and existing accessible bottom navigation. Labels and touch targets remain readable; no desktop-only route is made unreachable.
- Discovery: role/keyword and location are always visible. Internships, Entry level and Past week are real backend filter shortcuts. Company, skills and technical options open only on demand. Selected refinements remain visible when the panel closes and can be reset without clearing the main location input.
- Routine pages: light, compact title areas replace oversized dark blocks. Keep white document surfaces, actual resume fonts in PDFs and all saved content.
- Source details remain accessible below results. Remove the repeated motivational banner/tip so jobs and actions carry the page.

## Delivery priorities after this cleanup

1. Reusable confirmed application details and a default attachment; secure connected autofill with no normal file exchange.
2. Resume-led recommendations and stronger India/company discovery, with ranking before pagination and honest provenance.
3. Shorter job-to-resume-to-application transitions and a structured resume/template editing experience.
4. Deeper role/company preparation, evaluated practice, learning progress and real application analytics.
5. Portfolio, outreach and other platform modules only after the core journeys are coherent.

Do not add empty screens merely to match a feature list. Each new destination must offer a complete useful action, persistence, loading/error/empty states and keyboard/mobile verification. Preserve private data, approval safeguards and original resume evidence. Avoid invented testimonials, employer partnerships, salaries, success rates, universal form support or hiring guarantees.

Verification and delivery results for this cleanup are recorded in the newest PROJECT_REVIEW.md entry. The previous baseline passed 245 backend tests and 38 browser tests with one optional live-provider skip; those numbers are historical evidence, not a fresh test run for this review.
