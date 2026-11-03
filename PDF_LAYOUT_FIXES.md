# Resume PDF fidelity and pagination — 2026-11-04

## Root causes and scope

PDF imports previously extracted text and discarded the uploaded document. Both Profile and Resume Studio saved that text as a TEXT original. Connected autofill then typeset a fresh PDF with a different font, page size, wrapping and spacing. A one-page uploaded resume could become two pages. The same plain-text renderer produced tailored exports and used full body-line spacing for blank lines, increasing spillover.

The original LaTeX path already retains supplied `.tex` source and compiles that source. A PDF-only import does not contain enough information to reconstruct its original LaTeX source or reliably preserve that template after arbitrary wording edits. This update fixes file retention and generated-PDF pagination; it does not change tailoring prompts, providers, matching or scoring.

## Completed behavior

- Profile and Resume Studio use the authenticated multipart import endpoint, which validates and saves both the extracted text and exact uploaded PDF in one transaction.
- Unchanged original downloads and connected-autofill attachments use those exact bytes, preserving fonts, links, layout, dimensions and page count. File integrity and the extracted-content hash are checked. Existing ownership, revision, default-resume confirmation and fill approval remain mandatory.
- Saved text edits are never combined with an obsolete original attachment. A changed content hash selects regenerated output. Structured designs use their selected renderer; LaTeX uses its existing compiler.
- Reviewed original-version snapshots can still use their retained source when its text matches, even after the original is edited. Tailored versions with changed text are regenerated; an unchanged version may reuse the exact source.
- Plain-text generated PDFs first use normal typesetting with compact paragraph spacing. If the result would occupy two pages, two bounded layouts try a one-page fit. The minimum body font is 9.5 pt and minimum margin is 36 pt. Every word is retained and extracted output is verified. Content that cannot fit readably remains multipage. Explicit structured templates keep their chosen body sizing; LaTeX geometry and fonts are not adjusted to force a fit.
- Resume Studio shows whether an original PDF is retained and its actual page count, and offers Download original PDF. Its existing saved-PDF preview displays the actual exported document and page count.

## Storage, privacy and compatibility

V43 adds nullable source metadata and a separate `resume_original_pdfs` table. Binary data is not loaded by resume-library queries or serialized in resume API responses. Reads are owner-scoped, integrity failures are explicit, private account exports include retained sources, and resume/account deletion cascades to source bytes. Applied migrations are untouched.

Imports remain limited to text-based, unencrypted PDFs up to 1 MB/20 pages. Existing compiler PDF safety validation is reused to reject scripts, automatic/unsafe actions and embedded attachments before retention. No external storage service or new dependency is added. Backup/restore includes the new table through the normal database dump and foreign-key cascade.

Existing text-only imports cannot recover their discarded bytes. Reimport the original PDF once, then select and confirm it as the default in Profile. Existing resumes, versions, approvals and application snapshots are preserved. For template-preserving tailored output, import the complete original `.tex` source and use the validated LaTeX PDF export. Employer attachments remain PDFs.

The legacy preparation wizard and isolated application worker are unchanged. The file-retention attachment path belongs to connected Browser Autofill. Final submission remains a human action.

## Affected areas

- Backend: ResumeController/Service/Response, OriginalResumePdf, ResumePdfSource, Resume entity metadata, ResumeDocumentController, ResumeExportController, BrowserAutofillService, ResumeDocumentRenderer, shared PDF validation and AccountDataService.
- Schema: V43 only.
- Frontend: shared PDF-import client, Profile and Resume Studio import/metadata/download controls.
- Tests: retained-source integration, bounded typography and blank-page regression, actual PostgreSQL storage/export/cascade, browser PDF/Profile journeys and exact extension attachment bytes.

## Verification

- All-enabled backend package: 409 tests passed, zero failures/errors/skips, including actual PostgreSQL persistence, isolated LaTeX compilation and owned application fixtures (`pdf-retention-backend-final.log`).
- Frontend production/type build and lint passed. The PDF-only staged frontend also builds independently of unrelated pending interface changes (`pdf-layout-index-build.log`).
- Isolated PDF-only staged backend: 18 focused renderer/retention/library tests passed, zero failures/errors/skips (`pdf-layout-index-backend.log`). The isolated staged frontend also passes lint (`pdf-layout-index-lint.log`).
- New PDF/Profile browser journeys: two passed, then both passed again in the final check (`pdf-layout-browser-final.log`). Existing Studio/builder/Profile regression: 14 passed, one optional live-provider test skipped; the remaining admin-dependent case passed separately after supplying a temporary fixture admin (`pdf-layout-admin-regression.log`). The temporary admin role was revoked and its account deleted.
- Actual unpacked connected extension: one focused test passed and passed again in the final check, verifying inspection writes nothing, explicit fill approval, exact uploaded attachment bytes and zero submissions/tracker changes (`pdf-layout-extension-final-focused.log`). The wider extension replay run was resource-bound and is not claimed as a complete passing suite. Shipping extension scripts and permissions are unchanged.
- Rendered original, compact generated and real LaTeX PDFs were visually inspected. The dense 60-bullet generated fixture fits one page, retains every word and respects the 9.5 pt minimum. Actual browser preview reports Page 1 of 1. Evidence is under ignored `target/resume-pdf-retention/` and `target/extension-tests/`.

No live AI call or real employer fill/submission was performed. The user's private PDF was not supplied; verification uses representative text-based fixtures. Arbitrary long resumes are not promised a one-page fit, and original LaTeX source cannot be recovered from an imported PDF.

All temporary accounts created for these final checks were removed through the normal account-deletion API. The database returned to its pre-check count of 908 resumes, and no temporary admin grants remain.
