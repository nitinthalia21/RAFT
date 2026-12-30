package com.smbc.raft.core.api;

import io.restassured.response.Response;

import java.util.Map;

/**
 * REST client for one configured service, built on RestAssured.
 * Obtain instances via {@link ApiManager#getClient(String)}.
 */
public interface RestApiClient {

    /**
     * Sends a request and returns the response. {@code body} may be a JSON string
     * or any object Jackson can serialise; {@code headers} and {@code queryParams}
     * may be null.
     */
    Response send(String method, String path, Object body,
                  Map<String, String> headers, Map<String, ?> queryParams);

    default Response get(String path) { return send("GET", path, null, null, null); }

    default Response get(String path, Map<String, ?> queryParams) { return send("GET", path, null, null, queryParams); }

    default Response post(String path, Object body) { return send("POST", path, body, null, null); }

    default Response put(String path, Object body) { return send("PUT", path, body, null, null); }

    default Response patch(String path, Object body) { return send("PATCH", path, body, null, null); }

    default Response delete(String path) { return send("DELETE", path, null, null, null); }
}
