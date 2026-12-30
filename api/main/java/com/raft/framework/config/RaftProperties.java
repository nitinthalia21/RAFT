package com.raft.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuration properties for the RAFT REST API framework.
 * Bound from the {@code raft} prefix in application/environment YAML.
 */
@Data
@ConfigurationProperties(prefix = "raft")
public class RaftProperties {

    /** Active environment name (dev | staging | prod | ...).  Can also be set via -Draft.env. */
    private String env = "dev";

    /** Root URL for the system under test. */
    private String baseUrl = "http://localhost:8080";

    /** HTTP timeout settings. */
    private Timeout timeout = new Timeout();

    /** Authentication settings. */
    private Auth auth = new Auth();

    /** Retry / polling settings. */
    private Retry retry = new Retry();

    /** Default headers added to every request. */
    private Map<String, String> headers = new HashMap<>();

    /** Logging settings. */
    private Logging logging = new Logging();

    /** SSL/TLS settings. */
    private Ssl ssl = new Ssl();

    /** Proxy settings. */
    private Proxy proxy = new Proxy();

    /** Mock server settings (WireMock). */
    private Mock mock = new Mock();

    // — Nested config objects ——————————————————————————————————————————

    @Data
    public static class Timeout {
        /** Connection timeout in milliseconds. */
        private int connect = 5_000;
        /** Read timeout in milliseconds. */
        private int read = 30_000;
        /** Write timeout in milliseconds. */
        private int write = 30_000;
    }

    @Data
    public static class Auth {
        /**
         * Authentication strategy: NONE | BASIC | BEARER | API_KEY | OAUTH2.
         */
        private AuthType type = AuthType.NONE;

        // BASIC
        private String username;
        private String password;

        // BEARER / API_KEY
        private String token;

        // API_KEY
        private String apiKeyHeader = "X-Api-Key";

        // OAUTH2
        private String tokenUrl;
        private String clientId;
        private String clientSecret;
        private String scope;
        private String grantType = "client_credentials";
    }

    public enum AuthType { NONE, BASIC, BEARER, API_KEY, OAUTH2 }

    @Data
    public static class Retry {
        /** Maximum number of retry attempts on transient failures. */
        private int maxAttempts = 1;
        /** Delay between retries in milliseconds. */
        private long delayMs = 500;
        /** HTTP status codes that should trigger a retry. */
        private int[] retryOnStatus = {503, 429};
    }

    @Data
    public static class Logging {
        /** Log request / response bodies. */
        private boolean enabled = true;
        /** Mask sensitive header values in logs. */
        private boolean maskSensitiveData = true;
        /** Header names whose values will be masked. */
        private String[] sensitiveHeaders = {"Authorization", "X-Api-Key", "Cookie"};
    }

    @Data
    public static class Ssl {
        /** Disable SSL certificate verification (useful for self-signed certs in dev). */
        private boolean relaxed = false;
        /** Path to a custom truststore. */
        private String trustStorePath;
        private String trustStorePassword;
    }

    @Data
    public static class Proxy {
        private String host;
        private int port = 8080;
        private String username;
        private String password;
    }

    @Data
    public static class Mock {
        /** Enable WireMock mock server. When true, base-url is overridden to point at WireMock. */
        private boolean enabled = false;
        /** WireMock server port. Use 0 for a random available port. */
        private int port = 0;
        /** Path to WireMock stub mappings directory (classpath-relative). */
        private String stubsPath = "wiremock";
    }
}
