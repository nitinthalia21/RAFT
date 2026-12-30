# RAFT Framework — Complete Architecture Reference

> **RAFT** is SMBC's internal test-automation framework.
> It has nothing to do with the Raft *consensus algorithm* — the name collision is coincidental.
>
> This document covers the whole system: the three-tier layout, every package in `raft-core`,
> the full execution lifecycle, and how the JAR is built and shared with consuming frameworks.

---

## Table of Contents

1. [What RAFT is](#1-what-raft-is)
2. [The three-tier architecture](#2-the-three-tier-architecture)
3. [The one core idea](#3-the-one-core-idea)
4. [Package reference — every class, what and why](#4-package-reference)
5. [The complete execution lifecycle](#5-the-complete-execution-lifecycle)
6. [Build and distribution — the JAR story](#6-build-and-distribution)
7. [How to extend the framework](#7-how-to-extend-the-framework)
8. [Known issues and things to verify](#8-known-issues)
9. [Domain glossary](#9-domain-glossary)

---

## 1. What RAFT is

RAFT is a **BDD test-automation framework for post-trade financial systems**. Tests are written
in Gherkin; the framework drives them across four very different surfaces and asserts that data
arriving in one surface matches data that left another.

```mermaid
flowchart LR
    subgraph Surfaces["What a single RAFT test touches"]
        direction TB
        MQ["**IBM MQ**<br/>send trade/instrument feeds"]
        FS["**File drop**<br/>ULLINK / Leversys files"]
        DB["**SQL Server**<br/>GIN &amp; SUMO databases"]
        UI["**Playwright**<br/>Gloss web UI"]
        PDF["**PDF / SWIFT**<br/>confirmations"]
    end

    F["Gherkin<br/>.feature file"] --> Surfaces
    Surfaces --> R["Cucumber report<br/>+ TestData.json"]

    style F fill:#e8f0fe,stroke:#4285f4
    style R fill:#e6f4ea,stroke:#34a853
```

**The problem it solves.** A trade enters the system from Bloomberg over MQ. Seconds later it
should appear in the GIN database, then propagate to Gloss, then show on a web screen, then
generate a SWIFT confirmation. Every one of those hops is **asynchronous**, and every one
assigns the trade a **new reference number you cannot know in advance**.

Testing that by hand is miserable. RAFT's entire design is a response to those two facts:
*asynchrony* and *unknowable dynamic values*.

---

## 2. The Three-Tier Architecture

`raft-core` is **a library, not an application**. It is published as a JAR and consumed by
application-specific frameworks. This is the single most important structural fact about the
project — it explains why `raft-core` has almost no runnable tests and no `config/` directory
of its own.

```mermaid
flowchart TB
    subgraph T3["TIER 3 — Execution project"]
        direction TB
        GT["**raft-gloss-test**<br/><i>no Java — just data</i>"]
        GT1["features/**/*.feature<br/>Gherkin scenarios"]
        GT2["Config/env/QA3.xml, QA5.xml<br/>hosts, queues, credentials"]
        GT3["config/profile/default.xml<br/>TestCycle, retry timings"]
        GT4["resources/sql/GIN/*.sql<br/>resources/templates/**"]
        GT --- GT1 & GT2 & GT3 & GT4
    end

    subgraph T2["TIER 2 — Application layer"]
        direction TB
        GF["**raft-gloss-framework**<br/><code>com.smbc.raft.gloss.*</code>"]
        GF1["gloss.steps.ConfirmationsStep<br/>gloss.steps.TradeStep …"]
        GF2["gloss.pages.* — Playwright<br/>page objects per screen"]
        GF3["gloss.SwiftMessage<br/>SWIFT parsing &amp; compare"]
        GF --- GF1 & GF2 & GF3
    end

    subgraph T1["TIER 1 — Shared engine"]
        direction TB
        RC["**raft-core**<br/><code>com.smbc.raft.core.*</code> + <code>com.smbc.raft.steps.*</code>"]
        RC1["config · data · date · db<br/>feeds · helper · mq · pdf"]
        RC2["session · template · web · xml"]
        RC3["steps — generic Gherkin vocabulary"]
        RC --- RC1 & RC2 & RC3
    end

    T3 -->|"runs, supplies config + features"| T2
    T2 -->|"depends on JAR"| T1

    style T1 fill:#e8f0fe,stroke:#4285f4,stroke-width:2px
    style T2 fill:#fef7e0,stroke:#f9ab00,stroke-width:2px
    style T3 fill:#e6f4ea,stroke:#34a853,stroke-width:2px
```

### What lives where, and why

| Tier | Project | Contains | Why it's separate |
|---|---|---|---|
| 1 | `raft-core` | Generic engine — DB, MQ, web, files, comparison, retry | Reusable across **every** SMBC application. Knows nothing about Gloss. |
| 2 | `raft-gloss-framework` | Gloss page objects, Gloss-specific steps, SWIFT logic | Application knowledge. A second app (say `raft-xyz-framework`) would sit beside it, reusing Tier 1. |
| 3 | `raft-gloss-test` | Features, environment configs, SQL, templates | Environment- and data-specific. Changes per QA cycle without recompiling anything. |

> **Key consequence:** a tester adding coverage usually touches **only Tier 3**.
> No Java, no build, no release.

### The package split inside the JAR

This trips people up. `raft-core` ships **two** top-level packages:

```
com.smbc.raft
├── core            ← the engine (library code)
└── steps           ← Cucumber glue — SIBLING of core, not inside it
```

`steps` is deliberately *not* `core.steps`. Both are in the same JAR, but keeping `steps` as a
separate root means the consuming project lists it on the Cucumber **glue path** explicitly:

```properties
# raft-gloss-test — cucumber.properties or @CucumberOptions
cucumber.glue=com.smbc.raft.steps, com.smbc.raft.gloss.steps
```

Core contributes its generic vocabulary; Gloss adds its own. Cucumber merges them into one
step registry at runtime.

---

## 3. The One Core Idea

Almost every class in `core` serves a single sentence:

> **RAFT compares test data in _token space_, not value space — on a retry loop.**

Internalise that and the rest is mechanical.

### Tokens, not values

A feature-file table does not contain values. It contains **tokens**:

```gherkin
Then verify the following "Trade Details" in the "GIN" database
  | Trade Ref       | Trade Date | Counterparty        | Gloss Ref               |
  | <TC01.TradeRef> | TODAY+1    | <$Env.CptyBarclays> | Save as <TC01.GlossRef> |
```

Five token kinds, all resolved in **one method** — `DataTransformer.normalizeString()`:

| Token form | Resolved by | Source of truth |
|---|---|---|
| `TODAY`, `TODAY+1`, `TODAY-5` | `DateManager.calculateDate()` | computed at runtime |
| `<$Env.CptyBarclays>` | `RunConfig.getProperty()` | `Config/env/QA3.xml` |
| `<TC01.TradeRef>` | `TestDataManager.getTestData()` | earlier step, or `TestData.json` |
| `Save as <TC01.GlossRef>` | *deliberately skipped* | filled **from** actual output |
| `<?xml …` | returned untouched | raw payload passthrough |
| `text with <Token> inside` | `updateEmbeddedToken()` | same, but mid-string |

### The round trip — why `DataTransformer` runs both ways

**Forward (`normalizeData`)** turns tokens into real values so you can build a real SQL query
or a real MQ message. The critical part is a *side effect*:

```java
String originalValue = column;
column = normalizeString(column);
if (!originalValue.equals(column)) {
    testDataManager.addExternalTestData(originalValue, column);   // remember token → value
}
```

**Backward (`reverseNormalizeTestData`)** inverts that map: values → tokens.

And here is the payoff, from `OutputTracker.checkOutput()`:

```java
DataTable expectedTableWithVariables = dataTransformer.reverseNormalizeTestData(expectedOutput);
...
DataTable actualOutputWithVariableNames = dataTransformer.reverseNormalizeTestData(actualOutput);
expectedTableWithVariables.unorderedDiff(actualOutputWithVariableNames);
```

**Both sides are converted back to tokens before diffing.** So a failure reads:

```
expected: <TC01.TradeRef>          not:   expected: 8827361123
but got:  <TC02.TradeRef>                 but got:  8827361124
```

That is the entire reason the mechanism exists — **failures are readable in the vocabulary of
the feature file**, and a reference number that changes every single run produces zero noise.

```mermaid
flowchart LR
    A["Gherkin table<br/><code>&lt;TC01.TradeRef&gt;</code>"] -->|normalizeData| B["Real values<br/><code>8827361123</code>"]
    B --> C["Build SQL /<br/>MQ message"]
    C --> D["System under test"]
    D --> E["Actual result<br/><code>8827361123</code>"]
    E -->|reverseNormalize| F["Back to tokens<br/><code>&lt;TC01.TradeRef&gt;</code>"]
    A -->|reverseNormalize| G["Expected as tokens"]
    F --> H{{"unorderedDiff<br/>in token space"}}
    G --> H

    style A fill:#e8f0fe,stroke:#4285f4
    style H fill:#fce8e6,stroke:#ea4335
    style D fill:#f1f3f4,stroke:#5f6368
```

---

## 4. Package Reference

```mermaid
flowchart TB
    subgraph steps["com.smbc.raft.steps — Gherkin vocabulary"]
        S1["Hooks"] --- S2["SQLStep"] --- S3["FeedStep"]
        S4["WebSteps"] --- S5["DataTableEnrichSaveAsStep"] --- S6["CommonSteps*"]
    end

    subgraph core["com.smbc.raft.core — the engine"]
        direction TB
        C1["**config**<br/>RunConfig · ProfileConfig<br/>JsonConfig · ConfigReader"]
        C2["**data**<br/>TestDataManager<br/>CompareDataTable · CompareText"]
        C3["**data.tracker**<br/>OutputTracker · DataExtractor<br/>DataTableEnrichSaveAs"]
        C4["**data.transformer**<br/>DataTransformer"]
        C5["**db**<br/>DataBaseManager · SQLManager<br/>DBValidator · DatabaseExtractor"]
        C6["**web**<br/>WebPage · WebTable<br/>BrowserInstance · BasePage"]
        C7["**feeds / mq / template**<br/>Feed · MQManager · TemplateManager"]
        C8["**date / helper / xml / pdf**<br/>DateManager · FileUtils · IDGenerator<br/>XMLCompare · PDFCompare"]
    end

    steps --> core
    C3 --> C4
    C5 --> C3
    C6 --> C3
    C7 --> C1
    C4 --> C2

    style steps fill:#fef7e0,stroke:#f9ab00
    style core fill:#e8f0fe,stroke:#4285f4
```

<sub>* still an empty stub in this repository</sub>

---

### 4.1 `core.config` — Configuration

Two **separate** configuration systems coexist. This is intentional, not duplication.

**System A — Apache Commons Configuration2** (`BaseConfig` and subclasses). Used for
environment and run settings.

| Class | Scope | Backing file | Purpose |
|---|---|---|---|
| `BaseConfig` | package-private base | XML or JSON | Wraps Commons Config2. `getProperty` / `addProperty` / `saveProperties`. Picks XML vs JSON by file extension. |
| `RunConfig` | singleton | `${user.dir}/Config/env/${env}.xml` | **Environment** settings — DB hosts, MQ queues, URLs, counterparty codes. Selected by `-Denv=QA5`. |
| `ProfileConfig` | singleton | `${user.dir}/config/profile/${profile}.xml` | **Run** settings — `TestCycle`, `TestRunLocation`, `OutputTracker.*` retry timings. Defaults to `default.xml`. |
| `JsonConfig` | per-instance | `<feature dir>/TestData.json` | Persisted test data, read *and written*. |

*Why two singletons?* `RunConfig` answers "which environment am I pointing at"; `ProfileConfig`
answers "how should this run behave". They change independently — you switch environments far
more often than you change retry timings.

**System B — `org.json` based** (`ConfigReader` interface, `ConfigReaderFactory`,
`JsonConfigReader`, `XmlConfigReader`). Used only for **UI screen definitions** —
`WebPage.getScreenSectionConfig()` reads locator maps from `config/screen/enquiry`. Kept
separate because screen configs are read-only, deeply nested, and need a different access
pattern than flat dotted keys.

---

### 4.2 `core.data` — Test data and comparison

| Class | Purpose | Why it exists |
|---|---|---|
| **`TestDataManager`** | Per-thread store of dynamic test data; owns the results directory tree | The memory of a test run. See detail below. |
| `CompareDataTable` | `DataTable` vs `DataTable`, ordered or unordered | Wraps Cucumber's `diff` with SMBC's tolerance rules and logs both tables to the scenario report. |
| `CompareText` | Free-text comparison with delimiters and ignore-lines | SWIFT messages and flat files aren't tabular. |
| `CSVReader` | CSV → `ArrayList<HashMap>` | Bulk data loads. |
| `ScenarioContext` | Simple key→Object bag | Generic scratch space for step-to-step handoff. |

#### `TestDataManager` in detail

Two maps that are easy to confuse:

| | `testData` | `externalTestData` |
|---|---|---|
| Written by | `addTestData()` | `addExternalTestData()` |
| Purpose | values to **persist** | token↔value map for **reverse-normalisation** |
| Lifetime | flushed to `TestData.json` in `@After` | in-memory only, dies with the thread |

`getTestData()` resolves through **three levels**:

```java
testData.get(name)                    // 1. set during THIS scenario
  ?? jsonManager.getProperty(name)    // 2. TestData.json — PREVIOUS runs
  ?? externalTestData.get(name)       // 3. this run's substitutions
  ?? throw new RuntimeException("Could not resolve test data : " + name)
```

Level 2 is the powerful one: **test data survives across runs on disk**. A scenario can
reference a trade booked by a scenario that ran yesterday. That is what makes the `TestCycle`
folder meaningful — it is the identity of a run's accumulated state.

**Namespacing.** `addTestData` does `replaceAll("\\s->\\s", ".")`, so the Gherkin token
`<TC01 -> TradeRef>` becomes the key `TC01.TradeRef`, and `testcaseId` is the segment before
the first dot. That is how one feature file keeps several test cases' data apart.

---

### 4.3 `core.data.tracker` — The retry engine

This package is the heart of the framework.

```mermaid
flowchart TB
    DE{{"**DataExtractor**<br/><i>interface</i><br/><code>DataTable getData()</code>"}}
    DBE["DatabaseExtractor<br/><i>runs SQL</i>"]
    WTE["WebTableExtractor<br/><i>scrapes an HTML table</i>"]
    WPE["WebPageExtractor<br/><i>reads page content</i>"]
    SQE["SQLDataExtractor"]

    DBE --> DE
    WTE --> DE
    WPE --> DE
    SQE --> DE

    DE --> OT["**OutputTracker**<br/>poll → compare → retry"]
    OTB["OutputTrackerBuilder<br/><i>fluent construction</i>"] --> OT
    ENR["DataTableEnrichSaveAs<br/><i>captures dynamic values</i>"] --> OT
    OT --> TDM["TestDataManager<br/><i>stores what it captured</i>"]

    style DE fill:#fef7e0,stroke:#f9ab00,stroke-width:2px
    style OT fill:#fce8e6,stroke:#ea4335,stroke-width:2px
```

**`DataExtractor`** is the framework's best abstraction: a single method, `getData(): DataTable`.
Because a database query, a scraped web table, and a page's contents all reduce to the same
shape, **one retry engine serves all three**. Adding a new data source means implementing one
method.

**`OutputTracker`** — polls until the expected data appears, or gives up.

Retry timing is **named and config-driven**, not hardcoded:

```java
this.maxIterations   = Integer.parseInt(profileConfig.getProperty("OutputTracker." + retryOption + ".MaxIterations"));
this.intervalSeconds = Integer.parseInt(profileConfig.getProperty("OutputTracker." + retryOption + ".IntervalSeconds"));
```

So `withRetryOption("Long")` reads `OutputTracker.Long.MaxIterations`. New retry profiles are
config changes, not code changes.

**The asymmetric match — important and easy to miss:**

```java
if (!matchAllRowsInResult) {
    if (diff.startsWith("tables were different:")) { }        // skip header line
    else if (diff.strip().startsWith("-")) {                  // ONLY rows missing from actual
        if (!diff.contains("[empty]")) matched = false;
    }
} else if (diff.strip().startsWith("+") || diff.strip().startsWith("-")) { ... }
```

By default, `+` lines (**extra** rows in the actual result) are **tolerated**. The assertion is
*"expected ⊆ actual"*, not equality. This is essential when querying a shared QA database
holding thousands of unrelated trades. `withMatchingAllRows(true)` opts into strict equality.
`[empty]` is always ignored — it is Cucumber's padding marker, not real data.

> ⚠️ `checkOutput()` **returns a String, it does not throw** (there is a `// TODO` about this).
> The caller must assert. `DBValidator` does it correctly:
> `if (!result.equals("Output matched!")) fail(...);`
> A consumer that forgets this check gets a silently passing test.

**`DataTableEnrichSaveAs`** — implements `Save as <X>`.

The trade reference Gloss generates cannot be known when the test is written. `Save as <X>`
means: *match this row on every other column, then remember whatever was in this one.*

```java
// pass 1 — every non-"Save as" column must match exactly
if (column.startsWith(saveAsPrefix)) continue;
if (!actualRow.get(j).equals(column)) return false;

// pass 2 — capture the value, then overwrite actual so the diff will pass
saveAsVariables.put(saveAsVariable, actualRow.get(i));
actualRow.set(i, expectedRow.get(i));
```

That second line **mutates the actual table** to equal the expected one on captured columns, so
`unorderedDiff` succeeds. The captured value goes into `TestDataManager`, and any later step can
reference `<X>`. This is how a scenario chains: send feed → capture generated ref → query DB
with it → assert on UI with it.

---

### 4.4 `core.data.transformer` — `DataTransformer`

Generic (`DataTransformer<T>`) so it handles both `DataTable` and `String`. Covered fully in
[§3](#3-the-one-core-idea). Its dependencies tell the story: `DateManager` (for `TODAY`),
`RunConfig` (for `<$Env.>`), `TestDataManager` (for `<Token>`).

---

### 4.5 `core.db` — Database access

| Class | Purpose | Why |
|---|---|---|
| `DataBaseManager` | HikariCP-pooled connections, cached per `host+dbName` | Connection setup is expensive; a suite makes hundreds of queries. Uses Windows `integratedSecurity=true` — no passwords in config. |
| `SQLManager` | Builds SQL dynamically from a template file + a Gherkin table | The heart of "no Java for a new query". |
| `DatabaseExtractor` | `DataExtractor` over a query | Plugs SQL into the retry engine. |
| `DBValidator` | Query + `OutputTracker` + assert | The async-DB assertion, in one object. |

**`SQLManager` is the clever part.** A `.sql` file is a *template* with markers:

- `--FILTER_CRITERIA{ … }` → `applyFilter()` rewrites the WHERE clause from your table's rows,
  detecting `=` vs `LIKE` per column and OR-ing multiple rows together.
- The `SELECT … FROM` block → `applySelectColumn()` keeps **only the columns your Gherkin table
  asked for**.

So one `trade_details.sql` file serves every possible combination of columns and filters. The
feature file decides the shape of the query.

---

### 4.6 `core.feeds`, `core.mq`, `core.template` — Inbound data

```mermaid
flowchart LR
    G["Gherkin table<br/>trade details"] --> DT["DataTransformer<br/>resolve tokens"]
    DT --> TM["TemplateManager<br/>FreeMarker"]
    TPL[("resources/templates/<br/>Trade/BBGTOMS/*.ftl")] --> TM
    TM --> FD["Feed<br/>+ unique ref"]
    FD --> SAVE[("Input/&lt;type&gt;/&lt;ref&gt;.txt<br/><i>audit copy</i>")]
    FD --> D{mode}
    D -->|MQ| MQ["MQManager<br/>IBM MQ put"]
    D -->|FileLocation| FS["FileUtils<br/>write to drop dir"]

    style FD fill:#fef7e0,stroke:#f9ab00
```

| Class | Purpose | Why |
|---|---|---|
| `TemplateManager` | FreeMarker singleton — `setTemplate` / `process(Map)` | Trade messages are large XML/flat structures; a template keeps the feature file to just the fields that matter. |
| `Feed` | Builder-pattern pipeline: template → unique ref → save → dispatch | One object models "a message sent into the system", regardless of transport. |
| `MQManager` | IBM MQ put; caches the queue manager in `SessionDataManager` | MQ connections are expensive and stateful. |
| `IDGenerator` | Unique refs. `getNumericString` **loops while `startsWith("0")`** | GIN trims leading zeros when storing origin references — a ref starting with `0` would fail to match later. A real bug, defended against. |

`Feed.createFeed()` also replaces `{Transaction Number}` with the generated unique ref and calls
`saveInputFile()` — so **every message sent is written to disk** for audit and debugging.

---

### 4.7 `core.web` — UI automation (Playwright)

| Class | Purpose | Why |
|---|---|---|
| `BrowserInstance` | `ConcurrentHashMap<threadId, Browser>`, 2-minute launch timeout via `CompletableFuture` | One browser per thread for parallel runs; the timeout guards against Playwright hanging in CI. |
| `BrowserFactory` | enum `CHROMIUM` / `FIREFOX` / `WEBKIT` | Browser choice as data, not `if`-chains. |
| `BasePage` | Abstract base — `setAndConfigurePage`, `initComponents`, `captureScreenshot` | Page-object superclass for **Tier 2** page objects. |
| `BasePageFactory` | Reflectively builds a page object and wires its `Page` | Removes boilerplate from every Gloss page class. |
| `WebPage` | Concrete helper — open site, click, read text, waits, screenshots | Generic UI actions. |
| `WebTable` | Scrapes an HTML table into a `DataTable`, with column filtering | Gloss is a grid-heavy application; this is the bridge from UI to the comparison engine. |
| `WebTableExtractor` / `WebPageExtractor` | `DataExtractor` wrappers | Lets UI data flow into `OutputTracker` — same retry logic as SQL. |
| `BambooDetector` | `System.getenv("bamboo_buildNumber") != null` | CI needs a different browser path and no `--start-maximized`. |

> Note: `core` deliberately owns **no screen-specific vocabulary**. `WebSteps` has only
> `pause` and `close`. All real page objects live in `raft-gloss-framework`.

---

### 4.8 Supporting packages

| Package | Classes | Purpose |
|---|---|---|
| `core.date` | `DateManager`, `DateProfiles` | `TODAY±n` arithmetic and named formats — `Default/XML` = `yyyy-MM-dd`, `TE` = `dd-MMM-yyyy`, `TE-CAPTURE` = `dd/MM/yy`, `SWIFT` = `yyyyMMdd`. Every system in the chain formats dates differently; profiles centralise that. |
| `core.helper` | `FileUtils`, `IDGenerator`, `BambooDetector` | Filesystem, unique IDs, CI detection. |
| `core.xml` | `XMLCompare`, `XMLTransformer`, `XMLTransformerBuilder` | XPath-aware diff with ignore-lists — trade XML has timestamps and IDs that must be ignored. |
| `core.pdf` | `PDFCompare` | Visual PDF diff (`de.redsix.pdfcompare`), attaching both files to the Cucumber report. Used by Gloss confirmations testing. |
| `core.session` | `SessionDataManager` | Thread-local `HashMap` for expensive cross-step objects (e.g. the MQ queue manager). |

---

## 5. The Complete Execution Lifecycle

### 5.1 High level

```mermaid
sequenceDiagram
    autonumber
    participant M as Maven / IDE
    participant C as Cucumber
    participant H as Hooks
    participant TDM as TestDataManager
    participant S as Step definitions
    participant SUT as System under test

    M->>C: mvn test -Denv=QA5 -Dprofile=default
    C->>H: @BeforeAll setup()
    H->>TDM: testEnvSetup()
    Note over TDM: read -Denv (throws if missing)<br/>resolve/generate TestCycle<br/>create results directory

    loop each scenario
        C->>H: @Before beforeScenario(scenario)
        H->>H: setScenario(scenario) — thread map
        H->>TDM: featureSetup("gloss/trade_capture")
        Note over TDM: create feature dir<br/>seed TestData.json = {}

        loop each step
            C->>S: invoke step with DataTable
            S->>S: DataTransformer.normalizeData()
            S->>SUT: send feed / run SQL / click UI
            SUT-->>S: actual data
            S->>S: OutputTracker.checkOutput() — retry loop
            S->>TDM: addTestData(captured values)
            C->>H: @AfterStep("@UI") screenshot
        end

        C->>H: @After afterScenario()
        H->>TDM: saveTestData() → TestData.json
    end
```

### 5.2 Bootstrap — what `@BeforeAll` does

```java
environment = System.getProperty("env");
if (environment == null)
    throw new RuntimeException("Please provide env property as argument to the tests, for ex: -Denv=QA5");
```

1. **`-Denv` is mandatory.** No default. Prevents accidentally running QA tests against production config.
2. **`TestCycle`** — read from `ProfileConfig`. If absent, generate a random 4-character ID *and
   write it back to the profile XML*. So a cycle ID is **sticky** until someone clears it —
   multiple runs accumulate into the same folder, which is what makes cross-run test data work.
3. **Results location** — `<TestRunLocation>/<env>/<TestCycle>`, created on disk.
4. `setUpDone` static guard ensures this happens **once per JVM**, not once per scenario.

### 5.3 The artifact tree

```
<TestRunLocation>/<env>/<TestCycle>/
└── gloss/trade_capture/              ← from scenario.getUri()
    ├── TestData.json                 ← persisted testData, seeded "{}"
    ├── Input/
    │   └── Trade/
    │       └── 837261094523.txt      ← every feed sent (audit)
    └── Output/
        └── …                         ← captured results
```

The feature path comes from one line in `Hooks`:

```java
String featurePath = fullFeaturePath.split("features/")[1].replace(".feature", "");
```

> ⚠️ **Structural constraint:** every feature file must live under a directory literally named
> `features/`. Otherwise this throws `ArrayIndexOutOfBoundsException`. Every downstream project
> must honour this.

### 5.4 A real scenario, end to end

```gherkin
@UI
Scenario: Bloomberg trade reaches Gloss and confirms
  Given The following trade is sent to GIN from Bloomberg
    | Counterparty        | Trade Date | Quantity |
    | <$Env.CptyBarclays> | TODAY      | 1000     |

  Then wait for the following "Trade Details" in the "GIN" database
    | Counterparty        | Status | Trade Ref               |
    | <$Env.CptyBarclays> | BOOKED | Save as <TC01.TradeRef> |

  Then verify the following "Trade Details" in the "SUMO" database
    | Trade Ref       | Status   |
    | <TC01.TradeRef> | SETTLED  |
```

What actually happens:

| Step | Class path | Detail |
|---|---|---|
| 1 | `FeedStep.submitXMLtoMQ` → `processFeed("Gin","MQ","Trade","BBGTOMS","New",…)` | Resolves `<$Env.CptyBarclays>` and `TODAY`; builds the config key `MQ.GIN.QueueName.Trade`; renders the FreeMarker template; generates a unique ref; saves a copy to `Input/`; puts to MQ. |
| 2 | `SQLStep.waitQueryDatabase` → `DBValidator.validateResults` | Loads `resources/sql/GIN/trade_details.sql`; `applyFilter` builds the WHERE from the table; `OutputTracker` **polls** — the trade isn't there instantly. When the row appears, `DataTableEnrichSaveAs` captures the real trade ref into `TC01.TradeRef`. |
| 3 | `SQLStep.verifyData` | `<TC01.TradeRef>` now resolves from `TestDataManager`. One-shot query against SUMO, compared via `CompareDataTable`. |
| — | `@AfterStep("@UI")` | Because the scenario is tagged `@UI`, a screenshot is attached after **every** step. |
| — | `@After` | `saveTestData()` writes `TC01.TradeRef` into `TestData.json`, available to future runs. |

Note the division of labour in step 2 vs 3: **`wait for` uses the retry engine; `verify` is
one-shot.** Choosing the right one is the single most common source of flaky tests.

---

## 6. Build and Distribution

### 6.1 Coordinates

From `pom.xml`:

```xml
<groupId>com.smbc.raft</groupId>
<artifactId>raft-core</artifactId>
<version>1.0.0-SNAPSHOT</version>
<packaging>jar</packaging>
```

Java 17, UTF-8, Cucumber 7.34.3 (version-aligned via `cucumber-bom`).

### 6.2 The build-to-consume pipeline

```mermaid
flowchart TB
    SRC["raft-core source"] --> MC["mvn clean install"]
    MC --> JAR["target/raft-core-1.0.0-SNAPSHOT.jar"]
    JAR --> LOCAL[("~/.m2/repository/<br/>com/smbc/raft/raft-core/<br/>1.0.0-SNAPSHOT/")]

    SRC --> BAM["Bamboo CI build"]
    BAM --> DEPLOY["mvn deploy"]
    DEPLOY --> NEXUS[("Internal Nexus /<br/>Artifactory<br/><i>SMBC-hosted</i>")]

    LOCAL -.->|"local dev"| GF["raft-gloss-framework<br/>pom.xml dependency"]
    NEXUS -.->|"CI &amp; other teams"| GF
    GF --> GFJAR["raft-gloss-framework JAR"]
    GFJAR --> GT["raft-gloss-test<br/>runs the suite"]

    style JAR fill:#e8f0fe,stroke:#4285f4
    style NEXUS fill:#e6f4ea,stroke:#34a853
    style LOCAL fill:#fef7e0,stroke:#f9ab00
```

### 6.3 The two commands, and the difference

| Command | Where the JAR lands | Who can see it |
|---|---|---|
| `mvn clean install` | `~/.m2/repository/com/smbc/raft/raft-core/1.0.0-SNAPSHOT/` | **Only you**, on that machine |
| `mvn clean deploy` | The remote repository in `<distributionManagement>` | **Everyone** — other devs and CI |

The local path in full:

```
~/.m2/repository/com/smbc/raft/raft-core/1.0.0-SNAPSHOT/
├── raft-core-1.0.0-SNAPSHOT.jar
├── raft-core-1.0.0-SNAPSHOT.pom
└── maven-metadata-local.xml
```

On Windows that is `C:\Users\<you>\.m2\repository\...`.

### 6.4 How a consumer declares the dependency

In `raft-gloss-framework/pom.xml`:

```xml
<dependency>
    <groupId>com.smbc.raft</groupId>
    <artifactId>raft-core</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

That single entry brings in **both** `com.smbc.raft.core.*` and `com.smbc.raft.steps.*`, plus
all of core's transitive dependencies (Playwright, Cucumber, HikariCP, IBM MQ, FreeMarker…) —
which is why the consuming projects' POMs are short.

### 6.5 What `SNAPSHOT` means here

`1.0.0-SNAPSHOT` is a **mutable development version**. Maven re-checks the remote repository for
a newer snapshot (daily by default; force with `mvn -U`). Practical consequences:

- A core change can reach every consumer **without a version bump** — convenient, but it means a
  breaking change to core breaks everyone's build with no warning.
- For a stable release you would cut `1.0.0` (no `-SNAPSHOT`), which Maven caches permanently
  and never re-downloads.

### 6.6 ⚠️ What is missing in *this* repository

This local copy has **no `<distributionManagement>` block**, so `mvn deploy` would fail with
*"repository element was not specified"*. It also has no `<scm>` and no
`maven-source-plugin` / `maven-javadoc-plugin`.

That is expected — this is a study replica. The **real** SMBC `raft-core` must have something
like:

```xml
<distributionManagement>
    <repository>
        <id>smbc-releases</id>
        <url>https://nexus.smbc.internal/repository/maven-releases/</url>
    </repository>
    <snapshotRepository>
        <id>smbc-snapshots</id>
        <url>https://nexus.smbc.internal/repository/maven-snapshots/</url>
    </snapshotRepository>
</distributionManagement>
```

…with matching `<server>` credentials in `~/.m2/settings.xml`. The presence of `BambooDetector`
in core confirms the pipeline is **Bamboo**, so the deploy almost certainly happens from a
Bamboo plan on merge to `master` rather than from anyone's laptop.

**If you want to confirm the real setup, look for:** `distributionManagement` in the real
`pom.xml`, the Bamboo plan's Maven task goals, and the Nexus/Artifactory URL in
`~/.m2/settings.xml` on your work machine.

### 6.7 Running the suite (Tier 3)

```bash
mvn clean test -Denv=QA5 -Dprofile=default
```

| Flag | Effect | Required |
|---|---|---|
| `-Denv=QA5` | Selects `Config/env/QA5.xml` | **Yes** — throws without it |
| `-Dprofile=default` | Selects `config/profile/default.xml` | No — defaults to `default` |
| `-Dcucumber.filter.tags="@UI"` | Tag filter | No |

---

## 7. How to Extend the Framework

The payoff of the whole design — most changes need **no Java at all**.

| Goal | What you touch | Java? |
|---|---|---|
| **New DB query** | Drop `resources/sql/<DB>/<query_name>.sql`. The existing step `Given the following "<query name>" exists in the "<DB>" database` finds it by convention. | **No** |
| **New retry timing** | Add `OutputTracker.<Name>.MaxIterations` / `.IntervalSeconds` to profile XML | **No** |
| **New database** | Add `Database.<ID>.Host` / `.DBName` to env XML | **No** |
| **New environment** | New `Config/env/QA7.xml`, run with `-Denv=QA7` | **No** |
| **New date format** | Add to `DateProfiles` map | 1 line |
| **New feed source** | 3-line method in `FeedStep` + template dir + `<mode>.<SOURCE>.<dest>` config key | Minimal |
| **New data source for retry** | Implement `DataExtractor.getData()` | 1 method |
| **New screen / page object** | `raft-gloss-framework` — **not core** | Yes, Tier 2 |

### The convention that makes SQL free

```java
private String queryFunctionSQLFile(String queryFunction, String databaseType) {
    return "resources/sql/" + databaseType + "/"
         + queryFunction.replaceAll(" ", "_").toLowerCase() + ".sql";
}
```

`Given the following "Trade Details" exists in the "GIN" database`
→ `resources/sql/GIN/trade_details.sql`

**The Gherkin sentence *is* the file path.** A tester adds coverage by writing a `.sql` file and
a feature — never opening an IDE. This is the strongest single idea in the framework and worth
imitating anywhere else you build automation.

---

## 8. Known Issues

Things I would verify against the authoritative `raft-core` before relying on them.

### 8.1 `TestDataManager.getInstance()` is not thread-safe

```java
private static HashMap<Integer, TestDataManager> testDataMgr = new HashMap<>();
```

A plain `HashMap` mutated from every thread. Three separate concerns:

1. `HashMap` under concurrent write can corrupt or infinite-loop. `Hooks` uses
   `ConcurrentHashMap` for the identical pattern — the codebase is inconsistent with itself.
2. The `ThreadLocal` inside the method is a **no-op**: created, set, immediately read, discarded
   on every call. It does nothing that `new TestDataManager()` wouldn't.
3. `testResLocation` is `private static` but assigned via `this.` from an instance method — so
   parallel threads race on it.

Only matters under `-Dcucumber.execution.parallel.enabled=true`. Worth knowing whether parallel
execution is actually used.

### 8.2 `SQLManager` has two file loaders that disagree

| Method | Loads via | Path type |
|---|---|---|
| `setSQLFile()` | `new File(path)` | filesystem, relative to CWD |
| `prepareQueryFromFile()` | `getResourceAsStream(path)` | classpath |

`SQLStep` uses the first; `DBValidator` uses the second. The same logical path resolves
differently depending on the entry point. `SQLManagerTest` passes an **absolute filesystem
path** to `prepareQueryFromFile`, which suggests the classpath version may be a reconstruction
error on my part.

### 8.3 `OutputTracker.checkOutput()` does not throw

Documented in [§4.3](#43-coredatatracker--the-retry-engine). Returns
`"Output not found within specified iterations!"` on failure. Callers **must** assert.

### 8.4 Minor

- `Hooks` attaches screenshots as `"img/png"` — the correct MIME type is `image/png`. Some
  report renderers will not display it inline.
- `WebPage.goToSection()` in this copy has a hardcoded BBC URL and ignores its `sectionName`
  argument. No caller exists in core; likely scaffolding.
- Three test classes do not compile against the current core: `ConfigTest`
  (`FileUtils.write/delete` statics removed), `SQLManagerTest` (`List<Map>` vs `DataTable`),
  `TemplaterTest` (two-arg `process`).
- Six step classes remain empty stubs: `CommonSteps`, `CaptureFixture`, `DateBuilderTestStep`,
  `TemplateGenerationStep`, `BulkLoaderStep`, `LoginStep`.

---

## 9. Domain Glossary

| Term | Meaning |
|---|---|
| **RAFT** | SMBC's test-automation framework (this project) |
| **Gloss** | Broadridge Gloss — the post-trade processing platform under test |
| **GIN** | Upstream trade-capture database (SQL Server) |
| **SUMO** | Downstream settlement database (SQL Server) |
| **TOMS** | Bloomberg's Trade Order Management System — a feed source |
| **BBGTOMS** | Bloomberg→TOMS message template directory |
| **ULLINK / Leversys** | Third-party trading platforms; file-based feed sources |
| **SWIFT** | Interbank messaging standard used for confirmations (MT540s etc.) |
| **Four Eye Verification** | Control requiring a second user to approve an action |
| **Test Cycle** | Random 4-char ID grouping one run's artifacts; sticky across runs |
| **Bamboo** | Atlassian CI server used by SMBC |
| **Save as** | RAFT syntax for capturing an unknowable runtime value |

---

## Appendix — One-Page Summary

> Use this to explain RAFT to someone in five minutes.

1. **RAFT is a library, not an app.** Three tiers: `raft-core` (engine) → `raft-gloss-framework`
   (Gloss knowledge) → `raft-gloss-test` (features + config). Shared as a Maven JAR,
   `com.smbc.raft:raft-core`.

2. **Feature files contain tokens, not values.** `<TC01.TradeRef>`, `TODAY+1`, `<$Env.X>`,
   `Save as <X>`. `DataTransformer` resolves them forward, and converts back to tokens before
   comparing — so failure messages are readable and dynamic refs cause no noise.

3. **Everything async goes through `OutputTracker`.** Poll, compare, retry on a named config
   timing. `DataExtractor` is one interface (`getData(): DataTable`) so SQL, web tables, and
   pages all reuse the same retry engine.

4. **`Save as <X>` captures values you can't know in advance** — matches the row on the other
   columns, remembers the unknown one, makes it available to later steps.

5. **Convention over code.** The Gherkin sentence maps directly to a `.sql` filename; the
   scenario URI maps directly to a results folder. Adding test coverage usually means writing a
   `.sql` file and a `.feature` file — no Java, no rebuild, no release.
