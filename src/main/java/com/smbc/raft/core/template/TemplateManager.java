package com.smbc.raft.core.template;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Generates output text by substituting {@code ${placeholder}} tokens in a template
 * string with values from a supplied map.
 */
public class TemplateManager {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\$\\{([^}]+)}");
    private static final TemplateManager INSTANCE = new TemplateManager();

    private TemplateManager() {
    }

    public static TemplateManager getInstance() {
        return INSTANCE;
    }

    /**
     * Replaces every {@code ${key}} placeholder in {@code template} with {@code values.get(key)}.
     * A placeholder with no matching value is left untouched.
     */
    public String process(Map<String, String> values, String template) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String replacement = values.getOrDefault(key, matcher.group(0));
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    public void generate(String templateName, Object data, String outputPath) {
        // TODO: load a named template from resources, process() it, and write to outputPath
    }
}
