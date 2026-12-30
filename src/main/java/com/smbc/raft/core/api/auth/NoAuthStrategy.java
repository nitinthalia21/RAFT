package com.smbc.raft.core.api.auth;

import io.restassured.specification.RequestSpecification;

public class NoAuthStrategy implements AuthStrategy {

    @Override
    public RequestSpecification apply(RequestSpecification spec) { return spec; }

    @Override
    public AuthType type() { return AuthType.NONE; }
}
