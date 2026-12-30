package com.smbc.raft.core.api.auth;

import com.smbc.raft.core.api.ApiConfig;
import io.restassured.config.RestAssuredConfig;

public final class AuthStrategyFactory {

    private AuthStrategyFactory() {}

    public static AuthStrategy create(ApiConfig config, RestAssuredConfig restAssuredConfig) {
        return switch (config.getAuthType()) {
            case BASIC -> new BasicAuthStrategy(config.getUsername(), config.getPassword());
            case BEARER -> new BearerAuthStrategy(config.getToken());
            case API_KEY -> new ApiKeyAuthStrategy(config.getApiKeyHeader(), config.getToken());
            case OAUTH2 -> new OAuth2AuthStrategy(
                    config.getTokenUrl(), config.getClientId(), config.getClientSecret(),
                    config.getScope(), config.getGrantType(), restAssuredConfig);
            case NONE -> new NoAuthStrategy();
        };
    }
}
