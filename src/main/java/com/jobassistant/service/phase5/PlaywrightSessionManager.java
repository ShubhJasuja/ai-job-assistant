package com.jobassistant.service.phase5;

import com.microsoft.playwright.*;
import java.nio.file.Paths;
import java.util.*;

/**
 * Playwright session manager with safe lifecycle.
 * No hardcoded company selectors; supports fixture-only testing.
 */
public class PlaywrightSessionManager implements AutoCloseable {

    private Browser browser;
    private Playwright playwright;
    private BrowserContext context;
    private Page page;

    public void launch(boolean headless) {
        try {
            playwright=Playwright.create();
            browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(headless).setTimeout(30000));
            context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1280, 720));
            page = context.newPage();
        } catch (Exception e) {
            close();
            throw new RuntimeException("Browser launch failed: " + e.getMessage(), e);
        }
    }

    public Page navigateAuthorized(String url) {
        if (!isAllowed(url)) throw new IllegalArgumentException("URL not allowed: " + url);
        if (page == null) throw new IllegalStateException("Session not launched");
        page.navigate(url, new Page.NavigateOptions().setTimeout(30000));
        return page;
    }

    private boolean isAllowed(String url) {
        // This unused scaffold has no authorized adapters. Fail closed until one is implemented.
        return false;
    }

    public String extractFields() {
        if (page == null) return "[]";
        return (String)page.locator("input,select,textarea").evaluateAll("fields => JSON.stringify(fields.map(field => ({name:field.name,type:field.type,required:field.required,tag:field.tagName})))");
    }

    /**
     * Current page handle, for fixture-level assertions. Exposes the live page
     * only to callers that already hold a session; no navigation is performed.
     */

    @Override
    public void close() {
        try { if (context != null) context.close(); } catch (Exception ignored) {}
        try { if (browser != null) browser.close(); } catch (Exception ignored) {}
        try { if (playwright != null) playwright.close(); } catch (Exception ignored) {}
    }
}
