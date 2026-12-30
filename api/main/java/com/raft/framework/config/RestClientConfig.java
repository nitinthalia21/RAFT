package com.raft.framework.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.LogConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.config.SSLConfig;
import io.restassured.filter.log.LogDetail;
import io.restassured.specification.RequestSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * Builds pre-configured HTTP client components (RestTemplate, RestAssured spec, ObjectMapper).
 */
@Slf4j
@RequiredArgsConstructor
public class RestClientConfig {

    private final RaftProperties raftProperties;

    // — RestTemplate ——————————————————————————————————————————————————

    /**
     * Pre-configured {@link RestTemplate} with timeouts.
     * Auth headers are applied separately by the active {@link com.raft.framework.auth.AuthStrategy}.
     */
    public RestTemplate restTemplate() {
        Duration connectTimeout = Duration.ofMillis(raftProperties.getTimeout().getConnect());
        Duration readTimeout    = Duration.ofMillis(raftProperties.getTimeout().getRead());

        RestTemplate rt = new RestTemplateBuilder().baseUri(raftProperties.getBaseUrl())
                .connectTimeout(connectTimeout)
                .readTimeout(readTimeout)
                .build();

        log.info("[RAFT] RestTemplate configured for base-url={} connect={}ms read={}ms",
                raftProperties.getBaseUrl(),
                raftProperties.getTimeout().getConnect(),
                raftProperties.getTimeout().getRead());
        return rt;
    }

    // — RestAssured RequestSpec ———————————————————————————————————————

    /**
     * Base {@link RequestSpecification} shared by all Cucumber steps.
     * Consumers extend it per-test by calling {@code given().spec(baseSpec)}.
     */
    public RequestSpecification baseRequestSpec() {
        RestAssured.baseURI = raftProperties.getBaseUrl();

        RestAssuredConfig config = buildRestAssuredConfig();

        RequestSpecBuilder builder = new RequestSpecBuilder()
                .setConfig(config)
                .setBaseUri(raftProperties.getBaseUrl());

        // Default headers
        raftProperties.getHeaders().forEach(builder::addHeader);
        builder.addHeader("Content-Type", "application/json");
        builder.addHeader("Accept", "application/json");

        // Logging
        if (raftProperties.getLogging().isEnabled()) {
            builder.log(LogDetail.ALL);
        }

        // Proxy
        RaftProperties.Proxy proxy = raftProperties.getProxy();
        if (proxy.getHost() != null && !proxy.getHost().isBlank()) {
            builder.setProxy(proxy.getHost(), proxy.getPort());
            log.info("[RAFT] HTTP proxy configured: {}:{}", proxy.getHost(), proxy.getPort());
        }

        log.info("[RAFT] RestAssured base spec configured for {}", raftProperties.getBaseUrl());
        return builder.build();
    }

    // — Jackson ObjectMapper —————————————————————————————————————————

    /** Shared, pre-configured {@link ObjectMapper}. */
    public ObjectMapper objectMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);
    }

    // — private helpers ——————————————————————————————————————————————

    private RestAssuredConfig buildRestAssuredConfig() {
        HttpClientConfig httpClientConfig = HttpClientConfig.httpClientConfig()
                .setParam("http.connection.timeout", raftProperties.getTimeout().getConnect())
                .setParam("http.socket.timeout",     raftProperties.getTimeout().getRead());

        LogConfig logConfig = LogDetail.ALL.equals(LogDetail.ALL)
                ? LogConfig.logConfig().enableLoggingOfRequestAndResponseIfValidationFails(LogDetail.ALL)
                : LogConfig.logConfig();

        RestAssuredConfig config = RestAssuredConfig.newConfig()
                .httpClient(httpClientConfig)
                .logConfig(logConfig);

        // SSL – relaxed (dev) or strict (staging/prod)
        if (raftProperties.getSsl().isRelaxed()) {
            log.warn("[RAFT] SSL certificate verification is DISABLED. Do not use in production!");
            config = config.sslConfig(SSLConfig.sslConfig().relaxedHTTPSValidation());
        }

        return config;
    }
}
