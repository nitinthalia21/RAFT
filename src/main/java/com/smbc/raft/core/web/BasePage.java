package com.smbc.raft.core.web;

/**
 * Base class for all page objects, providing shared browser interaction helpers.
 */
public class BasePage {

    protected BrowserInstance browser;

    public BasePage(BrowserInstance browser) {
        this.browser = browser;
    }
}
