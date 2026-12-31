# RAFT Reporting (Masterthought + Extent)

One Cucumber plugin, `com.smbc.raft.core.reporting.RaftReportPlugin`, produces every report for
UI and API scenarios alike. No tags are involved anywhere.

| Output (default folder `target/cucumber-reports`) | When |
|---|---|
| `cucumber.json` (the complete record of the run) | Always |
| `cucumber-html-reports/overview-features.html` (Masterthought) | Always, unless switched off in the runner |
| `ExtentReport.html` | Unless `<Extent><Enabled>` is `false` |

Masterthought is the default report: it needs no configuration, is produced whether or not the
profile mentions reporting at all, and always shows the same thing - every step with its logs, and
the screenshot of the step a scenario failed on. Only the Extent report is configurable.

## Configuration: `<Reporting>` in the profile config

All settings live in `config/profile/<profile>.xml`. Only what differs from the defaults is needed,
and a profile with no `<Reporting>` section at all is perfectly valid: both reports are produced.

```xml
<Profile>
    <Reporting>
        <Extent>
            <Enabled>true</Enabled>
            <!-- NEVER | FAILED_SCENARIO | ALWAYS -->
            <ScreenshotPolicy>FAILED_SCENARIO</ScreenshotPolicy>
            <!-- PRE | POST | PRE_AND_POST -->
            <ScreenshotPhases>POST</ScreenshotPhases>
        </Extent>
    </Reporting>
</Profile>
```

| Element | Default | Values |
|---|---|---|
| `<Name>` | `RAFT Automation Report` | Title of both reports |
| `<OutputDir>` | `target/cucumber-reports` | |
| `<Extent><Enabled>` | `true` | `true`, `false` |
| `<Extent><ScreenshotPolicy>` | `ALWAYS` | `NEVER`, `FAILED_SCENARIO`, `ALWAYS` |
| `<Extent><ScreenshotPhases>` | `POST` | `PRE`, `POST`, `PRE_AND_POST` |
| `<Masterthought><Enabled>` | `true` | `true`, `false` |
| `<Api><Log>` | `true` | Log every API request/response to its step |
| `<Api><MaskHeaders>` | `Authorization, X-Api-Key, Cookie, Set-Cookie, Proxy-Authorization` | |

That is every setting there is. File names are fixed - `<OutputDir>/cucumber.json` and
`<OutputDir>/ExtentReport.html` - so e-mail attachments and CI artifact globs can rely on them.
The Masterthought report has no screenshot settings: it always shows the screenshot of the failed
step and nothing else.

Element names are case-sensitive; **values are not**, so `FAILED_SCENARIO`, `failed_scenario` and
`Failed Scenario` are the same thing. A **missing** setting is never an error - it simply keeps its
default. A **wrong** value stops the run before the first scenario, naming the element and what it
accepts:

```
Invalid extent.screenshotPolicy (profile Reporting.Extent.ScreenshotPolicy) 'true'
    - expected one of [NEVER, FAILED_SCENARIO, ALWAYS]
```

What the profile does and does not say:

| `profile.xml` | Masterthought | Extent |
|---|---|---|
| no `<Reporting>`, or no `<Extent>` | on, screenshot of the failed step | on, `ALWAYS` + `POST` |
| `<Extent>` without `<ScreenshotPolicy>`/`<ScreenshotPhases>` | on, screenshot of the failed step | on, `ALWAYS` + `POST` |
| `<Extent><Enabled>false</Enabled>` | on, screenshot of the failed step | off |
| a wrong value anywhere | clear error, run stops | clear error, run stops |

**How screenshots work in the Extent report**

| `ScreenshotPolicy` \ `ScreenshotPhases` | `PRE` | `POST` | `PRE_AND_POST` |
|---|---|---|---|
| `NEVER` | none | none | none |
| `FAILED_SCENARIO` | before the failed step | after the failed step | before and after the failed step |
| `ALWAYS` | before every step | after every step | before and after every step |

- Only the step where the scenario failed counts as the failure; the steps Cucumber skips after it
  get no screenshots.
- A screenshot is taken **once**, when any enabled report shows it, and each report then shows only
  what its own settings ask for. Two reports never cost two screenshots.
- `FAILED_SCENARIO` with `PRE` or `PRE_AND_POST` has to take the image before every step and keep it
  only if that step then fails - the only way to have a picture of what a step saw before it failed.
  With `POST` (the default) nothing is taken until something fails.
- Scenarios without an open browser page (API, DB, file tests) never get screenshots. The check is a
  plain lookup of the current page: it never starts a browser. A scenario that does open a browser is
  covered from that step on, API steps in it included.
- A screenshot that cannot be taken is noted on the step; it never fails the test.

## Using it in an application

Example: a Payments test project that depends on RAFT Core.

### 1. Dependency (`pom.xml`)

```xml
<dependency>
    <groupId>com.smbc.raft</groupId>
    <artifactId>raft-core</artifactId>
    <version>1.1.0</version>
</dependency>
```

### 2. Runner class - register the plugin

JUnit 4 / TestNG:

```java
@CucumberOptions(
        features = "src/test/resources/features",
        glue = {"com.smbc.payments.steps", "com.smbc.raft.steps"},
        plugin = {"pretty", "com.smbc.raft.core.reporting.RaftReportPlugin"})
public class PaymentsRunner extends AbstractTestNGCucumberTests {
}
```

JUnit 5:

```java
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "com.smbc.payments.steps, com.smbc.raft.steps")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty, com.smbc.raft.core.reporting.RaftReportPlugin")
public class PaymentsRunnerIT {
}
```

`com.smbc.raft.steps` in the glue is what takes the screenshots. Do not also register
`json:target/cucumber-reports/cucumber.json`: the plugin already writes that file.

**Optional: pick the reports in the runner.** `RaftReportPlugin:type=EXTENT` (`EXTENT`,
`MASTERTHOUGHT`, `BOTH`, `NONE`) replaces both `<Enabled>` elements, e.g. for a runner that
should always produce only Extent whatever the profile says. Any other element can be overridden
the same way using its path, e.g. `RaftReportPlugin:type=EXTENT;extent.screenshotPolicy=NEVER`
(options separated by `;`). This is for the runner and CI; applications configure the profile. An
option that is not one of the nine above stops the run and lists the ones that are.

### 3. Profile config

Put the `<Reporting>` section shown above in `config/profile/default.xml`. A different profile
(`-Dprofile=nightly` reads `config/profile/nightly.xml`, as for the rest of RAFT) can enable
different reports or screenshots without touching the runner.

Common setups:

| Need | `<Reporting>` |
|---|---|
| Both reports, screenshot after every step | nothing |
| Screenshot only when a scenario fails | `<Extent><ScreenshotPolicy>FAILED_SCENARIO</ScreenshotPolicy></Extent>` |
| What the failing step saw, before and after | `<Extent><ScreenshotPolicy>FAILED_SCENARIO</ScreenshotPolicy><ScreenshotPhases>PRE_AND_POST</ScreenshotPhases></Extent>` |
| Full visual trail of every step | `<Extent><ScreenshotPhases>PRE_AND_POST</ScreenshotPhases></Extent>` |
| No screenshots in Extent at all | `<Extent><ScreenshotPolicy>NEVER</ScreenshotPolicy></Extent>` |
| Masterthought only | `<Extent><Enabled>false</Enabled></Extent>` |

### 4. Log from step definitions

No tags, nothing to set up: everything lands under the step that is running, in both reports.

```java
public class PaymentSteps {

    private final RestApiClient payments = ApiManager.getClient("Payments");   // logs request/response itself

    @When("I submit a payment of {int} GBP")
    public void submitPayment(int amount) {
        RaftReport.log("Submitting payment of " + amount + " GBP");
        Response response = payments.post("/payments", Map.of("amount", amount, "currency", "GBP"));
        RaftReport.log("Payment id: " + response.jsonPath().getString("id"));
    }

    @Then("the confirmation PDF matches")
    public void confirmationMatches() throws IOException {
        byte[] pdf = Files.readAllBytes(Path.of("target/confirmation.pdf"));
        RaftReport.attach(pdf, "application/pdf", "Confirmation");
    }
}
```

Code that calls REST Assured directly gets the same API logging by adding the filter:
`given().filter(new RaftApiReportFilter())...`. The existing `Hooks.getScenario().log(...)` calls
keep working.

### 5. Run

`mvn verify -Denv=QA5` as usual. Reports:
`target/cucumber-reports/cucumber-html-reports/overview-features.html` and
`target/cucumber-reports/ExtentReport.html`.

## Reading the reports

In the Extent report, a scenario is assigned its Gherkin tags **and** its feature name as
categories, so the Category view lists every scenario, tagged or not - a scenario with no tag at
all would otherwise be missing from it. Feature entries carry a `Feature-` prefix to keep the two
kinds apart:

```
@api   @regression   @smoke   @ui
Feature-Accounts-screen-and-API-together   Feature-Customer-login
Feature-Payment-submission                 Feature-Payments-API
```

It is a grouping index, not a count of scenarios: a scenario appears under each of its tags *and*
under its feature, so 6 scenarios across 4 tags and 4 features give 8 entries and 12 memberships.
The execution count is the Dashboard's "scenarios" figure. The Masterthought report splits the two
instead - a Tags page for tags and a Features page for features - so its Tags page shows fewer
entries for the same run. That is expected, not a discrepancy.

## Console output

Everything a report shows is published on Cucumber's event bus, so whether it also reaches the
terminal is decided by the console formatter the runner registers, not by RAFT:

| Formatter in `plugin = {...}` | What the console shows |
|---|---|
| `pretty` | every step, the API request/response, each `RaftReport.log(...)` line, and a `Embedding Screenshot - failed step [image/png 10335 bytes]` line per screenshot |
| `progress` / `summary` | only the progress marks, the failed-scenario list and the totals |

Header masking happens before the text is published, so `Authorization: *****` is masked on the
console too and a secret cannot leak into a CI log. `RaftReport.log(...)` called outside a scenario
falls back to SLF4J, so framework-level logging reaches the console whatever the formatter.

## Parallel execution

Cucumber's parallel execution (`cucumber.execution.parallel.enabled=true`) is supported: the current
scenario is held per thread, screenshot state per scenario, and report state per test case id, so
scenarios cannot mix. Several JVMs (surefire `forkCount > 1`) each write to their own folder,
`target/cucumber-reports-fork2` and so on, so they cannot overwrite each other's reports.

## Code layout

```
com/smbc/raft/core/reporting/          one package, eight classes
├── RaftReportPlugin.java              entry point registered in the runner
├── ReportConfig.java                  every setting, resolved and validated once (+ Type)
├── ScreenshotSettings.java            the screenshot model (+ Policy, Phases, Trigger)
├── ScreenshotService.java             takes the screenshots the settings ask for
├── RaftReport.java                    log / attach API for step code, and the current scenario
├── RaftApiReportFilter.java           REST Assured filter: API request/response per step
├── ExtentReportWriter.java            builds Extent live from the Cucumber events
└── MasterthoughtReportWriter.java     builds Masterthought from the finished JSON
```

The `ScreenshotPolicy` x `ScreenshotPhases` table is implemented once, in
`ScreenshotSettings.shows(Trigger)`; the capture logic and both reports read it, so they
cannot disagree.
