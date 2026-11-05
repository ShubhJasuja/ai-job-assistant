# Pathwise frontend audit and polish

The interface has a coherent product identity. The dark Home story, light work surfaces, and job-centered tools give browsing, preparation, and tracking distinct purposes. The review kept those patterns and focused on shared controls, hierarchy, and narrow layouts.

## Audit scores

These scores reflect the inspected states on a four-point scale. They are a comparative review of the interface, with formal accessibility conformance outside its scope.

| Dimension | Before | After | Evidence |
| --- | ---: | ---: | --- |
| Accessibility | 2 | 3 | Skip links previously changed routes. The Home menu had insufficient contrast in the local build and no Escape behavior. Both now work by keyboard, and form errors are announced. |
| Performance | 2 | 2 | Route chunks and PDF assets already load separately. The tour no longer keeps a speculative layer hint. Vite still reports existing dependency directive warnings, and this pass did not profile low-end hardware. |
| Theming | 2 | 2 | Obsidian, Electric Blue, Sora, and Inter give the product a consistent identity. Historical style layers and literal colors still share control of some surfaces. |
| Responsive design | 3 | 3 | Narrow filters and the tablet tracker exceeded their available width. The layouts now adapt to the available space. Some secondary targets still merit a spacing review. |
| Implementation integrity | 2 | 3 | Updated native controls, section headings, and feedback surfaces reuse existing routing and design tokens. The source detector fell from 13 findings to 8. |
| **Total** | **11/20** | **13/20** | **Acceptable** in the audited sample. |

## Verified findings and fixes

| Priority | Location | Finding and impact | Fix |
| --- | --- | --- | --- |
| P1 | `App.tsx:591`, skip link and hash router | Activating the link on Home loaded Discovery. On workspace pages it replaced the route hash. This disrupted keyboard users trying to bypass navigation. | Focus the existing main landmark while preserving the current URL. Give each workspace route a descriptive browser title. [WCAG 2.2 bypass blocks](https://www.w3.org/WAI/WCAG22/Understanding/bypass-blocks.html) |
| P1 | `ProductHeader.tsx:9` and `product.css`, open menu | In the local build the open Home menu showed white text on a near-white surface. Escape left the menu open. | Use a dark open state on Home, keep the menu inside the mobile viewport, and return focus to the native toggle on Escape. [WCAG 2.2 contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) |
| P2 | `App.tsx` and `product.css`, Discovery search and filters | Native selects exceeded narrow grid tracks, while desktop filters compressed labels and values into a single row. Clearing the search removed the focused control. | Use responsive filter tracks and a full-height keyword field, restore focus on clear, and announce the results count. |
| P2 | `Landing.tsx` and `HomePersonalization.tsx`, Home headings | The local signed-in Home led with an H2 while the later marketing headline was the H1. Next actions followed the shortlist. | Give signed-in activity the page heading and put next actions first. Keep the visitor hero and its scroll story intact. |
| P2 | `workflow.css:18`, tracker list and controls | In the scoped build the tracker widened the 768 px viewport to 796 px. The desktop list columns needed more room beside the sidebar. | Use the compact list and wrapping controls at tablet widths. Preserve the independent scrolling behavior of the board. |
| P2 | `App.tsx`, `product.css`, `account-security.css`, and `design-system.css`, account actions | The sign-in switch used small, low-contrast text. Some key secondary actions had shallow hit areas, and form errors relied on visual presentation. | Increase the target height of key secondary actions, use readable text colors, and announce submission errors. [WCAG 2.2 target size](https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html) |
| P3 | `design-system.css`, `resume-studio.css`, `application-profile.css`, and `motion.css`, feedback panels | Thick side rails repeated across comparison, profile review, and transient feedback, giving distinct messages the same emphasis. | Use light borders, existing semantic surfaces, and message text. Keep the narrow active-navigation rail as a location indicator. |

The audit found two P1, four P2, and one P3 issues in the inspected states. The eight remaining detector results are six typeface heuristics, one intentional active-navigation rail, and the Home grid advisory. The typeface results cover the incumbent product typography and document styles. The Home grid supports the existing hero composition and sits behind its content.

## Verification coverage

- Rendered Chromium inspection at 320, 390, 768, and 1440 CSS px covered visitor and signed-in Home, Discovery, expanded filters, job details, shortlist, Resume Studio, Applications, Cover Letters, Interview Prep, Saved Searches, Profile, Settings, sign-in, password recovery, email verification, unsubscribe, and browser connection. The follow-up also opened the resume and interview tools for a live catalog role with a disposable account.
- The local and isolated delivery sweeps each covered 88 page and viewport combinations. The measured document fit all sampled widths, no uncaught page errors were recorded, and the job drawer opened both tools without creating an application. The fixture accounts were removed through the account deletion API.
- Build, lint, and Playwright type checks passed on both the working frontend and the isolated delivery. Chromium regressions passed 14 locally and 11 on the isolated delivery. Coverage includes skip links, menu Escape and focus, narrow filters, search clear, a populated tracker at tablet width, keyword matching, existing quick filters, hero motion, and reduced motion. Chromium touch emulation passed for mobile filters, search, clear, and Home navigation.
- Two existing job-workspace regression cases stopped in fixture setup because `E2E_ADMIN_TOKEN` was unavailable. Their disposable accounts were removed. The live-catalog check covered the drawer and tools through the normal entry point. Full employer submission, provider calls, physical devices, and cross-browser accessibility conformance were outside this audit.

## Follow-up

1. Check focus visibility and target spacing with a screen reader, keyboard, and physical mobile device. Start with the account-entry brand link and standalone help links.
2. Consolidate older styling layers around the existing design tokens as those pages change. Retest the relevant light and dark states before removing compatibility rules.
3. Profile initial rendering and the Home scroll story on a representative low-end mobile device before setting a performance target.
