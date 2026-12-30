package com.smbc.raft.core.api;

import com.smbc.raft.core.api.auth.AuthType;
import com.smbc.raft.core.config.RunConfig;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Connection settings for one REST service, read from the environment config
 * ({@code Config/env/<env>.xml}) under {@code Api.<service>}, e.g.
 *
 * <pre>{@code
 * <Api>
 *     <Orders>
 *         <BaseUrl>https://orders-qa.example.com</BaseUrl>
 *         <ConnectTimeoutMs>5000</ConnectTimeoutMs>
 *         <ReadTimeoutMs>30000</ReadTimeoutMs>
 *         <RelaxedSsl>false</RelaxedSsl>
 *         <Logging>true</Logging>
 *         <Headers>X-Client=raft;X-Region=EMEA</Headers>
 *         <Auth>
 *             <Type>OAUTH2</Type>                     <!-- NONE | BASIC | BEARER | API_KEY | OAUTH2 -->
 *             <Username/> <Password/>                 <!-- BASIC -->
 *             <Token>${env:ORDERS_TOKEN}</Token>      <!-- BEARER / API_KEY -->
 *             <ApiKeyHeader>X-Api-Key</ApiKeyHeader>  <!-- API_KEY -->
 *             <TokenUrl/> <ClientId/> <ClientSecret/> <Scope/> <GrantType/>  <!-- OAUTH2 -->
 *         </Auth>
 *         <Proxy><Host/><Port>8080</Port></Proxy>
 *         <Retry><MaxAttempts>1</MaxAttempts><DelayMs>500</DelayMs><OnStatus>503,429</OnStatus></Retry>
 *     </Orders>
 * </Api>
 * }</pre>
 *
 * Secrets should be referenced as {@code ${env:VAR}} rather than stored in the file.
 * Only {@code BaseUrl} is mandatory.
 */
public class ApiConfig {

    private final String service;
    private final String baseUrl;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final boolean relaxedSsl;
    private final boolean logging;
    private final Map<String, String> headers;

    private final AuthType authType;
    private final String username;
    private final String password;
    private final String token;
    private final String apiKeyHeader;
    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private final String scope;
    private final String grantType;

    private final String proxyHost;
    private final int proxyPort;

    private final int retryMaxAttempts;
    private final long retryDelayMs;
    private final Set<Integer> retryOnStatus;

    /** Loads the settings of {@code service} from the active {@link RunConfig}. */
    public static ApiConfig load(String service) {
        return from(service, RunConfig.getInstance()::getProperty);
    }

    /**
     * Builds the settings of {@code service} from any key lookup, where keys are
     * {@code Api.<service>.<setting>} (e.g. {@code Api.Orders.BaseUrl}).
     */
    public static ApiConfig from(String service, Function<String, String> lookup) {
        return new ApiConfig(service, key -> blankToNull(lookup.apply("Api." + service + "." + key)));
    }

    private ApiConfig(String service, Function<String, String> setting) {
        this.service = service;
        this.baseUrl = setting.apply("BaseUrl");
        if (baseUrl == null) {
            throw new IllegalArgumentException("No BaseUrl configured for API '" + service
                    + "' (expected Api." + service + ".BaseUrl in the environment config)");
        }
        this.connectTimeoutMs = intValue(setting.apply("ConnectTimeoutMs"), 5_000);
        this.readTimeoutMs = intValue(setting.apply("ReadTimeoutMs"), 30_000);
        this.relaxedSsl = Boolean.parseBoolean(setting.apply("RelaxedSsl"));
        this.logging = setting.apply("Logging") == null || Boolean.parseBoolean(setting.apply("Logging"));
        this.headers = parseHeaders(setting.apply("Headers"));

        String type = setting.apply("Auth.Type");
        this.authType = type == null ? AuthType.NONE : AuthType.valueOf(type.trim().toUpperCase());
        this.username = setting.apply("Auth.Username");
        this.password = setting.apply("Auth.Password");
        this.token = setting.apply("Auth.Token");
        this.apiKeyHeader = valueOr(setting.apply("Auth.ApiKeyHeader"), "X-Api-Key");
        this.tokenUrl = setting.apply("Auth.TokenUrl");
        this.clientId = setting.apply("Auth.ClientId");
        this.clientSecret = setting.apply("Auth.ClientSecret");
        this.scope = setting.apply("Auth.Scope");
        this.grantType = valueOr(setting.apply("Auth.GrantType"), "client_credentials");

        this.proxyHost = setting.apply("Proxy.Host");
        this.proxyPort = intValue(setting.apply("Proxy.Port"), 8080);

        this.retryMaxAttempts = Math.max(1, intValue(setting.apply("Retry.MaxAttempts"), 1));
        this.retryDelayMs = intValue(setting.apply("Retry.DelayMs"), 500);
        String onStatus = valueOr(setting.apply("Retry.OnStatus"), "503,429");
        this.retryOnStatus = Arrays.stream(onStatus.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Integer::valueOf)
                .collect(Collectors.toUnmodifiableSet());
    }

    public String getService() { return service; }
    public String getBaseUrl() { return baseUrl; }
    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public int getReadTimeoutMs() { return readTimeoutMs; }
    public boolean isRelaxedSsl() { return relaxedSsl; }
    public boolean isLogging() { return logging; }
    public Map<String, String> getHeaders() { return headers; }
    public AuthType getAuthType() { return authType; }
    public String getUsername() { return username; }
    public String getPassword() { return password; }
    public String getToken() { return token; }
    public String getApiKeyHeader() { return apiKeyHeader; }
    public String getTokenUrl() { return tokenUrl; }
    public String getClientId() { return clientId; }
    public String getClientSecret() { return clientSecret; }
    public String getScope() { return scope; }
    public String getGrantType() { return grantType; }
    public String getProxyHost() { return proxyHost; }
    public int getProxyPort() { return proxyPort; }
    public int getRetryMaxAttempts() { return retryMaxAttempts; }
    public long getRetryDelayMs() { return retryDelayMs; }
    public Set<Integer> getRetryOnStatus() { return retryOnStatus; }

    /** Parses {@code Name=Value;Name2=Value2}. */
    private static Map<String, String> parseHeaders(String raw) {
        Map<String, String> parsed = new LinkedHashMap<>();
        if (raw == null) {
            return parsed;
        }
        for (String pair : raw.split(";")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                parsed.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
            }
        }
        return parsed;
    }

    private static int intValue(String value, int defaultValue) {
        return value == null ? defaultValue : Integer.parseInt(value.trim());
    }

    private static String valueOr(String value, String defaultValue) {
        return value == null ? defaultValue : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
