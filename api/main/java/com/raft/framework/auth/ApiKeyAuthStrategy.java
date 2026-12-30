package com.raft.framework.auth;

import io.restassured.specification.RequestSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class ApiKeyAuthStrategy implements AuthStrategy {

    private final String headerName;
    private final String apiKey;

    @Override
    public RequestSpecification apply(RequestSpecification spec) {
        log.debug("[RAFT] Applying API_KEY auth via header '{}'", headerName);
        return spec.header(headerName, apiKey);
    }

    @Override
    public String type() { return "API_KEY"; }
}
