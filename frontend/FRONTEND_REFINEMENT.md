# Pathwise frontend refinement — 2026-11-03

This update follows the latest neutral, compact SaaS brief. It supersedes the preceding navy-banner/plus-disclosure treatment, and preserves earlier functional fixes. No backend, schema, authentication, scoring, consent or submission business rules are in scope. Existing uncommitted work is preserved; no commit, push or deployment is part of this update.

## Initial audit and priorities

Reviewed App routing/hash/auth gates, lazy pages, services and controlled editors; specialized ResumeStudio/Builder/PDF, tracker, job tools, interview, cover letters, searches, Profile, Settings, account recovery and browser connection pages; and the shared/legacy style layers. The baseline browser sweep captured ten routes at 1440/768/375 px: 30 views with no page errors or horizontal overflow. That passing geometry did not address visual/interaction quality. The first discovery card started at 511 px desktop, 507 px tablet and 640 px phone.

| Priority | Finding | Source | Decision |
| --- | --- | --- | --- |
| High | Repeated dark banners and large top chrome displace primary content | studio-theme.css shared headings; product.css | Compact transparent/light headings; 56 px app bar; one aligned title/action row |
| High | Generic plus/minus graphics imply creation for unrelated actions | shared summary pseudo-element | Directional chevrons for disclosure; actual download/delete/feedback/filter icons; keep genuine Add controls |
| High | Settings hides simple consent/preferences and nests unrelated setup | ProductFeedback, NotificationPreferences, Workspace Settings | Inline explicit usage switch and visible email settings; separate autofill/setup; preserve all consent, encryption and deletion steps |
| High | Shortlist renders full discovery controls even when no roles are saved | App Saved jobs branch | Use the existing unfiltered private saved-count read to distinguish true empty from filtered empty; do not hide controls for populated-but-filtered results |
| Medium | Search spans multiple rows and cards repeat source/check/skill badges | App discovery controls/cards | Consolidate Filters/count, compact sort, simplify badges; provenance/check information stays in role details; stale warnings remain visible |
| Medium | Tracker summary dominates phone layouts; List/Board look unrelated | ApplicationTracker and shared CSS | Inline real counts, no controls for truly empty trackers, clear segmented views and compact mobile rows |
| Medium | Signed-in Home starts with marketing rather than useful activity | Landing/HomePersonalization | Real owned activity first; preserve visitor hero, product story and routes |
| Medium | Studio diagnostics/algorithm prose and file controls crowd documents | ResumeStudio | Keep an immediately visible honest score caveat; full analysis/notes in the existing breakdown; retain actual PDFs, review, revision and exports; styled accessible import |
| Medium | Interview setup duplicates separate panels and empty statistics | InterviewPractice | Focus/track in the actual question card; show saved progress when present; preserve questions, timers, revision conflicts and history |
| Medium | Legacy specificity carries dark button text into light headers | product.css job-header button rule | Remove the obsolete rule at its source, rather than adding another cosmetic override |

## Direction and skill use

Used installed UI/UX Pro Max. The first broad career-workspace query suggested glass styling and orange CTAs, which do not fit this brief; the narrower B2B SaaS dashboard/flat query returned Minimalism & Swiss Style, appropriate for the working product. Applied restrained hierarchy, density, native semantics, visible focus and contrast guidance. Kept the bundled Sora/Inter fonts, Obsidian sidebar/visitor marketing identity and #4263EB actions. Workspace: #F8FAFC background, white surfaces, #14213D text, neutral gray context, consistent 8–12 px shapes. No new library, web fonts, fake data or wholesale rebuild.

## Disclosure and plus decisions

Download exposes the existing passphrase/confirmation flow with a download icon; deletion has a separate destructive section and unchanged password/exact-phrase checks. Feedback is a clearly labeled message action with its composer. Optional usage is a native input with switch semantics and all collection/retention text visible. Email choices are inline Off/Daily/Weekly native radios with original availability/verification restrictions. Advanced search filters and optional diagnostics remain disclosures with directional indicators. Browser setup, role detail provenance, PDF text and original template source remain available. Genuine additions (new document/section/manual job) retain Add semantics. No approval is granted by any visual control.

## Preservation and verification

The extra saved-count request is display-only and uses the existing owner-scoped API; it does not mutate saved jobs or change filtering/ranking. API clients, saved formats, ownership, unsaved-work guards, provider configuration and actual document rendering are unchanged. Existing uncommitted backend tailoring fixes belong to preceding work and were not edited for this brief.

## Page outcomes

| Area | Result |
| --- | --- |
| Visitor Home | Existing cinematic headline, career-path storytelling and product demonstrations retained; navigation height and decorative lighting restrained |
| Authenticated Home | Real activity, next action, saved roles and application counts precede the marketing story |
| Discovery / role details | Short header, compact search, visible quick filters, explicit Filters/count and two-way sort; clearer role/action hierarchy; original source and pay information remain in details |
| Shortlist | True empty state has one Discover action; populated/filtered states retain search/filter/sort, without irrelevant catalog diagnostics or catalog administration |
| Applications | Real summary counts become an inline row; List/Board form one segmented control; useful empty state and shorter phone rows; notes, history, outcome safeguards and details drawer retained |
| Resume Studio / builder | Quiet heading and progress, accessible document import, distinct library/editor/document surfaces, restrained relevance explanation with full breakdown available; real review and PDF/DOCX/LaTeX paths preserved |
| Interview preparation | Track choices appear beside the actual setup/question, shorter progress labels, statistics only when meaningful; saved practice/history and deliberate conflict recovery retained |
| Cover letters | Document library, writing surface and concise contextual help have distinct roles; nested help card removed |
| Profile | Short title/support, neutral default-resume/evidence panel, existing explicit contact/skill confirmation preserved |
| Saved searches | Semantic Filters disclosure, real delete icon, visible delivery preferences and native Off/Daily/Weekly choices; existing verification/availability restrictions preserved |
| Settings | Flatter account sections; honest capability summary optional; browser assistance is a peer panel; consent switch directly visible; security and destructive actions clearly separated |
| Shared menus/forms/dialogs | Consistent SVG family, visible keyboard focus, quieter directional disclosures and native radio/switch behavior; existing routing, focus traps, auth and dirty guards retained |

## Files affected by this refinement

- Shared visuals: `src/studio-theme.css`, `src/product.css`, `src/BrandIcon.tsx`, `src/Disclosure.tsx`, `src/ProductHeader.tsx`.
- Primary routes: `src/App.tsx`, `src/Landing.tsx`, `src/Workspace.tsx`, `src/ApplicationTracker.tsx`, `src/InterviewPractice.tsx`, `src/ResumeStudio.tsx`, `src/SavedSearches.tsx`.
- Account/preferences: `src/AccountAccess.tsx`, `src/AccountDataControls.tsx`, `src/ProductFeedback.tsx`, `src/NotificationPreferences.tsx`.
- Browser regression coverage: new `e2e/frontend-refinement.spec.ts`; updated semantic/content expectations in `e2e/discovery-controls.ts`, `e2e/disclosure-controls.spec.ts`, `e2e/redesign.spec.ts`, `e2e/job-discovery.spec.ts`, `e2e/notification-preferences.spec.ts`, `e2e/product-feedback.spec.ts` and the existing Profile-related cases using the concise Application details heading.
- Documentation: this report and the latest entry in `../PROJECT_REVIEW.md`.

The working tree contains additional preceding frontend/backend changes. This inventory identifies the refinement scope rather than attributing all outstanding changes to this brief. No dependency was added.

## Browser evidence

Before/after views use the same owned synthetic account and real local APIs. The final checked sweep covers ten routes at 1440, 768 and 375 px: zero document overflow, JavaScript page errors, internal choice overflow or flagged direct-text contrast findings against computed solid backgrounds. Additional visitor Home/job-details views pass at 1440 and 375 px. New workflow tests include a 320 px phone and 844 × 390 landscape viewport.

| Discovery first-card top | Before | After | Space recovered |
| --- | --- | --- | --- |
| 1440 px desktop | 511 px | 366 px | 146 px |
| 768 px tablet | 507 px | 364 px | 144 px |
| 375 px phone | 640 px | 533 px | 107 px |

Measurements describe this fixture and viewport, not a guarantee for every account, filter or localized text. Final screenshots were inspected for Home, discovery, Profile, Settings, Applications, Studio, interview preparation, cover letters and searches. Evidence remains in ignored `target/studio-review/refinement-after/checked-*.png`, `visitor-*.png`, `job-details-*.png`, `target/refinement-contrast.json` and refinement logs. No candidate content or credentials are published.

The [Linear product overview](https://linear.app/features) and [Notion view/filter/sort guidance](https://www.notion.com/help/views-filters-and-sorts) were consulted for restrained hierarchy and contextual controls. No authenticated competitor workspace or proprietary design was copied.

## Remaining limits

- Browser checks use automated Chromium on this Windows host. Real iOS Safari/Android, manual screen-reader review and a complete accessibility audit remain outside this evidence. Computed contrast checks exclude gradients/pseudo-elements and do not constitute WCAG certification.
- Existing live job-feed/count assumptions and optional external-provider calls are separate from deterministic UI verification. Salary availability and source freshness remain honest upstream limitations.
- No public-production or 60 fps certification is implied. The final broad-run hero measurement reported 49.9 ms median, 50.1 ms p95 and zero measured layout shift, versus 16.7 ms median for the blank control on this host. Its prior frame-rate target remains unmet.
- Older style layers still exist; this update reuses their components and removes the conflicting dark job-header rule. Further broad CSS consolidation should be a separate behavior-preserving task.
- Hosting, sender configuration, paid services, production AI configuration and real employer submissions are not changed.

## Verification results

- Production build and application TypeScript: passed (`npm run build --prefix frontend`). The application still runs from the rebuilt local production preview.
- Lint: passed (`npm run lint --prefix frontend`). Diff whitespace check: passed.
- Broad production-build browser gate: **80 passed, one opt-in live-provider skip** in 5.7 minutes. Browser-test TypeScript compilation also passed. Coverage includes session recovery/ownership, search/filter/save/apply handoff, empty/error/retry states, dirty guards, account password/export/delete, real local tailoring and unchanged-result handling, persisted review, actual PDF/DOCX/LaTeX exports, interview history/conflict recovery, settings/privacy, responsive controls, focus/keyboard and reduced-motion/landing choreography.
- Two pre-existing external-data assumptions were excluded: “expanded authorized India feeds” and “real public and personalized compensation pagination.” Their source-availability/count requirements are outside this frontend brief; they were not weakened or represented as passing.
- Earlier focused workflows passed nine cases; the two new shortlist/privacy cases also passed independently and within the broad gate.
- The initial broad iteration failed because the cached shared test helper still expected the removed verbose Filters name and the old empty tracker expected a List control. Updated those semantic expectations while preserving workflow/persistence assertions, then repeated the complete selected gate successfully.
- Visual review of lower Settings exposed a stretched switch from a legacy label rule. Scoped the row layout, fixed its 40 × 24 px geometry, and made the decorative track transparent to pointer events so the actual native input remains directly operable. A dedicated regression checks label alignment at phone/landscape/tablet sizes. After that final CSS change, **three affected settings/notification/feedback browser cases passed** in 11.2 seconds; build/type check and lint passed again. The first focused iteration exposed the decorative track intercepting direct input clicks, corrected before the successful repeat; no forced clicks or weakened consent assertions were used.
- No backend tests were rerun for this frontend-only brief. The preceding backend verification is separate historical evidence, not a new result of this update.

Owned visual-review credentials/private file and timed-out private refinement/feedback fixtures were removed through the account API. Final checks confirmed zero temporary audit-admin grants, backend UP and frontend HTTP 200. No reset, applied migration edit, real employer action, live provider call, commit, push or deployment was performed.
