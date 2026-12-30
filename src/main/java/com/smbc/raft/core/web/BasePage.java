package com.smbc.raft.core.web;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;

public abstract class BasePage {
    protected Playwright playwright;
    protected Browser browser;
    protected BrowserContext browserContext;
    protected Page page;

    public void setAndConfigurePage(final Page page) {
        this.page = page;
        // TODO - Read page timeout from the configuration
        page.setDefaultTimeout(100);
    }

    public void initComponents() {
        playwright = Playwright.create();
        browser = BrowserManager.getBrowser(playwright);
    }

    // TODO - Check if we need to capture - @Step
    public byte[] captureScreenshot() { return page.screenshot(); }
}
