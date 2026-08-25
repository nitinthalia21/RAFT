package com.smbc.raft.core.web;

import com.smbc.raft.core.web.factory.BrowserFactory;

/**
 * Manages the lifecycle of BrowserInstances for the current test run.
 */
public class BrowserManager {

    private static final ThreadLocal<BrowserInstance> CURRENT = new ThreadLocal<>();

    public static BrowserInstance start(BrowserFactory type) {
        BrowserInstance instance = new BrowserInstance();
        CURRENT.set(instance);
        return instance;
    }

    public static BrowserInstance getCurrent() {
        return CURRENT.get();
    }

    public static void stop() {
        BrowserInstance instance = CURRENT.get();
        if (instance != null) {
            instance.quit();
            CURRENT.remove();
        }
    }
}
