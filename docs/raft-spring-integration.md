# RAFT Core – Spring & Cucumber Integration for Consumer Applications

## 1. Problem

RAFT Core `1.2-SNAPSHOT` added a dependency on the RAFT REST API framework
(`raft-restapi-framework`). That library brings Spring and `cucumber-spring` onto every
consumer's classpath. Two consumer applications broke without any change on their side:

| Application | Error | Cause |
|---|---|---|
| Payment | `CucumberBackendException: Please annotate a glue class with some context configuration` | `cucumber-spring` on the classpath switches Cucumber to the Spring object factory, which needs exactly one `@CucumberContextConfiguration` class in the glue. Payment has none. |
| GOCC | `package jakarta.annotation does not exist`, `package org.springframework.boot.test.context does not exist` | GOCC has its own `CucumberSpringConfig` using `@SpringBootTest` and `@PostConstruct`. It got those libraries indirectly through RAFT; the new API framework no longer passes them on. |

Both are the same underlying issue: **RAFT changed which libraries it brings to consumers, and
consumers depended on that.**

## 2. Goal

One fix inside RAFT that works for Payment, GOCC and any future application,
**without changes in consumer applications**.

## 3. Solution

RAFT Core behaves like a test "starter": it provides the complete Cucumber + Spring test stack
and a default Spring context.

### 3.1 RAFT Core ships a default Spring context

Two classes, because Cucumber rejects glue classes that carry Spring stereotype annotations
(`@Configuration` / `@Component`).

`src/main/java/com/smbc/raft/steps/config/RaftCucumberSpringConfiguration.java` (glue package)

```java
@CucumberContextConfiguration
@SpringBootTest(classes = RaftSpringTestConfiguration.class,
                webEnvironment = SpringBootTest.WebEnvironment.NONE,
                properties = "spring.main.lazy-initialization=true")
public class RaftCucumberSpringConfiguration {
}
```

`src/main/java/com/smbc/raft/spring/RaftSpringTestConfiguration.java` (outside the glue)

```java
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@ComponentScan(basePackages = "com.smbc.raft.config")
public class RaftSpringTestConfiguration {
}
```

| Element | Purpose |
|---|---|
| Package `com.smbc.raft.steps.config` | Every application that uses RAFT steps already has `com.smbc.raft.steps` in its glue. Cucumber scans sub-packages inside jars too, so the marker class is found automatically. |
| `@CucumberContextConfiguration` | Satisfies the Spring object factory (fixes the Payment error). |
| Spring setup in `com.smbc.raft.spring` | Kept out of the glue so Cucumber never registers it; loaded only through `@SpringBootTest(classes = ...)`. |
| `@EnableAutoConfiguration` | Loads every RAFT module that registers itself (the REST API framework today, future modules later) without changing this class. |
| `spring.main.lazy-initialization=true` | API objects are created only when a step uses them. Applications that do not use the API pay almost nothing and see no side effects. |
| `@ComponentScan("com.smbc.raft.config")` | Extension point: an application adds its own beans by placing a `@Configuration` class in this package. |
| `WebEnvironment.NONE` | No web server is started for a test run. |

### 3.2 RAFT Core provides the test libraries

```xml
<!-- dependencyManagement: aligns all Spring versions with the API framework -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-dependencies</artifactId>
    <version>${spring-boot.version}</version>
    <type>pom</type>
    <scope>import</scope>
</dependency>

<!-- dependencies -->
<dependency><groupId>io.cucumber</groupId><artifactId>cucumber-spring</artifactId></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-test</artifactId></dependency>
<dependency><groupId>org.springframework</groupId><artifactId>spring-test</artifactId></dependency>
<dependency><groupId>jakarta.annotation</groupId><artifactId>jakarta.annotation-api</artifactId></dependency>
```

These are needed by the shipped configuration and restore what GOCC's own configuration
compiles against (fixes the GOCC error).

### 3.3 RAFT Core compiles with Java 17

Spring Boot 4 requires Java 17. Consumer applications and Bamboo agents must run JDK 17+.

### 3.4 Clean-up in the REST API framework

| Change | Reason |
|---|---|
| Remove `RestAssured.baseURI = ...` in `RestClientConfig` | Changes a JVM-wide global; affects consumers' own RestAssured calls. Base URI is already set on the request spec. |
| Remove the `@Bean scenarioContext()` method in `RaftFrameworkAutoConfiguration` | Duplicates the scenario-scoped `@Component`; a singleton copy would leak state between scenarios. |
| Optional: replace `@ComponentScan` in the auto-configuration with explicit `@Bean`s | Spring Boot guidance; avoids loading classes unpredictably. |

## 4. How it works at runtime

```
Runner (glue includes com.smbc.raft.steps)
  → Cucumber finds RaftCucumberSpringConfiguration inside the raft-core jar
  → one Spring context starts for the whole run (lazy: no API objects yet)
  → per scenario: step classes and ScenarioContext are created fresh, then discarded
  → first step that @Autowires RestApiClient → client is created with the app's raft.* config
```

## 5. Rules for consumer applications

| Situation | What to do |
|---|---|
| Uses RAFT steps, no Spring config of its own (e.g. Payment) | Nothing. |
| Has its own `@CucumberContextConfiguration` and does **not** use RAFT steps (e.g. GOCC) | Nothing. RAFT's config is not in its glue, so there is no conflict. |
| Has its own config **and** wants RAFT steps | Delete its own `@CucumberContextConfiguration`; move custom beans to a `@Configuration` class under `com.smbc.raft.config`. Cucumber allows only one context configuration per run. |
| Wants to start using the REST API | Add `raft.*` properties (e.g. `raft.base-url`, `raft.auth.type`) to its environment yml, then `@Autowired RestApiClient` in a step. No pom or runner change. |
| Wants to replace a RAFT bean (e.g. `AuthStrategy`) | Declare its own bean of that type; RAFT beans are `@ConditionalOnMissingBean`. |

## 6. Impact and trade-offs

| Area | Impact |
|---|---|
| Startup | One Spring context per run: a few seconds, not per scenario. |
| Step classes | Created by Spring. No-arg constructors work as before; a class with several constructors needs `@Autowired` on one. |
| Error timing | With lazy initialization, an API configuration mistake surfaces in the first scenario that uses the API, not at startup. |
| Coupling | Every consumer now gets Spring on the test classpath, even if it does not use the API. Accepted for now; see section 8. |

## 7. Verification before publishing

1. `mvn clean install` RAFT Core locally (Java 17).
2. Run Payment `RunCucumberTest` and GOCC `ApiRunnerTest` unchanged against the local jar.
3. Search all consumer repositories for:
   - `@CucumberContextConfiguration`: must not exist in apps whose glue includes `com.smbc.raft.steps`.
   - Runners without `com.smbc.raft.steps` in glue that rely on RAFT steps.
4. Confirm RAFT step classes have a single (or no-arg) constructor.
5. Publish through the pipeline with a fixed version (e.g. `1.2.<build>`), not a SNAPSHOT.
   Consumers pinning a version would have seen this as a deliberate upgrade instead of a
   silent break.

## 8. Long-term direction (2.0)

Publish the REST API capability as a separate, opt-in artifact (`com.smbc.raft:raft-api`)
so applications that do not need it get no Spring at all. This is the cleanest library design,
but requires applications using the API to add one dependency, so it belongs in a planned
major version rather than this fix.
