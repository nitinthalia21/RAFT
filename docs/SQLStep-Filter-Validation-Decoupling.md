# SQLStep: Decoupling Filter Columns from Validation Columns

**Status:** Proposed (not yet applied to the codebase)
**Files affected:** `src/main/java/com/smbc/raft/core/db/SQLManager.java`,
`src/main/java/com/smbc/raft/steps/db/SQLStep.java`

---

## 1. Objective

Decouple filter columns from output-validation columns in `SQLStep`. Currently, the same
`DataTable` header is used both to build the `WHERE` clause and to restrict the `SELECT` list,
so a record can only be validated using the same fields used to find it. This blocks scenarios
like SFTR COR, where a record is located by `UTI` but validated using unrelated fields
(`action_type`, `sftr_submission_status`, `Trade_Event_Reason`).

## 2. Requirement (what triggered this)

The SFTR COR flow needs to:

1. **Locate** a record using one field — e.g. `UTI`.
2. **Validate** it using a completely different set of fields — e.g.
   `action_type = EROR`, `sftr_submission_status = Not Reported`, `Trade_Event_Reason = <value>`.

Example scenario:

```gherkin
Given I check the following "ma trade details" in the "SFTR" database
  | UTI                |
  | <CapturedTradeUTI> |
Then the following output must be present
  | action_type | sftr_submission_status | Trade_Event_Reason |
  | EROR        | Not Reported           | <ExpectedReason>   |
```

Today, this fails (or silently drops columns) because the filter step and the validation step
are not independent.

## 3. Root cause

`SQLStep.createDynamicQuery()` does two things with one input table:

```java
sqlManager.applyFilter(filterCriteria);               // builds WHERE — correct
sqlManager.applySelectColumn(filterCriteria.row(0));   // also rewrites SELECT — wrong
```

`SQLManager.applySelectColumn()` **mutates** the in-memory query string, permanently narrowing
the `SELECT` list down to only the columns present in whatever `DataTable` it was last given.

`dbQuery()` (the `Given` step) calls `createDynamicQuery()`, which immediately narrows `SELECT`
to the filter columns (e.g. just `UTI`). When `sqlOutputCheck()` (the `Then` step) later tries
to project `action_type`, `sftr_submission_status`, etc., those columns no longer exist in the
already-narrowed `SELECT` list.

Making it worse: `prepareSelectPartOfTheQuery()` silently skips any header column it can't find
in the template — no error, no warning. The test just fails with a confusing data mismatch.

**In short:** one shared, mutable SELECT list is being used for two independent purposes
(locating a record vs. validating a record), and the second purpose always loses.

## 4. Design principle

> The SELECT projection must be a pure function of (template, expected-output header) — never a
> mutation applied during filtering.

```
Given step  → apply WHERE/filter only — do not touch SELECT
Then step   → build SELECT fresh, from the expected-output header, against the ORIGINAL template
```

This makes filter columns and validation columns fully independent, for any application using
`SQLStep` — not just SFTR.

## 5. Scope / compatibility

- Only the `dbQuery()` + `sqlOutputCheck()` pair changes.
- `createDynamicQuery()` itself is **left untouched**, because it is also used by
  `runQueryGINTrade()`, `runQueryGINSecurity()`, and `verifyData()` — those one-step flows keep
  their exact current (filter columns == output columns) behaviour.
- No Gherkin grammar changes, no new step definitions, no `.sql` template changes required
  (as long as every column a scenario validates is already declared in the template's `SELECT`
  list).

---

## 6. Proposed code changes

### 6.1 `SQLManager.java`

**a) Add a non-mutating projection method**

Needed so the validation step can build a projected query without destroying the original
template state (so it can be called repeatedly / independently of the filter step).

```java
// NEW — add after applySelectColumn()

/** Sentinel used in expected-output headers to mean "keep the template's full SELECT list". */
public static final String ALL_COLUMNS = "?";

/**
 * Returns the query projected onto {@code columns} WITHOUT mutating this.sqlQuery.
 * Used by the validation step so filtering and output-column selection stay independent.
 */
public String withSelectColumns(List<String> columns) {
    String query = this.sqlQuery;
    int select_idx = query.indexOf("SELECT");
    int from_idx = query.indexOf("FROM");
    while (!(select_idx < 0)) {
        String partQuery = query.substring(select_idx, from_idx);
        String newQuerySegment = prepareSelectPartOfTheQuery(partQuery, DataTable.create(Arrays.asList(columns)));
        query = query.replace(partQuery, newQuerySegment);
        select_idx = query.indexOf("SELECT", select_idx + 1);
        from_idx = query.indexOf("FROM", from_idx + 1);
    }
    return query;
}
```

**b) Re-express the existing mutating method in terms of it** (avoids duplicated logic; keeps
`createDynamicQuery()`'s existing behaviour byte-for-byte identical):

```java
// BEFORE
public void applySelectColumn(List<String> params) {
    int select_idx = sqlQuery.indexOf("SELECT");
    int from_idx = sqlQuery.indexOf("FROM");
    while (!(select_idx < 0)) {
        String partQuery = sqlQuery.substring(select_idx, from_idx);
        String newQuerySegment = prepareSelectPartOfTheQuery(partQuery, DataTable.create(Arrays.asList(params)));
        sqlQuery = sqlQuery.replace(partQuery, newQuerySegment);
        select_idx = sqlQuery.indexOf("SELECT", select_idx + 1);
        from_idx = sqlQuery.indexOf("FROM", from_idx + 1);
    }
}

// AFTER
public void applySelectColumn(List<String> params) {
    this.sqlQuery = withSelectColumns(params);
}
```

**c) Fail loudly instead of silently dropping unmatched columns** — `prepareSelectPartOfTheQuery()`:

*Why:* today, if an expected column isn't declared in the template's `SELECT` list, it is
dropped with no error, so `CompareDataTable` fails with a confusing mismatch instead of a clear
"column not found" message.

```java
// BEFORE
private String prepareSelectPartOfTheQuery(String SQL_TEMPLATE, DataTable expectedOutput) {
    LinkedHashMap<String, String> column_details = new LinkedHashMap<>();
    StringBuilder queryBuilder = new StringBuilder("SELECT\n");
    boolean firstColumn = true;
    List<String> headers = expectedOutput.row(0);
    for (String column : headers ) {
        int startIndex = SQL_TEMPLATE.indexOf("\"" + column + "\"");
        if (startIndex != -1) {
            int endIndex = SQL_TEMPLATE.indexOf("\n", startIndex);
            if (firstColumn) {
                queryBuilder.append("    ");
                firstColumn = false;
            } else {
                queryBuilder.append("   ,");
            }
            queryBuilder.append(SQL_TEMPLATE, startIndex, endIndex + 1);
        }
    }
    return queryBuilder.toString();
}

// AFTER
private String prepareSelectPartOfTheQuery(String SQL_TEMPLATE, DataTable expectedOutput) {
    LinkedHashMap<String, String> column_details = new LinkedHashMap<>();
    StringBuilder queryBuilder = new StringBuilder("SELECT\n");
    boolean firstColumn = true;
    List<String> headers = expectedOutput.row(0);
    List<String> unmatchedColumns = new ArrayList<>();

    for (String column : headers) {
        int startIndex = SQL_TEMPLATE.indexOf("\"" + column + "\"");
        if (startIndex != -1) {
            int endIndex = SQL_TEMPLATE.indexOf("\n", startIndex);
            if (firstColumn) {
                queryBuilder.append("    ");
                firstColumn = false;
            } else {
                queryBuilder.append("   ,");
            }
            queryBuilder.append(SQL_TEMPLATE, startIndex, endIndex + 1);
        } else {
            unmatchedColumns.add(column);
        }
    }

    if (!unmatchedColumns.isEmpty()) {
        throw new IllegalArgumentException(
            "Column(s) " + unmatchedColumns + " are not declared in the SQL template's SELECT list.");
    }

    return queryBuilder.toString();
}
```

**d) Minor reliability fix (optional, same file)** — `prepareAdditionalParamsForQuery()` compares
`String` values with `==` instead of `.equals(...)` (lines using
`colum_details.get(columnName).get(1) == "="` / `"LIKE"`). This only works today because the
literals happen to be interned; `.equals()` is the correct, safe comparison.

```java
// BEFORE
if (colum_details.get(columnName).get(1) == "=") { ... }

// AFTER
if (colum_details.get(columnName).get(1).equals("=")) { ... }
```
(apply to all 4 occurrences in the method)

---

### 6.2 `SQLStep.java`

**a) `dbQuery()` — filter only, never touch SELECT**

*Why:* this is the actual fix for the core requirement. The `Given` step must only narrow rows
(`WHERE`), never narrow columns (`SELECT`).

```java
// BEFORE
@Given("I check the following {string} in the {string} database")
public void dbQuery(String queryFunction, String databaseType, DataTable filterCriteria) {
    createDynamicQuery(queryFunctionSQLFile(queryFunction, databaseType), filterCriteria);
    this.databaseType = databaseType;
}

// AFTER
@Given("I check the following {string} in the {string} database")
public void dbQuery(String queryFunction, String databaseType, DataTable filterCriteria) {
    requireDatabaseType(databaseType);
    this.databaseType = databaseType;

    filterCriteria = transformDataTable(filterCriteria);
    sqlManager = new SQLManager();
    sqlManager.setSQLFile(queryFunctionSQLFile(queryFunction, databaseType));
    sqlManager.applyFilter(filterCriteria);
    Hooks.getScenario().log("Prepared filter query:\n" + sqlManager.getSQLQuery());
}
```

**b) `sqlOutputCheck()` — independent SELECT projection + normalize expected output**

*Why:* two defects fixed at once —
1. SELECT list is now built fresh from the expected-output header against the untouched
   template (the core fix), instead of narrowing an already-narrowed query.
2. `expectedOutput` was never passed through `transformDataTable()` on this path (unlike the
   sibling method `checkSQLOutput()`), so `<token>` references and `TODAY`-style date values
   were never resolved before comparison. This is a latent bug fixed as part of the same change.

```java
// BEFORE
@Then("the following output must be present")
public void sqlOutputCheck(DataTable expectedOutput) {
    if (!(expectedOutput.row(0).get(0).equals("?"))) {
        sqlManager.applySelectColumn(expectedOutput.row(0));
    }
    verifySQLOutput(this.databaseType, sqlManager.getSQLQuery(), expectedOutput);
}

// AFTER
@Then("the following output must be present")
public void sqlOutputCheck(DataTable expectedOutput) {
    requireQueryPrepared();

    expectedOutput = transformDataTable(expectedOutput);

    String query = expectedOutput.row(0).get(0).equals(SQLManager.ALL_COLUMNS)
            ? sqlManager.getSQLQuery()
            : sqlManager.withSelectColumns(expectedOutput.row(0));

    Hooks.getScenario().log("Validation query:\n" + query);
    verifySQLOutput(this.databaseType, query, expectedOutput);
}
```

**c) New guard-clause helper methods**

*Why:* if `Then` runs before `Given` (wrong scenario order, or a missing step), today's failure
is a raw `NullPointerException` (for `sqlManager`) or an opaque database-config lookup error (for
a null/blank `databaseType`). These guards turn that into a clear, actionable error message.

```java
// NEW — add as private methods in SQLStep

private void requireDatabaseType(String databaseType) {
    if (databaseType == null || databaseType.isBlank()) {
        throw new IllegalStateException("Database type is not configured for this step.");
    }
}

private void requireQueryPrepared() {
    if (sqlManager == null) {
        throw new IllegalStateException(
            "No SQL query has been prepared. Run the 'I check the following \"<query>\" in the \"<db>\" database' "
          + "step before validating output.");
    }
    requireDatabaseType(this.databaseType);
}
```

**d) `runQueryUsingParams()` — literal token replacement**

*Why:* `replaceAll` treats both its search pattern AND its replacement string using regex rules.
If a parameter value (e.g. a UTI or reference containing `$`, `\`, or other regex metacharacters)
is substituted in, the resulting SQL can be silently corrupted. `replace()` is purely literal on
both sides.

```java
// BEFORE
outputSQLQuery = outputSQLQuery.replaceAll("\\{" + key + "\\}", feedDetail.get(key));

// AFTER
outputSQLQuery = outputSQLQuery.replace("{" + key + "}", feedDetail.get(key));
```

**e) `verifySQLOutput()` — remove duplicate logging**

*Why:* previously the prepared query was logged inconsistently across different call paths
(sometimes at construction time, sometimes again inside `verifySQLOutput()`). Since the query is
now always logged once at the point it is built (`dbQuery()` / `sqlOutputCheck()` above), the
second log call here is redundant and removed for consistency.

```java
// BEFORE
private void verifySQLOutput(String dbType, String sqlQuery, DataTable expectedOutput) {
    DataBaseManager dbMgr = DataBaseManager.connect(dbType);
    DataTable actualOutput = dbMgr.queryOutput(sqlQuery);
    Hooks.getScenario().log(sqlQuery);
    CompareDataTable compareDataTable = new CompareDataTable();
    compareDataTable.compare(expectedOutput, actualOutput);
}

// AFTER
private void verifySQLOutput(String dbType, String sqlQuery, DataTable expectedOutput) {
    DataBaseManager dbMgr = DataBaseManager.connect(dbType);
    DataTable actualOutput = dbMgr.queryOutput(sqlQuery);
    CompareDataTable compareDataTable = new CompareDataTable();
    compareDataTable.compare(expectedOutput, actualOutput);
}
```

**f) Left untouched (and why)**

| Method | Reason |
|---|---|
| `createDynamicQuery()` | Compatibility path — existing GIN/DWH one-step checks must keep filter-columns == output-columns behaviour |
| `runQueryGINTrade()`, `runQueryGINSecurity()`, `verifyData()`, `checkSQLOutput()`, `waitQueryDatabase()` | All consume `createDynamicQuery()` / `applySelectColumn()` directly — no change needed, no behaviour change expected |

---

## 7. Example after the fix

```gherkin
Given I check the following "ma trade details" in the "SFTR" database
  | UTI                |
  | <CapturedTradeUTI> |
Then the following output must be present
  | action_type | sftr_submission_status | Trade_Event_Reason |
  | EROR        | Not Reported           | <ExpectedReason>   |
```

Template contract (e.g. `resources/sql/SFTR/ma_trade_details.sql`): the `SELECT` block must
declare every column any scenario may filter on *or* validate. `UTI` only needs to appear in the
`--FILTER_CRITERIA` block; `action_type`, `sftr_submission_status`, `Trade_Event_Reason` only
need to appear in the `SELECT` block. They are now fully independent of each other.

## 8. Why this approach (not SFTR-specific)

- `dbQuery()` / `sqlOutputCheck()` are generic steps, parameterized by `{queryFunction}` and
  `{databaseType}` — not tied to any one application.
- Any application (GIN, COR-1/COR-2, future ones) using this step pair with a template that has
  more SELECT columns than filter columns benefits automatically — no per-application
  configuration needed.
- The one-step compatibility path (`createDynamicQuery()`) is untouched, so existing scenarios
  across all applications keep their current behaviour unless they explicitly use the
  `dbQuery()` + `sqlOutputCheck()` pair.

## 9. Validation before merge

- Run `SQLManagerTest` and the existing GIN/SFTR feature suite.
- Confirm no scenario relied on the old silent-skip behaviour (a column quietly dropped instead
  of raising an error) or on expected-output tokens *not* being resolved on the
  `sqlOutputCheck()` path — both are now fixed, which is a behaviour change for any scenario that
  was accidentally depending on the old (buggy) behaviour.
