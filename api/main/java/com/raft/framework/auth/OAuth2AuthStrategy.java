package com.raft.framework.auth;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;

@Slf4j
@RequiredArgsConstructor
public class OAuth2AuthStrategy implements AuthStrategy {

    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private final String scope;
    private final String grantType;

    private String cachedToken;
    private Instant tokenExpiry = Instant.MIN;

    @Override
    public RequestSpecification apply(RequestSpecification spec) {
        String token = getAccessToken();
        log.debug("[RAFT] Applying OAuth2 bearer token");
        return spec.header("Authorization", "Bearer " + token);
    }

    @Override
    public String type() { return "OAUTH2"; }

    private synchronized String getAccessToken() {
        if (cachedToken != null && Instant.now().isBefore(tokenExpiry)) {
            return cachedToken;
        }

        log.info("[RAFT] Fetching OAuth2 token from {}", tokenUrl);
        Response response = RestAssured.given()
                .contentType("application/x-www-form-urlencoded")
                .formParam("grant_type", grantType)
                .formParam("client_id", clientId)
                .formParam("client_secret", clientSecret)
                .formParam("scope", scope)
                .post(tokenUrl);

        if (response.statusCode() != 200) {
            throw new IllegalStateException(
                    "[RAFT] OAuth2 token request failed with status " + response.statusCode());
        }

        cachedToken = response.jsonPath().getString("access_token");
        int expiresIn = response.jsonPath().getInt("expires_in");
        tokenExpiry = Instant.now().plusSeconds(expiresIn - 30); // 30s buffer
        return cachedToken;
    }
}
