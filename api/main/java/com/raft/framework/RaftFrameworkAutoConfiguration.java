package com.raft.framework;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raft.framework.auth.AuthStrategy;
import com.raft.framework.auth.AuthStrategyFactory;
import com.raft.framework.client.RestApiClient;
import com.raft.framework.client.RestApiClientImpl;
import com.raft.framework.config.EnvironmentConfig;
import com.raft.framework.config.RaftProperties;
import com.raft.framework.config.RestClientConfig;
import com.raft.framework.context.ScenarioContext;
import io.restassured.specification.RequestSpecification;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.web.client.RestTemplate;

/**
 * Spring Boot auto-configuration for the RAFT REST API framework.
 *
 * <p>Registers all core beans:
 * <ul>
 *   <li>{@link RestApiClient} – high level API client</li>
 *   <li>{@link ScenarioContext} – per-scenario state holder</li>
 * </ul>
 * </p>
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(RaftProperties.class)
@ComponentScan(basePackages = "com.raft.framework")
public class RaftFrameworkAutoConfiguration {

    // — Environment resolution ————————————————————————————————————————

    /**
     * Eagerly registers environment-specific YAML properties so that
     * {@link RaftProperties} picks them up during binding.
     */
    @Bean
    @ConditionalOnMissingBean(name = "raftEnvironmentInitializer")
    public Object raftEnvironmentInitializer(ConfigurableEnvironment environment) {
        String activeEnv = EnvironmentConfig.resolveActiveEnv();
        EnvironmentConfig.applyTo(environment.getPropertySources(), activeEnv);
        log.info("[RAFT] Framework initialised for environment: {}", activeEnv);
        return new Object(); // marker bean
    }

    // — HTTP client factories —————————————————————————————————————————

    @Bean
    @ConditionalOnMissingBean
    public RestClientConfig restClientConfig(RaftProperties raftProperties) {
        return new RestClientConfig(raftProperties);
    }

    @Bean
    @ConditionalOnMissingBean
    public RestTemplate raftRestTemplate(RestClientConfig restClientConfig) { return restClientConfig.restTemplate(); }

    @Bean(name = "raftBaseRequestSpec")
    @ConditionalOnMissingBean(name = "raftBaseRequestSpec")
    public RequestSpecification raftBaseRequestSpec(RestClientConfig restClientConfig) {
        return restClientConfig.baseRequestSpec();
    }

    @Bean
    @ConditionalOnMissingBean
    public ObjectMapper raftObjectMapper(RestClientConfig restClientConfig) { return restClientConfig.objectMapper(); }

    // — Auth ——————————————————————————————————————————————————————————

    @Bean
    @ConditionalOnMissingBean
    public AuthStrategy authStrategy(RaftProperties raftProperties) {
        AuthStrategy strategy = AuthStrategyFactory.create(raftProperties);
        log.info("[RAFT] Auth strategy: {}", raftProperties.getAuth().getType());
        return strategy;
    }

    // — High-level API client —————————————————————————————————————————

    @Bean
    @ConditionalOnMissingBean
    public RestApiClient restApiClient(RaftProperties raftProperties,
                                       RequestSpecification raftBaseRequestSpec,
                                       AuthStrategy authStrategy,
                                       ObjectMapper raftObjectMapper) {
        return new RestApiClientImpl(raftProperties, raftBaseRequestSpec, authStrategy, raftObjectMapper);
    }

    // — Scenario context ——————————————————————————————————————————————

    @Bean
    @ConditionalOnMissingBean
    public ScenarioContext scenarioContext() { return new ScenarioContext(); }
}
