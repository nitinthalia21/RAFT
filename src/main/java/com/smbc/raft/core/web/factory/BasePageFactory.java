package com.smbc.raft.core.web.factory;

import com.smbc.raft.core.web.BasePage;
import com.smbc.raft.core.web.BrowserInstance;

/**
 * Factory responsible for instantiating page objects bound to a browser instance.
 */
public class BasePageFactory {

    public static <T extends BasePage> T create(Class<T> pageClass, BrowserInstance browser) {
        // TODO: reflectively instantiate page object with browser
        throw new UnsupportedOperationException("Not implemented yet");
    }
}
