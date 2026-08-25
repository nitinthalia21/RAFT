package com.smbc.raft.core.web;

/**
 * Wraps a single active browser/driver instance used during a scenario.
 */
public class BrowserInstance {

    private Object driver;

    public Object getDriver() {
        return driver;
    }

    public void setDriver(Object driver) {
        this.driver = driver;
    }

    public void quit() {
        // TODO: quit underlying driver
    }
}
