package com.smbc.raft.core.helper;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Generates unique identifiers used for test data and run tracking.
 */
public class IDGenerator {

    private static final String ALPHA_NUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    public static String generate() {
        return UUID.randomUUID().toString();
    }

    /**
     * Returns a random alphanumeric string of the given length. Called by
     * {@code TestDataManager} to generate a test cycle id — not shown in any screenshot
     * yet, so this is a placeholder to keep that class compiling.
     */
    public String getAlphaNumericString(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHA_NUMERIC.charAt(RANDOM.nextInt(ALPHA_NUMERIC.length())));
        }
        return sb.toString();
    }
}
