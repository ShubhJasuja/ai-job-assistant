# Browser Autofill UX refinement — 2026-11-03

## Initial inspection

The extension uses vanilla JavaScript, local HTML/CSS and a Manifest V3 background worker. Its toolbar action opens/reuses a separate review window; it is neither an ephemeral action popup nor a side panel. The window remains available during employer navigation and is retargeted by a subsequent toolbar click. No React runtime, animation library or new dependency is needed.

The previous interface showed account setup, connection configuration, the legacy package importer, candidate details and permanent three-step navigation together. Large bordered sections and repeated headings pushed the meaningful action down. Connection origins and technical failures appeared in the normal view. The detected fields/results were real, but there was little visual distinction between connecting, checking, ready, filling, and review states.

Preserve the existing strengths: exact-origin/nonce connection, authenticated portal consent, confirmed default resume, actual saved attachment, read-only inspection, editable proposed answers, existing-value protection and separate single-use fill approval. The extension never submits or marks an application Applied.

## Implemented direction

Retained Pathwise's cloud-white, charcoal and electric-blue identity. The review window now opens at 440 × 760 with a compact white header, discreet connection indicator, short contextual heading, employer/application context, document row and one primary next action. Inline SVG icons, subtle feedback, visible keyboard focus and reduced-motion handling require no extra dependency.

| Actual state | Interface and next action |
| --- | --- |
| Disconnected | Brief benefit and Connect Pathwise. No configuration or package importer on the main screen. |
| Connecting | Continue in the opened Pathwise tab to approve the session. |
| Checking | Real loading status while the saved details and form are checked. No arbitrary percentage. |
| Connected, no form | Ready; a valid loaded resume stays visible. Check for application retries read-only inspection. |
| Application detected | Application, selected attachment/preview, eligible field count and manual-answer summary. Approve & fill explicitly authorizes the selected writes. |
| Filling | Actual pending feedback and disabled controls; no duplicate fill action. |
| Review required | Confirmed filled count, skipped and uncertain fields, complete result list, and Review on employer page. No submission claim. |
| Already completed | Existing values counted separately, fill disabled, manual completion action available. |
| Unsupported/error | Plain-language guidance and appropriate recovery. Raw transport/provider text is confined to local diagnostics. |

Detailed proposed fields are available through a labelled, keyboard-operable review button. Editing an answer invalidates the current fill plan until checked again. The sharing disclosure remains visible beside the approval action. Manual summaries show at most three labels plus the real remaining count; the complete list remains reviewable without producing an enormous main view.

Refresh details, Disconnect, explicit name components and Clear private data are in Settings. Its native modal supports Escape, contained Tab/Shift+Tab navigation and focus return. Compatibility & diagnostics contains website configuration, exact destination, local diagnostics and the still-supported reviewed-package importer. No obsolete compatibility path was silently deleted.

## Preserved boundaries

- No backend, API, schema, authentication transport, permissions, package validation or form-engine edits.
- Shipping permissions remain only activeTab and scripting; no host/storage/cookie permission was added.
- Original connection lifetime, account-change clearing, nonce replay protection, profile/resume revisions, packet hashes, expiry, destination checks and one-use approval remain enforced.
- No ordinary package download/import is required for connected use. Selected resume bytes are unchanged and previewed as the actual attachment.
- A filename is shown only after a validated packet loads. Without one, the view honestly says Resume not loaded. The server currently supplies a generic resume.pdf filename; Preview identifies the actual confirmed content. No resume title or employer metadata is invented.
- Only hosted Greenhouse/Lever forms are supported. Unsupported custom domains, embedded forms, login/MFA/CAPTCHA and unknown/legal answers remain manual. A supported board page without a specific application receives Ready guidance rather than a false claim that its provider is unsupported.
- No actual employer submission was performed. Test candidates and packages are synthetic and confined to verification.

## Files

| File | Change |
| --- | --- |
| extension/background.js | Compact separate-window dimensions; existing reuse/retarget behavior retained. |
| extension/review.html | State-based hierarchy, attachment row, field/result review controls and Settings dialog. |
| extension/review.css | Scoped tokens, compact layout, interaction/accessibility and responsive styles. |
| extension/review.js | UI state rendering, contextual recovery, Settings and real result summaries around existing integration calls. |
| extension/test/autofill.test.mjs | Real unpacked-extension UI regressions and existing safety/integration assertions. |
| extension/README.md, CONNECTED_AUTOFILL.md | Current setup, controls, compatibility and limitations. |

## Verification

- `PATHWISE_EXTENSION_SITE=http://127.0.0.1:5173 npm run test:extension --prefix frontend`: **15 passed, zero failed/skipped**. Actual unpacked Chromium extension, real local portal/API and owned HTTPS Greenhouse/Lever fixtures. Exact PDF bytes/hash, React controls, custom dropdowns, preserved values, unknown questions, nonce/approval replay, changed destinations/forms, connected retargeting, no form, unsupported site, real pending state and browser-reported persistence remain covered. No fixture submission or fabricated Applied record occurred. Owned account/private fixtures are deleted through the API.
- Added keyboard/dialog focus, 320/375/480/768 px overflow, reduced-motion, hidden technical controls, invalid-file feedback, dirty-answer invalidation, completed-field and partial-fill checks. Browser screenshots reviewed for disconnected, ready, detected, filling, result, error, unsupported and Settings states.
- Frontend production/type build and lint passed; extension JavaScript syntax and diff checks passed. The build repackages the downloadable extension; archive/source equality is checked separately. Backend tests were not rerun for this extension-only scope.
- Additional **read-only live public inspection** of Razorpay's Greenhouse posting `4745511005`, AI Builder (Senior Product Designer): 24 detected fields, 6 ready, 18 requiring manual review. Visible candidate values remained unchanged. Neither fill nor submit was clicked. The page updates hidden verification state independently, so the unchanged comparison covers visible candidate inputs and attachment controls, not rotating hidden tokens. This observation does not certify all employers.

Ignored evidence: extension-redesign-release.log, extension-redesign-build-final.log, extension-redesign-lint.log, extension-redesign-public-inspection.log; target/extension-tests includes state screenshots, public-employer-readonly.json/PNG, exact-file employer fixture screenshots and connected-autofill.webm. The video demonstrates the owned fixture, not a real employer fill.

## Update and remaining limits

Close the previous review window, update the installed unpacked extension folder and click Reload on chrome://extensions or edge://extensions. If installed directly from this repository's extension folder, Reload is sufficient. If installed from an extracted download, extract the new ZIP into that installed folder first. Reopen the employer tab's toolbar action and reconnect; private session data is intentionally not persisted across reloads.

Store publishing, other providers/custom domains and real-device/manual screen-reader certification remain separate work. No new managed-browser product, universal autofill or production certification is claimed. Public deployment remains deferred.
