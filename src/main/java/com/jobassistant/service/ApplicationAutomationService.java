package com.jobassistant.service;

import org.springframework.stereotype.Service;

/**
 * Compatibility boundary for the original scaffold. The integrated reviewed
 * workflow is ApplicationPreparationService with ApplicationAdapterRegistry.
 * A URL alone never grants automation permission: job/source identity,
 * configured employer authorization and exact-payload approval are required.
 *
 * Supported page types (documented, not verified live):
 * - Company career portal forms (permitted with authorization)
 * - Authorized applicant-tracking-system (ATS) pages (with explicit agreement)
 * - No unsupported scraping of commercial job boards.
 */
@Service
public class ApplicationAutomationService {

    public boolean canAutomate(String targetUrl) {
        return false; // Do not resurrect unrestricted URL-only browser navigation.
    }
}
