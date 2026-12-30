package com.smbc.raft.core.reporting.config;

import com.smbc.raft.core.config.ProfileConfig;


import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Settings for RAFT reporting, kept in the profile config ({@code config/profile/<profile>.xml})
 * under {@code <Reporting>}, one section per report:
 * <pre>
 * &lt;Reporting&gt;
 *     &lt;Name&gt;RAFT Automation Report&lt;/Name&gt;
 *     &lt;OutputDir&gt;target/cucumber-reports&lt;/OutputDir&gt;
 *     &lt;JsonFile&gt;&lt;/JsonFile&gt;                          default &lt;OutputDir&gt;/cucumber.json, always written (Xray)
 *     &lt;Extent&gt;
 *         &lt;Enabled&gt;true&lt;/Enabled&gt;
 *         &lt;ScreenshotPolicy&gt;true&lt;/ScreenshotPolicy&gt;   true = screenshot of the step where the scenario failed
 *         &lt;ScreenshotPhases&gt;true&lt;/ScreenshotPhases&gt;   true = screenshot before and after every step
 *         &lt;Theme&gt;STANDARD&lt;/Theme&gt;                    STANDARD | DARK
 *         &lt;File&gt;ExtentReport.html&lt;/File&gt;             relative to OutputDir
 *         &lt;DocumentTitle&gt;&lt;/DocumentTitle&gt;              default Name
 *     &lt;/Extent&gt;
 *     &lt;Masterthought&gt;
 *         &lt;Enabled&gt;true&lt;/Enabled&gt;
 *         &lt;ScreenshotPolicy&gt;true&lt;/ScreenshotPolicy&gt;
 *         &lt;ScreenshotPhases&gt;false&lt;/ScreenshotPhases&gt;
 *         &lt;BuildNumber&gt;&lt;/BuildNumber&gt;
 *     &lt;/Masterthought&gt;
 *     &lt;Api&gt;
 *         &lt;Log&gt;true&lt;/Log&gt;                            log every API request/response to its step
 *         &lt;MaxBodyChars&gt;10000&lt;/MaxBodyChars&gt;
 *         &lt;MaskHeaders&gt;Authorization, X-Api-Key, Cookie, Set-Cookie, Proxy-Authorization&lt;/MaskHeaders&gt;
 *     &lt;/Api&gt;
 *     &lt;Xray&gt;&lt;Enabled&gt;true&lt;/Enabled&gt;&lt;/Xray&gt;           still a no-op until Xray credentials are set
 * &lt;/Reporting&gt;
 * </pre>
 * The runner class may pick the reports instead, as the plugin argument
 * {@code RaftReportPlugin:type=EXTENT} (EXTENT | MASTERTHOUGHT | BOTH | NONE); when it does, that
 * replaces both {@code <Enabled>} elements. Any element can also be given in the runner under the
 * same path in camel case (e.g. {@code extent.screenshotPhases=false}), which wins over the profile config.
 * Runner options are {@code name=value} pairs separated by {@code ;}. Anything set nowhere keeps
 * its default. Values are not case-sensitive. An unknown runner option or an invalid value stops
 * the run at start-up, naming the option and its profile element.
 * <p>
 * A screenshot is taken when any enabled report wants it; each report then shows only the ones its
 * own section asks for. The settings are immutable, so they are safe to read from parallel scenarios.
 */
public final class ReportConfig {

    /** Every runner option the plugin accepts. */
    public static final List<String> OPTIONS = List.of(
            "type", "name", "outputDir", "jsonFile",
            "extent.enabled", "extent.screenshotPolicy", "extent.screenshotPhases",
            "extent.theme", "extent.file", "extent.documentTitle",
            "masterthought.enabled", "masterthought.screenshotPolicy", "masterthought.screenshotPhases",
            "masterthought.buildNumber",
            "api.log", "api.maxBodyChars", "api.maskHeaders", "xray.enabled");

    private static final Set<String> OPTION_KEYS = OPTIONS.stream().map(String::toLowerCase).collect(Collectors.toUnmodifiableSet());
    private static final String DEFAULT_MASKED_HEADERS = "Authorization,X-Api-Key,Cookie,Set-Cookie,Proxy-Authorization";

    private static volatile ReportConfig current;

    private final String reportName;
    private final Path outputDir;
    private final Path jsonFile;

    private final boolean extentEnabled;
    private final ScreenshotSettings extentScreenshots;
    private final String extentTheme;
    private final Path extentFile;
    private final String extentDocumentTitle;

    private final boolean masterthoughtEnabled;
    private final ScreenshotSettings masterthoughtScreenshots;
    private final String masterthoughtBuildNumber;

    private final boolean apiLogEnabled;
    private final int apiMaxBodyChars;
    private final Set<String> apiMaskedHeaders;
    private final boolean xrayEnabled;

    /**
     * The settings of the running suite: those RaftReportPlugin was registered with, or the
     * profile config and defaults when the runner does not register the plugin.
     */
    public static ReportConfig get() {
        if (current == null) {
            synchronized (ReportConfig.class) {
                if (current == null) {
                    current = fromOptions(null);
                }
            }
        }
        return current;
    }

    /** Makes {@code config} the settings of the running suite; called by RaftReportPlugin. */
    public static void use(ReportConfig config) {
        current = config;
    }

    /**
     * The settings for the plugin argument {@code options} (e.g. {@code type=EXTENT}, may be null)
     * on top of the active profile config.
     */
    public static ReportConfig fromOptions(String options) {
        return fromOptions(options, profileConfig());
    }

    /** As {@link #fromOptions(String)}, with any lookup of profile elements such as {@code Reporting.Extent.Enabled}. */
    public static ReportConfig fromOptions(String options, Function<String, String> profile) {
        Map<String, String> runner = parseOptions(options);
        return new ReportConfig(key -> {
            String fromRunner = blankToNull(runner.get(key.toLowerCase()));
            return fromRunner != null ? fromRunner : profile.apply(profileKey(key));
        });
    }

    /**
     * The profile element of a runner option: {@code extent.screenshotPolicy} is
     * {@code Reporting.Extent.ScreenshotPolicy}, i.e. {@code <Reporting><Extent><ScreenshotPolicy>}.
     */
    public static String profileKey(String option) {
        StringBuilder key = new StringBuilder("Reporting");
        for (String part : option.split("\\.")) {
            key.append('.').append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return key.toString();
    }

    /** The active profile config; a project without one simply gets the defaults. */
    private static Function<String, String> profileConfig() {
        try {
            ProfileConfig profile = ProfileConfig.getInstance();
            return profile::getProperty;
        } catch (RuntimeException e) {
            return key -> null;
        }
    }

    private static Map<String, String> parseOptions(String options) {
        Map<String, String> values = new HashMap<>();
        if (options != null) {
            for (String option : options.split(";")) {
                if (option.isBlank()) {
                    continue;
                }
                int eq = option.indexOf('=');
                if (eq <= 0) {
                    throw new IllegalArgumentException("Invalid RaftReportPlugin option '" + option.trim()
                            + "' - expected name=value, e.g. type=EXTENT");
                }
                String key = option.substring(0, eq).trim().toLowerCase();
                if (!OPTION_KEYS.contains(key)) {
                    throw new IllegalArgumentException("Unknown RaftReportPlugin option '" + option.substring(0, eq).trim()
                            + "' - valid options are " + OPTIONS);
                }
                values.put(key, option.substring(eq + 1).trim());
            }
        }
        return values;
    }

    private ReportConfig(Function<String, String> lookup) {
        Function<String, String> setting = key -> blankToNull(lookup.apply(key));

        this.reportName = valueOr(setting.apply("name"), "RAFT Automation Report");
        this.outputDir = Path.of(valueOr(setting.apply("outputDir"), "target/cucumber-reports"));
        String json = setting.apply("jsonFile");
        this.jsonFile = json != null ? Path.of(json) : outputDir.resolve("cucumber.json");

        // The runner's type, when given, replaces both <Enabled> elements
        String type = setting.apply("type");
        ReportType reportType = type == null ? null : enumValue(setting, "type", ReportType.class, null);
        this.extentEnabled = reportType != null ? reportType.extent() : flag(setting, "extent.enabled", true);
        this.masterthoughtEnabled = reportType != null ? reportType.masterthought() : flag(setting, "masterthought.enabled", true);

        // Extent keeps a screenshot trail of every UI step by default, as with the former @UI tag
        this.extentScreenshots = new ScreenshotSettings(
                flag(setting, "extent.screenshotPolicy", true),
                flag(setting, "extent.screenshotPhases", true));
        this.extentTheme = valueOr(setting.apply("extent.theme"), "STANDARD").toUpperCase();
        if (!extentTheme.equals("STANDARD") && !extentTheme.equals("DARK")) {
            throw new IllegalArgumentException("Invalid " + describe("extent.theme") + " '" + extentTheme + "' - expected STANDARD or DARK");
        }
        this.extentFile = outputDir.resolve(valueOr(setting.apply("extent.file"), "ExtentReport.html"));
        this.extentDocumentTitle = valueOr(setting.apply("extent.documentTitle"), reportName);

        this.masterthoughtScreenshots = new ScreenshotSettings(
                flag(setting, "masterthought.screenshotPolicy", true),
                flag(setting, "masterthought.screenshotPhases", false));
        this.masterthoughtBuildNumber = setting.apply("masterthought.buildNumber");

        this.apiLogEnabled = flag(setting, "api.log", true);
        this.apiMaxBodyChars = intValue(setting, "api.maxBodyChars", 10_000);
        this.apiMaskedHeaders = Arrays.stream(valueOr(setting.apply("api.maskHeaders"), DEFAULT_MASKED_HEADERS).split("[|,]"))
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .map(String::toLowerCase)
                .collect(Collectors.toUnmodifiableSet());
        this.xrayEnabled = flag(setting, "xray.enabled", true);
    }

    public String getReportName() { return reportName; }
    public Path getOutputDir() { return outputDir; }
    public Path getJsonFile() { return jsonFile; }

    public boolean isExtentEnabled() { return extentEnabled; }
    public ScreenshotSettings getExtentScreenshots() { return extentScreenshots; }
    public String getExtentTheme() { return extentTheme; }
    public Path getExtentFile() { return extentFile; }
    public String getExtentDocumentTitle() { return extentDocumentTitle; }

    public boolean isMasterthoughtEnabled() { return masterthoughtEnabled; }
    public ScreenshotSettings getMasterthoughtScreenshots() { return masterthoughtScreenshots; }
    public String getMasterthoughtBuildNumber() { return masterthoughtBuildNumber; }

    public boolean isApiLogEnabled() { return apiLogEnabled; }
    public int getApiMaxBodyChars() { return apiMaxBodyChars; }
    public boolean isApiHeaderMasked(String headerName) { return apiMaskedHeaders.contains(headerName.toLowerCase()); }
    public boolean isXrayEnabled() { return xrayEnabled; }

    /** Take a screenshot of the step where the scenario failed: an enabled report has ScreenshotPolicy true. */
    public boolean captureFailedScenario() {
        return wanted(ScreenshotSettings::failedScenario);
    }

    /** Take a screenshot before and after every step: an enabled report has ScreenshotPhases true. */
    public boolean capturePreAndPost() {
        return wanted(ScreenshotSettings::preAndPost);
    }

    private boolean wanted(Predicate<ScreenshotSettings> wants) {
        return (extentEnabled && wants.test(extentScreenshots))
                || (masterthoughtEnabled && wants.test(masterthoughtScreenshots));
    }

    private static <E extends Enum<E>> E enumValue(Function<String, String> setting, String key, Class<E> type, E defaultValue) {
        String value = setting.apply(key);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Enum.valueOf(type, value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid " + describe(key) + " '" + value + "' - expected one of "
                    + Arrays.toString(type.getEnumConstants()), e);
        }
    }

    private static int intValue(Function<String, String> setting, String key, int defaultValue) {
        String value = setting.apply(key);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + describe(key) + " '" + value + "' - expected a whole number", e);
        }
    }

    private static boolean flag(Function<String, String> setting, String key, boolean defaultValue) {
        String value = setting.apply(key);
        if (value == null) {
            return defaultValue;
        }
        return switch (value.toLowerCase()) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException("Invalid " + describe(key) + " '" + value + "' - expected true or false");
        };
    }

    /** Names a setting as runner option and profile element; "type" exists only in the runner. */
    private static String describe(String option) {
        return option.equals("type") ? "runner option type" : option + " (profile " + profileKey(option) + ")";
    }

    private static String valueOr(String value, String defaultValue) {
        return value == null ? defaultValue : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
