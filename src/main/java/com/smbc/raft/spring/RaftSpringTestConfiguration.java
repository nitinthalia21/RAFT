package com.smbc.raft.spring;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Spring setup for RAFT test runs.
 *
 * <ul>
 *   <li>Auto-configuration loads RAFT modules such as the REST API framework.</li>
 *   <li>Consumers add their own beans via a {@code @Configuration} class under
 *       {@code com.smbc.raft.config}.</li>
 * </ul>
 *
 * <p>Deliberately outside {@code com.smbc.raft.steps} so Cucumber never treats it as glue.</p>
 */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@ComponentScan(basePackages = "com.smbc.raft.config")
public class RaftSpringTestConfiguration {
}
