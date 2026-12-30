package com.smbc.raft.core.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smbc.raft.core.api.auth.AuthStrategy;
import com.smbc.raft.core.api.auth.AuthStrategyFactory;
import com.smbc.raft.core.reporting.api.RaftApiReportFilter;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.LogConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.config.SSLConfig;
import io.restassured.filter.log.LogDetail;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

import static io.restassured.RestAssured.given;

/**
 * Default {@link RestApiClient}. Every request starts from a per-service base spec
 * (base URL, timeouts, SSL, proxy, default headers), then has auth applied and is
 * retried on the configured status codes.
 */
public class RestApiClientImpl implements RestApiClient {

    private static final Logger LOG = LoggerFactory.getLogger(RestApiClientImpl.class);
    private static final String[] SENSITIVE_HEADERS = {"Authorization", "X-Api-Key", "Cookie", "Set-Cookie"};

    private final ApiConfig config;
    private final RequestSpecification baseSpec;
    private final AuthStrategy authStrategy;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public RestApiClientImpl(ApiConfig config) {
        this.config = config;
        RestAssuredConfig restAssuredConfig = buildRestAssuredConfig(config);
        this.baseSpec = buildBaseSpec(config, restAssuredConfig);
        this.authStrategy = AuthStrategyFactory.create(config, restAssuredConfig);
        LOG.info("API '{}' configured: base-url={} auth={}", config.getService(), config.getBaseUrl(), authStrategy.type());
    }

    @Override
    public Response send(String method, String path, Object body,
                         Map<String, String> headers, Map<String, ?> queryParams) {
        String payload = serialize(body);
        Response response = null;
        for (int attempt = 1; attempt <= config.getRetryMaxAttempts(); attempt++) {
            RequestSpecification spec = authStrategy.apply(given().spec(baseSpec));
            if (headers != null && !headers.isEmpty()) {
                spec.headers(headers);
            }
            if (queryParams != null && !queryParams.isEmpty()) {
                spec.queryParams(queryParams);
            }
            if (payload != null) {
                spec.body(payload);
            }
            response = spec.request(method.toUpperCase(), path);
            LOG.info("{} {} -> {} (attempt {}/{})", method.toUpperCase(), path, response.statusCode(),
                    attempt, config.getRetryMaxAttempts());
            if (!config.getRetryOnStatus().contains(response.statusCode())) {
                break;
            }
            if (attempt < config.getRetryMaxAttempts()) {
                sleep(config.getRetryDelayMs());
            }
        }
        return response;
    }

    private String serialize(Object body) {
        if (body == null || body instanceof String) {
            return (String) body;
        }
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to serialise request body for API '" + config.getService() + "'", e);
        }
    }

    private static RequestSpecification buildBaseSpec(ApiConfig config, RestAssuredConfig restAssuredConfig) {
        RequestSpecBuilder builder = new RequestSpecBuilder()
                .setConfig(restAssuredConfig)
                .setBaseUri(config.getBaseUrl())
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .addHeaders(config.getHeaders())
                // Logs each request/response, retries included, to the running Cucumber step
                .addFilter(new RaftApiReportFilter());
        if (config.isLogging()) {
            builder.log(LogDetail.ALL);
        }
        if (config.getProxyHost() != null) {
            builder.setProxy(config.getProxyHost(), config.getProxyPort());
        }
        return builder.build();
    }

    private static RestAssuredConfig buildRestAssuredConfig(ApiConfig config) {
        RestAssuredConfig restAssuredConfig = RestAssuredConfig.config()
                .httpClient(HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", config.getConnectTimeoutMs())
                        .setParam("http.socket.timeout", config.getReadTimeoutMs()))
                .logConfig(LogConfig.logConfig().blacklistHeader(SENSITIVE_HEADERS[0], SENSITIVE_HEADERS));
        if (config.isRelaxedSsl()) {
            LOG.warn("SSL certificate verification is DISABLED for API '{}'", config.getService());
            restAssuredConfig = restAssuredConfig.sslConfig(SSLConfig.sslConfig().relaxedHTTPSValidation());
        }
        return restAssuredConfig;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to retry", e);
        }
    }
}
