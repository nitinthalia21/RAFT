package com.smbc.raft.steps.config;

import com.smbc.raft.spring.RaftSpringTestConfiguration;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Cucumber entry point for the Spring context of every test run that uses RAFT Core.
 *
 * <p>Lives in the {@code com.smbc.raft.steps} glue package, so any application that lists
 * {@code com.smbc.raft.steps} in its glue picks it up automatically.</p>
 *
 * <p>Must NOT carry Spring stereotype annotations ({@code @Configuration}/{@code @Component}):
 * Cucumber rejects them on glue classes. The Spring setup lives in
 * {@link RaftSpringTestConfiguration}.</p>
 *
 * <p>Consumers must not declare their own {@code @CucumberContextConfiguration} when their glue
 * includes {@code com.smbc.raft.steps}: Cucumber allows only one per run.</p>
 */
@CucumberContextConfiguration
@SpringBootTest(classes = RaftSpringTestConfiguration.class,
                webEnvironment = SpringBootTest.WebEnvironment.NONE,
                properties = "spring.main.lazy-initialization=true")
public class RaftCucumberSpringConfiguration {
}
