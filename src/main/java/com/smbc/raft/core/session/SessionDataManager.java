package com.smbc.raft.core.session;

import java.util.HashMap;
import java.util.Map;

/**
 * Stores data that needs to persist across the entire test session (not just one scenario).
 */
public class SessionDataManager {

    private static final Map<String, Object> SESSION_DATA = new HashMap<>();

    public static void set(String key, Object value) {
        SESSION_DATA.put(key, value);
    }

    public static Object get(String key) {
        return SESSION_DATA.get(key);
    }
}
