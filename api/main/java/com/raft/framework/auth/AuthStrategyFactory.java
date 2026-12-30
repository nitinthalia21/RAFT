package com.raft.framework.auth;

import com.raft.framework.config.RaftProperties;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class AuthStrategyFactory {

    private AuthStrategyFactory() {}

    public static AuthStrategy create(RaftProperties props) {
        RaftProperties.Auth auth = props.getAuth();
        return switch (auth.getType()) {
            case BASIC -> new BasicAuthStrategy(auth.getUsername(), auth.getPassword());
            case BEARER -> new BearerAuthStrategy(auth.getToken());
            case API_KEY -> new ApiKeyAuthStrategy(auth.getApiKeyHeader(), auth.getToken());
            case OAUTH2 -> new OAuth2AuthStrategy(
                    auth.getTokenUrl(), auth.getClientId(),
                    auth.getClientSecret(), auth.getScope(), auth.getGrantType());
            case NONE -> new NoAuthStrategy();
        };
    }
}
