# Structured Resume Studio

The existing original → job description → review → export journey is retained. **Build a resume** adds a structured original; **Edit details & design** reopens one. A text original can be organized into sections without guessing identity or achievements: its complete text starts in Experience for the user to inspect and move. LaTeX originals keep their separate template-preserving workflow.

## Save and review contract

- Name, headline, contact details and up to twenty titled sections are user-confirmed fields. Empty sections are retained in the editor but omitted from document text. No default candidate claims are inserted.
- Classic, Modern and Compact are single-column templates. The browser paper is explicitly a content preview. **Preview PDF** renders the same saved revision used by Download PDF with a lazy-loaded local PDF.js worker, page navigation, zoom and accessible page text. It does not depend on a native browser PDF plug-in. Canvas allocation is bounded; previous page renders and document workers are cancelled on changes/unmount.
- Autosave waits for a pause in editing, serializes writes and shows only acknowledged saves. Edits made during an in-flight save remain dirty. Errors retain local content; stale-revision conflicts pause autosave and offer a deliberate new copy rather than overwriting the other session. Stale exports offer an actual reload of the saved revision, guarded against discarding edits made while loading.
- Builder dirty/busy state participates in the existing navigation and job-dialog guards. Download and preview require a saved, clean original.
- V36 stores original design JSON and immutable design snapshots on new tailored versions. Existing tailored versions remain compatible. Plain-text original edits clear obsolete structured metadata; LaTeX cannot be converted in place.
- Tailored PDF/DOCX exports require the exact saved revision and explicit review, and are rechecked after rendering. Changing an original cannot change an existing tailored version's text or template snapshot.

## Document generation

`GET /api/v1/resumes/{id}/document/pdf|docx?revision=…` exports an owner-scoped original. Existing reviewed-version routes add DOCX and render text/structured PDFs without an external compiler. Original LaTeX PDF uses the existing isolated compiler and its stricter format checks; hosted LaTeX activation remains a separate operational gate.

PDFBox embeds licensed Noto Sans subsets, wraps and paginates A4 pages, keeps headings with following content and bounds exports to twenty pages/two concurrent renderers. The saved output is reopened and all extracted non-whitespace characters must match the intended text in order. Unsupported font characters fail explicitly; this is not universal script shaping. DOCX contains editable escaped OpenXML paragraphs, not an image of the PDF. Installed fonts and document-editor behavior can change its layout.

No uploaded PDF design is reconstructed or claimed to be preserved by the structured builder. The text import and original LaTeX workflows remain available. Account export/deletion/restoration already include all resume/workspace columns, so design data follows the same privacy lifecycle.

## Verification

Focused renderer tests cover all templates, pagination, exact extraction, unsupported/invalid characters, valid editable DOCX XML and structure validation. API tests cover canonical text, ownership, stale writes/exports, mandatory version review, immutable design/content snapshots and legacy text edits. Browser checks exercise autosave, actual downloads/preview, cookie reload, conflict recovery and mobile layout. Preview checks require rendered text pixels, page text, working pagination/zoom and a visible corrupt-response error; frame visibility alone is insufficient. Current complete-run results and limitations are recorded in PROJECT_REVIEW.md.

PDF.js is pinned and bundled locally with its Apache-2.0 notice and required font/map assets; no candidate PDF is sent to a third-party viewer. See the [official PDF.js examples](https://mozilla.github.io/pdf.js/examples/). The worker is served as a JavaScript module with an explicit MIME type. WebAssembly is disabled for the supported text/vector export path, and the existing script policy remains unchanged.
