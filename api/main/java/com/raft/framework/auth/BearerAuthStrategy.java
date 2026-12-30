package com.raft.framework.auth;

import io.restassured.specification.RequestSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class BearerAuthStrategy implements AuthStrategy {

    private final String token;

    @Override
    public RequestSpecification apply(RequestSpecification spec) {
        log.debug("[RAFT] Applying BEARER auth");
        return spec.header("Authorization", "Bearer " + token);
    }

    @Override
    public String type() { return "BEARER"; }
}
