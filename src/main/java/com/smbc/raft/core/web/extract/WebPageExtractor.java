package com.smbc.raft.core.web.extract;

import com.smbc.raft.core.web.WebPage;

/**
 * Extracts a WebPage snapshot from the currently active browser instance.
 */
public class WebPageExtractor {

    public WebPage extract() {
        // TODO: capture current page state
        return new WebPage();
    }
}
