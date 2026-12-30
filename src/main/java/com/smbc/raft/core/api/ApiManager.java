package com.smbc.raft.core.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Entry point for REST API testing: one cached {@link RestApiClient} per service
 * configured under {@code Api.<service>} in the environment config.
 */
public final class ApiManager {

    private static final Map<String, RestApiClient> clients = new ConcurrentHashMap<>();

    private ApiManager() {}

    public static RestApiClient getClient(String service) {
        return clients.computeIfAbsent(service, s -> new RestApiClientImpl(ApiConfig.load(s)));
    }
}
