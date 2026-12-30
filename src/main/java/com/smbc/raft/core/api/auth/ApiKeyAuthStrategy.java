package com.smbc.raft.core.api.auth;

import io.restassured.specification.RequestSpecification;

public class ApiKeyAuthStrategy implements AuthStrategy {

    private final String headerName;
    private final String apiKey;

    public ApiKeyAuthStrategy(String headerName, String apiKey) {
        this.headerName = headerName;
        this.apiKey = apiKey;
    }

    @Override
    public RequestSpecification apply(RequestSpecification spec) {
        return spec.header(headerName, apiKey);
    }

    @Override
    public AuthType type() { return AuthType.API_KEY; }
}
