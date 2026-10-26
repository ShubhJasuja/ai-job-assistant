# Pathwise frontend redesign — Obsidian & Electric Blue

## Implementation

The existing React/TypeScript workflows remain connected to their APIs. `design-system.css` supplies the shared color, typography, focus, spacing, responsive and reduced-motion rules; `BrandIcon.tsx` supplies consistent outlined navigation icons. Sora/Inter use the existing Google Fonts approach with system fallbacks. Motion is implemented with small CSS transitions and SVG path animation; no animation runtime was added.

Anonymous visits to `/` open the separate marketing landing page. Existing hash routes remain accessible, including `/#Discover%20jobs` and `/#Resumes`; signed-in visits open the workspace. Landing illustrations are explicitly conceptual, with no invented customer data or partnerships. The landing, secondary workspace and Resume Studio are lazy-loaded.

The application shell uses an obsidian sidebar, white navigation and cloud surfaces. Dashboard metrics and next actions use existing records. Discovery retains its search/autocomplete/API pagination, adds collapsible filters and a side drawer, and distinguishes employer-site handoff, preparation and manually recorded application status. Secondary profile, settings, saved searches, letters and interview workflows receive the same visual system.

Application tracking has a real-data board and an optional list. Cards open the existing detail/history editor. Status changes remain explicit and use the existing permitted transitions; dragging cards does not bypass validation or claim submission.

Resume Studio adds an account-scoped first-visit spotlight tour with Next/Back/Skip/Escape and replay; the outline follows scroll/resize. The tour is nonmodal and does not block editing. A workflow path reflects current saved/review state. File chooser and single-file drop use the same import validation/save operation. A saved-original summary identifies template retention. Detected requirement chips come from the saved backend analysis, not a simulated analysis timer. Individual saved changes have previous/next navigation and safe restoration of a reworded line; whole-version save/review approval remains authoritative. Mobile users switch between Original and Tailored. PDF display still uses the actual validated blob and the browser's native document viewer, with a full-viewer link.

## Deliberate boundaries

- Requirements are shown as detected terms, not a new Supported/Partially supported classification. The current API does not return verified per-requirement evidence levels; inventing those statuses in the visual layer would be misleading.
- No drag-and-drop application status updates or fake per-change persisted acceptance. The existing explicit status and whole-version approval operations remain authoritative.
- PDF zoom/page controls are supplied by the browser's PDF viewer. Browser support varies, and server-side compilation must be enabled; hosted PDF isolation is still a release blocker.
- Saved-date sorting needs a reliable saved timestamp from the API; the redesign does not fabricate one.
- No new real AI calls, automated employer submission, invented progress percentages, or production-readiness certification.

## Verification

See the latest PROJECT_REVIEW.md acceptance entry for the final test results. Baseline frontend output before redesign: 285.76 KB JavaScript / 89.47 KB gzip and 52.95 KB CSS / 12.11 KB gzip. After redesign and lazy loading: initial JavaScript 241.07 KB / 78.12 KB gzip, with separate Landing 2.83 KB, Resume Studio 8.71 KB and Workspace 8.71 KB gzip chunks; CSS 78.81 KB / 17.24 KB gzip. These are Vite artifact measurements, not a Lighthouse, network latency or WCAG conformance certification.

Final acceptance: 19 full-suite browser tests passed with one opt-in live-AI skip; two focused tests passed again after formatting, including actual drag-and-drop resume import. Backend 146/146 passed with the existing shutdown warning. Final build/lint passed; final CSS is 17.25 KB gzip. Frontend HTTP 200 and backend UP were confirmed.

## Cinematic motion implementation — 2026-10-25

The previous design used a whole-heading CSS fade and static marketing panels. It had no motion library, masked line orchestration, scroll-linked path or shared-element demonstrations. Reduced-motion handling was intentional, not the cause. The new motion stylesheet overrides the old hero animations to prevent competing transforms.

Architecture: Motion for React is the single component animation library. MotionConfig honors user reduced-motion preferences. Motion values drive SVG path length and journey emphasis without per-frame React renders; only stage changes update React state. CSS handles short control feedback and decorative atmosphere. No GSAP, video background, scroll interception or backend business changes were added.

Component ownership:
- Landing.tsx: SVG brand entrance, clipped/staggered headline lines, supporting text/CTA and preview-card assembly over approximately 1.4 seconds.
- LandingMotion.tsx: reversible five-stage SVG journey; viewport reveals; fictional expandable discovery example, reversible wording comparison, shared-layout application demonstration.
- ResumeProgress.tsx: progress derived from actual original/context/draft/review state, linking to real sections.
- ResumeTour.tsx: moving element-aligned spotlight, reduced-motion fallback and animation-frame-coalesced resize/scroll updates with cleanup.
- ResumeChanges.tsx / ResumeStudio.tsx: change transitions, honest score refresh, save/loading and reviewed export feedback. PDF rendering and exported content are untouched.
- App.tsx / Workspace.tsx / main.tsx / motion.css: shared navigation indicator, dialog/toast presence, persisted application-card layout transitions, micro-interactions and reduced-motion defaults.

Marketing examples are labeled illustrations. They never call application mutation APIs. No score inflation, invented resume evidence or submission claims were introduced. Mobile uses a non-sticky story and avoids large parallax. Inactive journey text retains high visibility.

Browser evidence and test results are recorded in the latest PROJECT_REVIEW.md entry. Videos and screenshots are generated under target/motion-video and target/motion-*.png, excluded from source control. Recording tests inspect actual opacity progression and SVG dash changes, not just CSS class presence. Frame-cadence measurement is separate from screenshots/video to reduce instrumentation overhead. Measurements remain local-machine observations, not universal performance or accessibility certification.

Visual verification correction: video-frame review found that the inherited `.landing { overflow: hidden }` created a scroll container and defeated desktop sticky positioning. The cinematic landing now uses `overflow: clip`; the scroll test asserts the journey remains inside the viewport during progression. The initial root and lazy landing fallback use Obsidian to avoid a white flash. The account-switch regression locates the named authentication dialog, because the new account legitimately opens its own separate first-visit tour.

## Unified workflow follow-up — 2026-10-26

ProductHeader, HomePersonalization and product.css connect the cinematic Home to the light workspace. Authenticated users retain the landing experience with real next actions. ResumeStudio owns four sliding, state-preserving panels; ResumeProgress and ResumeTour navigate mounted content. ApplicationPreparation uses the same motion and surfaces for details, exact review and outcome. SourceStatus exposes real sync health; native discovery keeps external browsing links in a secondary disclosure. Functional and reduced-motion browser gates preserve previous hero/story interactions and document export formatting. See the newest PROJECT_REVIEW.md for evidence and remaining limitations.
