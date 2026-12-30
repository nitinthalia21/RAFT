package com.smbc.raft.core.api.auth;

import io.restassured.specification.RequestSpecification;

public class BearerAuthStrategy implements AuthStrategy {

    private final String token;

    public BearerAuthStrategy(String token) {
        this.token = token;
    }

    @Override
    public RequestSpecification apply(RequestSpecification spec) {
        return spec.header("Authorization", "Bearer " + token);
    }

    @Override
    public AuthType type() { return AuthType.BEARER; }
}
