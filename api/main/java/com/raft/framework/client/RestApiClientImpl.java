package com.raft.framework.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raft.framework.auth.AuthStrategy;
import com.raft.framework.config.RaftProperties;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

import static io.restassured.RestAssured.given;

/**
 * Default {@link RestApiClient} implementation using RestAssured.
 *
 * <p>Every request starts from the shared base {@link RequestSpecification},
 * applies authentication via the active {@link AuthStrategy}, and delegates
 * to the appropriate RestAssured HTTP method.</p>
 */
@Slf4j
@RequiredArgsConstructor
public class RestApiClientImpl implements RestApiClient {

    private final RaftProperties raftProperties;
    private final RequestSpecification baseSpec;
    private final AuthStrategy authStrategy;
    private final ObjectMapper objectMapper;

    // — GET ————————————————————————————————————————————————————————————

    @Override
    public Response get(String path) { return get(path, Map.of(), Map.of()); }

    @Override
    public Response get(String path, Map<String, ?> queryParams) { return get(path, queryParams, Map.of()); }

    @Override
    public Response get(String path, Map<String, ?> queryParams, Map<String, String> headers) {
        log.info("[RAFT] GET {}", path);
        RequestSpecification spec = buildSpec(headers);
        if (queryParams != null && !queryParams.isEmpty()) {
            spec.queryParams(queryParams);
        }
        return spec.get(path);
    }

    // — POST ———————————————————————————————————————————————————————————

    @Override
    public Response post(String path, Object body) { return post(path, body, Map.of()); }

    @Override
    public Response post(String path, Object body, Map<String, String> headers) {
        log.info("[RAFT] POST {}", path);
        return buildSpec(headers).body(serialize(body)).post(path);
    }

    @Override
    public Response post(String path, String jsonBody) {
        log.info("[RAFT] POST {} (raw JSON)", path);
        return buildSpec(Map.of()).body(jsonBody).post(path);
    }

    // — PUT ————————————————————————————————————————————————————————————

    @Override
    public Response put(String path, Object body) { return put(path, body, Map.of()); }

    @Override
    public Response put(String path, Object body, Map<String, String> headers) {
        log.info("[RAFT] PUT {}", path);
        return buildSpec(headers).body(serialize(body)).put(path);
    }

    @Override
    public Response put(String path, String jsonBody) {
        log.info("[RAFT] PUT {} (raw JSON)", path);
        return buildSpec(Map.of()).body(jsonBody).put(path);
    }

    // — PATCH ——————————————————————————————————————————————————————————

    @Override
    public Response patch(String path, Object body) { return patch(path, body, Map.of()); }

    @Override
    public Response patch(String path, Object body, Map<String, String> headers) {
        log.info("[RAFT] PATCH {}", path);
        return buildSpec(headers).body(serialize(body)).patch(path);
    }

    @Override
    public Response patch(String path, String jsonBody) {
        log.info("[RAFT] PATCH {} (raw JSON)", path);
        return buildSpec(Map.of()).body(jsonBody).patch(path);
    }

    // — DELETE —————————————————————————————————————————————————————————

    @Override
    public Response delete(String path) { return delete(path, Map.of()); }

    @Override
    public Response delete(String path, Map<String, String> headers) {
        log.info("[RAFT] DELETE {}", path);
        return buildSpec(headers).delete(path);
    }

    // — Private helpers ———————————————————————————————————————————————

    private RequestSpecification buildSpec(Map<String, String> extraHeaders) {
        RequestSpecification spec = given()
                .spec(baseSpec)
                .baseUri(raftProperties.getBaseUrl());
        spec = authStrategy.apply(spec);
        if (extraHeaders != null && !extraHeaders.isEmpty()) {
            spec.headers(extraHeaders);
        }
        return spec;
    }

    private String serialize(Object body) {
        if (body instanceof String s) {
            return s;
        }
        try {
            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalArgumentException("[RAFT] Failed to serialize request body", e);
        }
    }
}
