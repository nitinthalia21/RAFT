package com.smbc.raft.core.api.auth;

import io.restassured.specification.RequestSpecification;

/**
 * Strategy interface for applying authentication to outgoing requests.
 */
public interface AuthStrategy {

    /**
     * Apply authentication headers/params to the given RestAssured request spec.
     *
     * @param spec the request specification
     * @return the enriched specification
     */
    RequestSpecification apply(RequestSpecification spec);

    /**
     * Return the auth type (for logging).
     */
    AuthType type();
}
