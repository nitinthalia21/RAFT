# RAFT Reporting (Extent + Masterthought)

One Cucumber plugin, `com.smbc.raft.core.reporting.RaftReportPlugin`, produces every report for
UI and API scenarios alike. No tags are involved anywhere.

| Output (default folder `target/cucumber-reports`) | When |
|---|---|
| `cucumber.json` (complete, used by Xray) | Always |
| `ExtentReport.html` | `<Extent><Enabled>` is `true` |
| `cucumber-html-reports/overview-features.html` (Masterthought) | `<Masterthought><Enabled>` is `true` |
| Xray Test Execution | `<Xray><Enabled>` is `true` and Xray credentials are set |

## Configuration: `<Reporting>` in the profile config

All settings live in `config/profile/<profile>.xml`, one section per report. Only what differs
from the defaults is needed.

```xml
<Profile>
    <Reporting>
        <Name>Payments Regression</Name>
        <OutputDir>target/cucumber-reports</OutputDir>

        <Extent>
            <Enabled>true</Enabled>
            <ScreenshotPolicy>true</ScreenshotPolicy>
            <ScreenshotPhases>false</ScreenshotPhases>
            <Theme>STANDARD</Theme>
        </Extent>

        <Masterthought>
            <Enabled>true</Enabled>
            <ScreenshotPolicy>true</ScreenshotPolicy>
            <ScreenshotPhases>true</ScreenshotPhases>
        </Masterthought>

        <Api>
            <Log>true</Log>
            <MaxBodyChars>10000</MaxBodyChars>
            <MaskHeaders>Authorization, X-Api-Key, Cookie, Set-Cookie, Proxy-Authorization</MaskHeaders>
        </Api>

        <Xray><Enabled>true</Enabled></Xray>
    </Reporting>
</Profile>
```

| Element | Default | Values |
|---|---|---|
| `<Name>` | `RAFT Automation Report` | Title of both reports |
| `<OutputDir>` | `target/cucumber-reports` | |
| `<Extent><Enabled>` | `true` | `true`, `false` |
| `<Extent><ScreenshotPolicy>` | `true` | `true` = screenshot of the step where the scenario failed, `false` = none |
| `<Extent><ScreenshotPhases>` | `true` | `true` = screenshot before and after every step, `false` = none |
| `<Extent><Theme>` | `STANDARD` | `STANDARD`, `DARK` |
| `<Masterthought><Enabled>` | `true` | `true`, `false` |
| `<Masterthought><ScreenshotPolicy>` | `true` | `true`, `false` |
| `<Masterthought><ScreenshotPhases>` | `false` | `true`, `false` |
| `<Api><Log>` | `true` | Log every API request/response to its step |
| `<Api><MaxBodyChars>` | `10000` | |
| `<Api><MaskHeaders>` | `Authorization, X-Api-Key, Cookie, Set-Cookie, Proxy-Authorization` | |
| `<Xray><Enabled>` | `true` | Still a no-op until Xray credentials are set |

Also available: `<JsonFile>`, `<Extent><File>`, `<Extent><DocumentTitle>`,
`<Masterthought><BuildNumber>` (see the `ReportConfig` Javadoc). Element names are
case-sensitive; values are not. An invalid value stops the run before any test starts, naming
the element, e.g. `Invalid extent.screenshotPhases (profile Reporting.Extent.ScreenshotPhases) 'POST' - expected true or false`.

With no `<ScreenshotPolicy>`/`<ScreenshotPhases>` set, Extent gets a screenshot around every UI
step (a superset of the former `@UI` behaviour) and Masterthought only the screenshot of the
failed step.

**How screenshots work**

| `ScreenshotPolicy` | `ScreenshotPhases` | Screenshots in that report |
|---|---|---|
| `true` | `false` | Only the step where the scenario failed ("capture only if the scenario fails") |
| `false` | `true` | Before and after every step (the failed step's after-image included) |
| `true` | `true` | Before and after every step, the failed step included |
| `false` | `false` | None |

- Only the step where the scenario failed counts; steps skipped after it get no screenshots.
- A screenshot is taken when any *enabled* report asks for it, and each report shows only the
  ones its own section asks for, so Extent and Masterthought can differ.
- Scenarios without an open browser page (API, DB, file tests) never get screenshots. A
  screenshot that cannot be taken is noted on the step; it never fails the test.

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

`com.smbc.raft.steps` in the glue is what takes the screenshots. Do not also register `json:`
with the same path as `<JsonFile>`.

**Optional: pick the reports in the runner.** `RaftReportPlugin:type=EXTENT` (`EXTENT`,
`MASTERTHOUGHT`, `BOTH`, `NONE`) replaces both `<Enabled>` elements, e.g. for a runner that
should always produce only Extent whatever the profile says. Any other element can be overridden
the same way using its path, e.g. `RaftReportPlugin:type=EXTENT;extent.screenshotPhases=false`
(options separated by `;`).

### 3. Profile config

Put the `<Reporting>` section shown above in `config/profile/default.xml`. A different profile
(`-Dprofile=nightly` reads `config/profile/nightly.xml`, as for the rest of RAFT) can enable
different reports or screenshots without touching the runner.

Common setups:

| Need | `<Reporting>` |
|---|---|
| Existing behaviour, both reports | nothing |
| Extent only | `<Masterthought><Enabled>false</Enabled></Masterthought>` |
| Masterthought only | `<Extent><Enabled>false</Enabled></Extent>` |
| Screenshot only if the scenario fails, everywhere | `<Extent><ScreenshotPhases>false</ScreenshotPhases></Extent>` |
| Full visual trail in Masterthought too | `<Masterthought><ScreenshotPhases>true</ScreenshotPhases></Masterthought>` |
| No screenshots in Masterthought | `<Masterthought><ScreenshotPolicy>false</ScreenshotPolicy></Masterthought>` |

### 4. Log from step definitions

No tags, nothing to set up: everything lands under the step that is running.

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

`mvn verify -Denv=QA5` as usual. Reports: `target/cucumber-reports/ExtentReport.html` and
`target/cucumber-reports/cucumber-html-reports/overview-features.html`.

## Parallel execution

Cucumber's parallel execution (`cucumber.execution.parallel.enabled=true`) is supported: the
current scenario is held per thread and cleared after each scenario, and report state is kept per
scenario. Running several JVMs (surefire `forkCount > 1`) is not supported yet: they would write
the same report files.

## Code layout

```
com/smbc/raft/core/reporting/
├── RaftReportPlugin.java           entry point registered in the runner
├── RaftReport.java                 log / attach API for step code
├── config/                         ReportConfig, ScreenshotSettings, ReportType
├── context/                        ScenarioContext (current scenario per thread)
├── screenshot/                     ScreenshotService, ScreenshotTrigger
├── api/                            RaftApiReportFilter (REST Assured)
└── writer/                         ExtentReportWriter, MasterthoughtReportWriter
```
