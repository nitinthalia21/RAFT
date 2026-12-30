package com.smbc.raft.core.api.auth;

import io.restassured.RestAssured;
import io.restassured.config.RestAssuredConfig;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * OAuth2 client-credentials style auth. The access token is cached and refreshed
 * 30 seconds before it expires.
 */
public class OAuth2AuthStrategy implements AuthStrategy {

    private static final Logger LOG = LoggerFactory.getLogger(OAuth2AuthStrategy.class);
    private static final int DEFAULT_EXPIRES_IN_SECONDS = 300;
    private static final int EXPIRY_BUFFER_SECONDS = 30;

    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private final String scope;
    private final String grantType;
    private final RestAssuredConfig restAssuredConfig;

    private String cachedToken;
    private Instant tokenExpiry = Instant.MIN;

    public OAuth2AuthStrategy(String tokenUrl, String clientId, String clientSecret,
                              String scope, String grantType, RestAssuredConfig restAssuredConfig) {
        this.tokenUrl = tokenUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.scope = scope;
        this.grantType = grantType;
        this.restAssuredConfig = restAssuredConfig;
    }

    @Override
    public RequestSpecification apply(RequestSpecification spec) {
        return spec.header("Authorization", "Bearer " + getAccessToken());
    }

    @Override
    public AuthType type() { return AuthType.OAUTH2; }

    private synchronized String getAccessToken() {
        if (cachedToken != null && Instant.now().isBefore(tokenExpiry)) {
            return cachedToken;
        }

        LOG.info("Fetching OAuth2 token from {}", tokenUrl);
        RequestSpecification tokenRequest = RestAssured.given()
                .config(restAssuredConfig)
                .contentType("application/x-www-form-urlencoded")
                .formParam("grant_type", grantType)
                .formParam("client_id", clientId)
                .formParam("client_secret", clientSecret);
        if (scope != null && !scope.isBlank()) {
            tokenRequest.formParam("scope", scope);
        }
        Response response = tokenRequest.post(tokenUrl);

        if (response.statusCode() != 200) {
            throw new IllegalStateException("OAuth2 token request to " + tokenUrl
                    + " failed with status " + response.statusCode());
        }

        cachedToken = response.jsonPath().getString("access_token");
        if (cachedToken == null) {
            throw new IllegalStateException("OAuth2 token response from " + tokenUrl + " has no access_token");
        }
        Integer expiresIn = response.jsonPath().get("expires_in");
        int lifetime = expiresIn != null ? expiresIn : DEFAULT_EXPIRES_IN_SECONDS;
        tokenExpiry = Instant.now().plusSeconds(Math.max(0, lifetime - EXPIRY_BUFFER_SECONDS));
        return cachedToken;
    }
}
