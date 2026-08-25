package com.smbc.raft.core.db;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads and executes named SQL scripts stored under {@code src/test/data}.
 * <p>
 * {@link #prepareQueryFromFile(String, List)} reads a "base" SQL template (one or more
 * {@code UNION}-separated SELECT blocks), and for each block:
 * <ol>
 *     <li>keeps only the {@code "Alias"=expression} SELECT columns whose alias is one of the
 *     keys present in the supplied {@code params} rows;</li>
 *     <li>replaces the block's {@code --FILTER_CRITERIA--\n{ Key = Expr ... }} section with a
 *     concrete {@code AND (...)} clause built from the distinct combinations of values found in
 *     {@code params} for the keys named in that mapping.</li>
 * </ol>
 */
public class SQLManager {

    private static final Pattern COLUMN_PATTERN = Pattern.compile("^\\s*\"([^\"]+)\"\\s*=\\s*(.+?),?\\s*$");
    private static final Pattern FILTER_ENTRY_PATTERN = Pattern.compile("^\\s*([^=]+?)\\s*=\\s*(.+?)\\s*$");

    public String loadScript(String scriptName) {
        try {
            return new String(Files.readAllBytes(Path.of(scriptName)), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Unable to load SQL script: " + scriptName, e);
        }
    }

    public void execute(String sql) {
        // Execution is delegated to DataBaseManager, which owns the live JDBC connection.
    }

    /**
     * Reads the SQL template at {@code templatePath} and resolves it against {@code params}.
     */
    public String prepareQueryFromFile(String templatePath, List<Map<String, String>> params) {
        String template;
        try {
            template = new String(Files.readAllBytes(Path.of(templatePath)), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Unable to read SQL template: " + templatePath, e);
        }
        return prepareQuery(template, params);
    }

    String prepareQuery(String template, List<Map<String, String>> params) {
        Set<String> allowedColumns = params.isEmpty() ? Set.of() : new LinkedHashSet<>(params.get(0).keySet());

        String[] blocks = template.split("\\n\\s*\\n\\s*UNION\\s*\\n\\s*\\n");
        List<String> renderedBlocks = new ArrayList<>();
        for (String block : blocks) {
            renderedBlocks.add(renderBlock(block, allowedColumns, params));
        }
        return String.join("\n\nUNION\n\n", renderedBlocks);
    }

    private String renderBlock(String block, Set<String> allowedColumns, List<Map<String, String>> params) {
        String[] lines = block.split("\n", -1);

        int fromIdx = -1;
        int filterMarkerIdx = -1;
        int braceOpenIdx = -1;
        int braceCloseIdx = -1;
        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (fromIdx == -1 && trimmed.startsWith("FROM")) {
                fromIdx = i;
            }
            if (trimmed.equals("--FILTER_CRITERIA--")) {
                filterMarkerIdx = i;
            }
            if (filterMarkerIdx != -1 && braceOpenIdx == -1 && trimmed.equals("{")) {
                braceOpenIdx = i;
            }
            if (braceOpenIdx != -1 && braceCloseIdx == -1 && i > braceOpenIdx && trimmed.equals("}")) {
                braceCloseIdx = i;
            }
        }

        // ---- SELECT column pruning ----
        List<String> keptColumns = new ArrayList<>();
        for (int i = 1; i < fromIdx; i++) {
            if (lines[i].trim().isEmpty()) {
                continue;
            }
            Matcher m = COLUMN_PATTERN.matcher(lines[i]);
            if (!m.matches()) {
                continue;
            }
            String alias = m.group(1);
            String expr = m.group(2);
            if (allowedColumns.contains(alias)) {
                boolean spaced = lines[i].trim().startsWith("\"" + alias + "\" ");
                keptColumns.add("\"" + alias + "\"" + (spaced ? " = " : "=") + expr);
            }
        }
        StringBuilder select = new StringBuilder("SELECT\n");
        for (int i = 0; i < keptColumns.size(); i++) {
            select.append(keptColumns.get(i));
            if (i < keptColumns.size() - 1) {
                select.append(",");
            }
            select.append("\n");
        }

        // ---- FROM ... WHERE 1=1 section, preserved verbatim ----
        StringBuilder from = new StringBuilder();
        int fromEnd = (filterMarkerIdx == -1 ? lines.length : filterMarkerIdx);
        for (int i = fromIdx; i < fromEnd; i++) {
            if (i == fromEnd - 1 && lines[i].trim().isEmpty()) {
                continue;
            }
            from.append(lines[i]);
            if (i < fromEnd - 1) {
                from.append("\n");
            }
        }

        // ---- Filter criteria mapping: "Key = Expr" per line inside { } ----
        LinkedHashMap<String, String> filterMapping = new LinkedHashMap<>();
        if (braceOpenIdx != -1 && braceCloseIdx != -1) {
            for (int i = braceOpenIdx + 1; i < braceCloseIdx; i++) {
                if (lines[i].trim().isEmpty()) {
                    continue;
                }
                Matcher m = FILTER_ENTRY_PATTERN.matcher(lines[i]);
                if (m.matches()) {
                    filterMapping.put(m.group(1).trim(), m.group(2).trim());
                }
            }
        }

        String filterClause = buildFilterClause(filterMapping, params);

        return select + from + (filterClause.isEmpty() ? "" : "\n" + filterClause);
    }

    private String buildFilterClause(Map<String, String> filterMapping, List<Map<String, String>> params) {
        if (filterMapping.isEmpty()) {
            return "";
        }

        List<List<Map.Entry<String, String>>> distinctTuples = new ArrayList<>();
        List<String> seenKeys = new ArrayList<>();

        for (Map<String, String> row : params) {
            List<Map.Entry<String, String>> tuple = new ArrayList<>();
            for (Map.Entry<String, String> mapping : filterMapping.entrySet()) {
                String value = row.get(mapping.getKey());
                if (value != null) {
                    tuple.add(Map.entry(mapping.getValue(), value));
                }
            }
            String tupleKey = tuple.toString();
            if (!seenKeys.contains(tupleKey)) {
                seenKeys.add(tupleKey);
                distinctTuples.add(tuple);
            }
        }

        List<String> conditions = new ArrayList<>();
        for (List<Map.Entry<String, String>> tuple : distinctTuples) {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<String, String> entry : tuple) {
                parts.add(entry.getKey() + "='" + entry.getValue() + "'");
            }
            conditions.add("    (" + String.join(" AND ", parts) + ")");
        }

        return "AND\n(\n" + String.join(" OR\n", conditions) + "\n)";
    }
}
