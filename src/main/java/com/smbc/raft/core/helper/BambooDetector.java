package com.smbc.raft.core.helper;

/**
 * Detects whether tests are currently running inside a Bamboo CI build.
 */
public class BambooDetector {

    public static boolean isBamboo() {
        String bambooBuildNumber = System.getenv("bamboo_buildNumber");
        return bambooBuildNumber != null;
    }
}
