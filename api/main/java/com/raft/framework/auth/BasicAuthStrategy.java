package com.raft.framework.auth;

import io.restassured.specification.RequestSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class BasicAuthStrategy implements AuthStrategy {

    private final String username;
    private final String password;

    @Override
    public RequestSpecification apply(RequestSpecification spec) {
        log.debug("[RAFT] Applying BASIC auth for user '{}'", username);
        return spec.auth().preemptive().basic(username, password);
    }

    @Override
    public String type() { return "BASIC"; }
}
