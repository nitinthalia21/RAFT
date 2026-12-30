package com.raft.framework.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads environment-aware YAML configuration into Spring's property sources.
 *
 * <p>Resolves the active environment name from (in priority order):
 * system property {@code raft.env}, env-var {@code RAFT_ENV}, default {@code dev}.
 */
@Slf4j
public class EnvironmentConfig {

    private static final String DEFAULT_CONFIG = "raft-default.yml";
    private static final String ENV_CONFIG_PATTERN = "environments/%s.yml";
    private static final String SYSTEM_PROP_ENV = "raft.env";
    private static final String ENV_VAR_ENV = "RAFT_ENV";

    private EnvironmentConfig() {}

    /**
     * Resolves the active environment name from (in priority order):
     * system property {@code raft.env}, env-var {@code RAFT_ENV}, default {@code dev}.
     */
    public static String resolveActiveEnv() {
        String env = System.getProperty(SYSTEM_PROP_ENV);
        if (!StringUtils.hasText(env)) {
            env = System.getenv(ENV_VAR_ENV);
        }
        if (!StringUtils.hasText(env)) {
            env = "dev";
        }
        log.info("[RAFT] Active environment: {}", env);
        return env;
    }

    /**
     * Loads flat key-value pairs from the framework default config and the
     * active environment's YAML, then registers them in the provided
     * {@link MutablePropertySources}.
     */
    public static void applyTo(MutablePropertySources propertySources, String activeEnv) {
        Map<String, Object> merged = new LinkedHashMap<>();

        // 1. Framework defaults
        loadYaml(DEFAULT_CONFIG).forEach(merged::put);

        // 2. Environment-specific overrides
        String envFile = String.format(ENV_CONFIG_PATTERN, activeEnv);
        loadYaml(envFile).forEach(merged::put);

        propertySources.addLast(new MapPropertySource("raftEnvironmentConfig", merged));
        log.debug("[RAFT] Loaded {} config keys from YAML sources", merged.size());
    }

    // — private helpers ———————————————————————————————————————————————

    @SuppressWarnings("unchecked")
    private static Map<String, Object> loadYaml(String path) {
        Resource resource = new ClassPathResource(path);
        if (!resource.exists()) {
            log.debug("[RAFT] Config file not found on classpath, skipping: {}", path);
            return Map.of();
        }
        try (InputStream is = resource.getInputStream()) {
            ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());
            Map<String, Object> raw = yamlMapper.readValue(is, Map.class);
            if (raw == null) return Map.of();
            Map<String, Object> flat = new LinkedHashMap<>();
            flatten("", raw, flat);
            log.debug("[RAFT] Loaded config from {}: {} keys", path, flat.size());
            return flat;
        } catch (IOException e) {
            log.warn("[RAFT] Failed to load config from {}: {}", path, e.getMessage());
            return Map.of();
        }
    }

    /** Recursively flattens a nested map to dot-notation keys. */
    @SuppressWarnings("unchecked")
    private static void flatten(String prefix, Map<String, Object> map, Map<String, Object> result) {
        map.forEach((String key, Object value) -> {
            String fullKey = prefix.isEmpty() ? key : prefix + "." + key;
            if (value instanceof Map) {
                flatten(fullKey, (Map<String, Object>) value, result);
            } else {
                result.put(fullKey, value);
            }
        });
    }
}
