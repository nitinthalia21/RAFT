package com.raft.framework.client;

import io.restassured.response.Response;

import java.util.Map;

/**
 * High-level REST API client abstraction built on RestAssured.
 * Provides convenience methods for all CRUD HTTP verbs.
 */
public interface RestApiClient {

    // — GET ————————————————————————————————————————————————————————————

    Response get(String path);

    Response get(String path, Map<String, ?> queryParams);

    Response get(String path, Map<String, ?> queryParams, Map<String, String> headers);

    // — POST ———————————————————————————————————————————————————————————

    Response post(String path, Object body);

    Response post(String path, Object body, Map<String, String> headers);

    Response post(String path, String jsonBody);

    // — PUT ————————————————————————————————————————————————————————————

    Response put(String path, Object body);

    Response put(String path, Object body, Map<String, String> headers);

    Response put(String path, String jsonBody);

    // — PATCH ——————————————————————————————————————————————————————————

    Response patch(String path, Object body);

    Response patch(String path, Object body, Map<String, String> headers);

    Response patch(String path, String jsonBody);

    // — DELETE —————————————————————————————————————————————————————————

    Response delete(String path);

    Response delete(String path, Map<String, String> headers);
}
