package com.raft.framework.context;

import io.restassured.response.Response;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Shared mutable state for a single Cucumber scenario, scoped to {@code cucumber-glue}
 * so that steps can communicate without tight coupling.
 */
@Slf4j
@Data
@Component
@Scope("cucumber-glue")
public class ScenarioContext {

    private Response response;
    private String requestBody;
    private String endpoint;
    private int statusCode;
    private final Map<String, Object> store = new HashMap<>();

    public void set(String key, Object value) {
        log.debug("[RAFT] ScenarioContext.set({}, {})", key, value);
        store.put(key, value);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) { return (T) store.get(key); }

    public <T> T get(String key, Class<T> type) { return type.cast(store.get(key)); }

    public boolean has(String key) { return store.containsKey(key); }

    public void reset() {
        log.debug("[RAFT] ScenarioContext reset");
        response = null;
        requestBody = null;
        endpoint = null;
        statusCode = 0;
        store.clear();
    }
}
