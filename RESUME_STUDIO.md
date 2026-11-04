# Resume studio: usage and deployment checks

## Workflow

1. Import PDF to retain its original file and extract text, TXT for text editing, or the original complete single-file `.tex` document for template-preserving tailored export. Import saves an original automatically. A PDF cannot reconstruct its original LaTeX source. Older text-only PDF imports need reimporting once to retain the original attachment.
2. Paste a job description and choose local or configured AI tailoring. Generation saves a separate version with the original text and source snapshots.
3. Review the wording changes and Job Relevance Improvement Score. Save manual changes, then approve the exact saved revision.
4. For LaTeX originals, Preview validated PDF or Download LaTeX PDF compiles the saved version in an isolated container. Download LaTeX source returns that same saved source. Unchanged imported originals offer Download original PDF with their exact uploaded bytes; connected autofill attaches that same source. Edited text and structured originals offer saved-revision PDF previews/downloads and editable DOCX. Plain-text exports try a readable one-page fit without dropping content; genuinely longer documents remain multipage. See RESUME_BUILDER.md for the section editor, templates and autosave contract, and PDF_LAYOUT_FIXES.md for fidelity, retention and page bounds.

Local mode performs deterministic structural cleanup, equivalent-terminology alignment and evidence ordering. It has no general semantic reasoning. AI reads the complete original and description, proposes contextual rewrites, then separately reviews their support and usefulness. Validated rewrites pass through the shared editor with internal provenance while number, tool/identifier, negation, contribution and section checks remain enforced. Safe local cleanup may supplement untouched lines after useful AI edits are accepted; it never replaces an accepted rewrite or substitutes for failed AI. Provider/review failures and unchanged results do not save duplicate drafts. Any later manual edit requires review again. Human review is necessary: the model-based evidence check is not a proof of truth. See RESUME_TAILORING_MECHANISM.md for causes, safeguards, representative evidence and limitations.

## Relevance comparison

Both versions use `relevance-v4`: required coverage 30%, explicitly preferred coverage 15% (45% required if none preferred), requirement context within statements 35%, exact job terminology 15% and binary concept similarity 5%. Only original-evidenced concepts contribute to coverage/context. Pure reordering and repetition earn no points. Natural grammar is accepted; newly introduced recognized skills make the comparison unavailable. This is a lexical alignment estimate, not a semantic fact verifier, ATS score or hiring prediction. Clearer writing can legitimately have the same score. Missing original evidence remains a gap.

## Optional AI configuration

Use a Groq Free-plan key from https://console.groq.com/keys and configure the backend only:

```dotenv
RESUME_AI_ENABLED=true
GROQ_API_KEY=your_key_here
RESUME_AI_MODEL=openai/gpt-oss-20b
```

Restart the backend. Do not put keys in VITE variables or Git. AI defaults off and does not enable the legacy AI provider. Account limits/billing remain controlled by Groq; quota/provider failures are shown without persisting an incomplete draft. Each AI request requires consent to send the **complete resume text**, including any contact information, and the description to Groq. Review https://console.groq.com/docs/your-data and your account Data Controls before using personal information. Logs contain timing/status only, not resume text or credentials.

## Isolated LaTeX compiler

```powershell
docker build -t pathwise-resume-tex:local latex-compiler
```

For local development, set `RESUME_PDF_ENABLED=true` and restart. `RESUME_PDF_IMAGE` defaults to the image above. Hosted environments use the separate stateless [PDF worker](deployment/RESUME_PDF_WORKER.md), with the local compiler disabled. A missing/unavailable compiler returns a clear error; it never substitutes generic PDF formatting.

The compiler uses a disposable unprivileged, network-disabled, read-only container, no host mounts, no shell escape, bounded memory/CPU/processes/temp storage/output and a 45-second timeout per compile. Both original and tailored PDFs are checked for equal page counts/dimensions, extractable text, retained original concepts and ordered intended bullet text. Compilation errors and overfull boxes prevent export. Export verifies ownership, approval and revision before and after compilation. No template geometry/font shrinking is performed to force a fit.

Automatic source edits support `resumeItem{...}` and ordinary `item` bullet regions, with common bold/italic/emphasis/code/link formatting preserved. Unsupported inline commands remain unchanged. Preamble, macros, environments and contact layout are retained. This is not a universal LaTeX parser: multi-file projects, uploaded assets/custom fonts, arbitrary macro argument schemas, OCR and DOCX import are not supported; editable DOCX export is available separately. Text extraction/visual checks are required for each real template; preserving source structure cannot guarantee identical line wrapping after wording changes.

## Verification and deployment limits

Run `mvn test` and `cd frontend; npm run build; npm run lint; npm run test:e2e`. Compiler integration tests require Docker and the image: `mvn test -Dtest=ResumeLatexIntegrationTest -Dresume.pdf.integration=true`. They compile a synthetic macro/link/special-character fixture, check text and layout, and render comparison PNGs under ignored `target/resume-pdf-tests`.

V21 adds source snapshots and original format metadata; previous migrations/data are preserved. Optimistic revisions and private ownership remain enforced. AI input is limited to 24,000 characters, text to 100,000. Production shared request quotas, account privacy controls and backup/restore artifacts are documented separately. The optional hosted compiler uses per-request namespaces, authenticated internal transport and no Docker socket/database access. Its supported Linux host and representative templates still require verification at deployment time. Public deployment remains on hold. Current test outcomes are in PROJECT_REVIEW.md; they are not certification of the entire application.
