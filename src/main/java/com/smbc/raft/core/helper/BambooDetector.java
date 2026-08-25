package com.smbc.raft.core.helper;

/**
 * Detects whether tests are currently running inside a Bamboo CI build.
 */
public class BambooDetector {

    public static boolean isRunningInBamboo() {
        return System.getenv("bamboo_buildKey") != null;
    }
}
