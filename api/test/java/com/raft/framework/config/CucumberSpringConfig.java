package com.raft.framework.config;

import com.raft.framework.mock.WireMockManager;
import io.cucumber.spring.CucumberContextConfiguration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;

/**
 * Bridges Cucumber with Spring Boot so all step definitions
 * can use {@code @Autowired} injection.
 *
 * <p>If {@code raft.mock.enabled=true}, WireMock is started automatically
 * and {@code raft.base-url} is overridden to the WireMock server address.</p>
 */
@Slf4j
@CucumberContextConfiguration
@SpringBootTest(classes = {
        com.raft.framework.RaftFrameworkAutoConfiguration.class,
        CucumberSpringConfig.class
})
public class CucumberSpringConfig implements InitializingBean, DisposableBean {

    @Autowired
    private RaftProperties raftProperties;

    private final WireMockManager wireMockManager = new WireMockManager();

    @Bean
    public WireMockManager wireMockManager() {
        return wireMockManager;
    }

    @Override
    public void afterPropertiesSet() {
        if (raftProperties.getMock().isEnabled()) {
            wireMockManager.start(raftProperties);
            log.info("[RAFT] Mock mode ON → WireMock on port {}", wireMockManager.port());
        } else {
            log.info("[RAFT] Mock mode OFF → targeting real API at {}", raftProperties.getBaseUrl());
        }
    }

    @Override
    public void destroy() { wireMockManager.stop(); }
}
