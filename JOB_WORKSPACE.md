# Job workspace and outcome tracking

Updated 2026-10-28. The supplied reference screenshots inform hierarchy and simplicity, rather than copying artwork, personal information, employer logos or proprietary content.

## Candidate flow

1. Open a job. Read actual employer requirements, available salary/experience/type/workplace metadata and skills. Missing metadata is labelled as unavailable, never estimated for presentation.
2. Apply directly on the employer website, or optionally open Resume or Practice in the same panel. Opening an employer link never marks a role submitted.
3. Resume uses the real private original library, preloads the selected description and saves actual tailored versions. Switching tools preserves editor state. Draft review and revision-checked approval still protect export. The live paper is labelled a content preview; it does not claim to reproduce an uploaded PDF. Actual LaTeX/PDF rendering and original template preservation retain their existing implementation.
4. Practice offers actual questions and saves private answers against this job. It does not claim to evaluate speech, record audio or generate verified interview feedback.
5. Record the real application outcome when it happens. The default tracker shows Saved, Applied, Interviewing, Offer and closed outcomes. Internal preparation phases are not mandatory candidate steps. Active execution and uncertain outcomes remain visible and protected.

The panel keeps Apply accessible in its footer, supports narrow screens and keyboard focus, and protects unsaved resume/practice edits on closing or navigation. Signing in from a tool returns to that job without creating a tracker entry. Candidate-reported outcomes remain distinct from verified employer receipts.

## Existing materials

Existing private preparation records and automation audit data remain accessible through Applications → selected record → Saved materials and automation history → View saved application materials. This is a secondary archive entry rather than the normal Apply journey. Exact snapshot approvals, expiring consent, URL validation, worker restrictions and duplicate/uncertain submission guards are retained.

## Tracking contract

`PATCH /api/v1/applications/{id}/tracking-status` accepts a supported `status` and explicit `confirmed: true`. Ownership comes from the authenticated account. The service takes the existing per-account lock, then the owned draft lock, before changing an outcome. It can record Interview or Offer directly from a saved record without generating fictitious Applied events. Notes and genuine receipts survive; unused preparation approval is invalidated while its snapshot remains. Closed records cannot reopen, submitted records cannot revert to Saved, and active or uncertain execution cannot be overridden. This endpoint never authorizes or performs an employer submission.

## Deliberate limits

- Structured section editing, resume template selection and DOCX export still require a separate complete implementation. The content preview is not a substitute for those features.
- Browser autofill still uses the existing package extension; secure file-free pairing and a reusable confirmed application identity/default attachment remain outstanding. No universal automation claim is made.
- Job-source breadth, fully persisted advanced saved searches, evaluated interview practice and operational release criteria remain documented in FEATURE_COMPARISON.md and PRODUCTION_READINESS.md.

See the newest PROJECT_REVIEW.md entry for verification results and observed limitations.
