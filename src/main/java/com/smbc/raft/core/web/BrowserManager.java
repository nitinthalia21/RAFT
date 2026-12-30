package com.smbc.raft.core.web;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Playwright;
import com.smbc.raft.core.web.factory.BrowserFactory;

public final class BrowserManager {

    private BrowserManager() {}

    public static Browser getBrowser(final Playwright playwright) {
        // TODO - Use configuration cache to read this information
        //return BrowserFactory.valueOf(config().browser().toUpperCase()).createInstance(playwright);
        return BrowserFactory.valueOf("CHROMIUM".toUpperCase()).createInstance(playwright);
    }
}
