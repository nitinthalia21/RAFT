package com.raft.framework.auth;

import io.restassured.specification.RequestSpecification;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class NoAuthStrategy implements AuthStrategy {

    @Override
    public RequestSpecification apply(RequestSpecification spec) {
        log.debug("[RAFT] No authentication applied");
        return spec;
    }

    @Override
    public String type() { return "NONE"; }
}
