package com.smbc.raft.core.xray;

import com.smbc.raft.core.config.RunConfig;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Publishes a Cucumber JSON report to Xray Cloud, creating or updating a Test Execution issue
 * so scenario pass/fail shows up in Jira without a manual status update.
 *
 * Scenarios are linked to Jira by tagging them with the Test issue key, e.g. {@code @RAFT-123}
 * above the {@code Scenario:} line - Xray matches on that tag during import.
 *
 * Configuration (RunConfig, i.e. Config/env/&lt;env&gt;.xml):
 *   Xray.ProjectKey          - required. Jira project the Test Execution is created under.
 *   Xray.ExecutionIssueType  - optional, defaults to "Test Execution".
 *   Xray.TestPlanKey         - optional. Associates the execution with an existing Test Plan.
 *
 * Credentials (never stored in the env XML): environment variables XRAY_CLIENT_ID /
 * XRAY_CLIENT_SECRET take precedence; RunConfig properties Xray.ClientId / Xray.ClientSecret
 * are the fallback for local runs. Xray.ClientId/Xray.ClientSecret come from Jira admin ->
 * Xray global settings -> API Keys.
 *
 * If no client id/secret is configured, {@link #publish} is a no-op - existing consumers that
 * haven't set up Xray are unaffected.
 */
public class XrayCloudClient {

    private static final Logger log = LoggerFactory.getLogger(XrayCloudClient.class);

    private static final String AUTH_URL = "https://xray.cloud.getxray.app/api/v2/authenticate";
    private static final String IMPORT_CUCUMBER_URL = "https://xray.cloud.getxray.app/api/v2/import/execution/cucumber/multipart";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public boolean isEnabled() {
        String clientId = credential("Xray.ClientId", "XRAY_CLIENT_ID");
        String clientSecret = credential("Xray.ClientSecret", "XRAY_CLIENT_SECRET");
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
    }

    /**
     * Authenticates against Xray Cloud and imports the given Cucumber JSON report.
     * Returns the created/updated Test Execution issue key, or null if Xray isn't configured
     * or the report file doesn't exist - failures are logged, never thrown, so a reporting
     * problem never fails the test run itself.
     */
    public String publish(Path cucumberJsonReport) {
        if (!isEnabled()) {
            log.info("Xray.ClientId / Xray.ClientSecret not configured - skipping Xray publish.");
            return null;
        }
        if (!Files.exists(cucumberJsonReport)) {
            log.warn("Cucumber JSON report not found at {} - skipping Xray publish. " +
                    "Make sure the runner writes it (cucumber.plugin=json:<path>).", cucumberJsonReport);
            return null;
        }
        try {
            String token = authenticate();
            String executionKey = importCucumberResults(token, cucumberJsonReport);
            log.info("Xray Test Execution published: {}", executionKey);
            return executionKey;
        } catch (Exception e) {
            log.error("Xray publish failed", e);
            return null;
        }
    }

    private String authenticate() throws IOException, InterruptedException {
        String payload = new JSONObject()
                .put("client_id", credential("Xray.ClientId", "XRAY_CLIENT_ID"))
                .put("client_secret", credential("Xray.ClientSecret", "XRAY_CLIENT_SECRET"))
                .toString();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(AUTH_URL))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new RuntimeException("Xray authenticate failed: HTTP " + response.statusCode() + " - " + response.body());
        }
        // Xray returns the bearer token as a bare, quoted JSON string - not an object.
        return response.body().replaceAll("^\"|\"$", "");
    }

    private String importCucumberResults(String token, Path cucumberJsonReport) throws IOException, InterruptedException {
        String boundary = "----RaftXray" + System.currentTimeMillis();
        byte[] resultsBytes = Files.readAllBytes(cucumberJsonReport);
        byte[] infoBytes = buildInfoJson().getBytes(StandardCharsets.UTF_8);

        byte[] body = multipartBody(boundary,
                new MultipartFile("results", "cucumber.json", "application/json", resultsBytes),
                new MultipartFile("info", "info.json", "application/json", infoBytes));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(IMPORT_CUCUMBER_URL))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new RuntimeException("Xray import failed: HTTP " + response.statusCode() + " - " + response.body());
        }

        JSONArray created = new JSONArray(response.body());
        return created.length() > 0 ? created.getJSONObject(0).optString("key", null) : null;
    }

    private String buildInfoJson() {
        JSONObject fields = new JSONObject()
                .put("project", new JSONObject().put("key", requireProperty("Xray.ProjectKey")))
                .put("summary", "RAFT automated execution - " + LocalDateTime.now())
                .put("issuetype", new JSONObject().put("name", optionalProperty("Xray.ExecutionIssueType", "Test Execution")));

        JSONObject info = new JSONObject().put("fields", fields);

        String testPlanKey = optionalProperty("Xray.TestPlanKey", null);
        if (testPlanKey != null && !testPlanKey.isBlank()) {
            info.put("xrayFields", new JSONObject().put("testPlanKey", testPlanKey));
        }
        return info.toString();
    }

    private String credential(String configKey, String envVar) {
        String fromEnv = System.getenv(envVar);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        return RunConfig.getInstance().getProperty(configKey);
    }

    private String requireProperty(String key) {
        String value = RunConfig.getInstance().getProperty(key);
        if (value == null || value.isBlank()) {
            throw new RuntimeException("Missing required config property: " + key);
        }
        return value;
    }

    private String optionalProperty(String key, String fallback) {
        String value = RunConfig.getInstance().getProperty(key);
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private static byte[] multipartBody(String boundary, MultipartFile... parts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (MultipartFile part : parts) {
            out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"" + part.fieldName() + "\"; filename=\"" + part.fileName() + "\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Type: " + part.contentType() + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(part.content());
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private record MultipartFile(String fieldName, String fileName, String contentType, byte[] content) {}
}
