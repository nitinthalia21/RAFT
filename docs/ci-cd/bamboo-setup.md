# RAFT Core – CI/CD (GitHub → Bamboo → Nexus)

All build logic lives in `pom.xml`. Every Bamboo task is a single Maven command, so any
failure can be reproduced locally by running the same command.

## Versioning

| Where | Version | Published to |
|---|---|---|
| `pom.xml` `<revision>` | next version + `-SNAPSHOT` (e.g. `1.1.0-SNAPSHOT`) | – |
| `develop` build | `1.1.0-SNAPSHOT` | `SMBC-GB-HostedMaven-snapshots` |
| Release stage (manual, `main`) | `1.1.0` (from `release.version`) | `SMBC-GB-HostedMaven-releases` |

Semantic versioning: MAJOR = breaking API change, MINOR = new features, PATCH = fixes only.
After a release, raise `<revision>` on `develop` to the next `-SNAPSHOT` in a normal PR.

Every jar carries `Implementation-Version`, `Build-Number` and `Git-Commit` in
`META-INF/MANIFEST.MF`, so any jar can be traced to its Bamboo build and commit.

## Bamboo plan (configured in the UI)

### Repository
- Link the GitHub repo `SMBCBI-ITSD-QA-raft-core`, default branch `develop`.
- **Branches** tab: enable automatic plan-branch creation for new branches / pull requests,
  delete inactive branches after 7 days.

### Plan variables
| Name | Value |
|---|---|
| `nexus.user` | Nexus service account |
| `nexus.password` | Nexus service account password (masked) |
| `release.version` | `0.0.0` (placeholder, overridden on "Run customized") |

If the agent JVM does not trust the Nexus certificate, add an environment variable to each
Maven task: `MAVEN_OPTS=-Djavax.net.ssl.trustStore=bin/nexus.jks`.

Common Maven flags used below (`$COMMON`):
```
-B -e --no-transfer-progress -s ci/settings.xml -Dbuild.number=${bamboo.buildNumber} -Dgit.commit=${bamboo.planRepository.revision}
```

### Stage 1 – Build & Test (automatic, all branches)
- Task: **Source Code Checkout**
- Task: **Maven 3.x** – `clean verify $COMMON`
- Artifacts: `target/surefire-reports/**`, `target/cucumber-reports/**`, `target/*.jar`
- Parse test results from `target/surefire-reports/*.xml`

### Stage 2 – Publish Snapshot (automatic, `develop` only)
- Task: **Maven 3.x** – `deploy -DskipTests $COMMON`
- Condition: plan branch = `develop` (task condition "Variable" `planRepository.branchName` equals `develop`)

### Stage 3 – Release (manual, `main` only)
Started with **Run → Run customized**, setting `release.version` (e.g. `1.1.0`).
- Task: **Maven 3.x** – `clean deploy -Prelease -Drevision=${bamboo.release.version} $COMMON`
- Task: **VCS Tagging** – tag `v${bamboo.release.version}`
- Condition: plan branch = `main`

The `release` profile fails the build if the version or any dependency is a SNAPSHOT.
Nexus releases repository must have redeploy disabled so a released version cannot be overwritten.

## Debugging a failed build
1. Open the failed job log; `-e` prints the full stack trace of the failing plugin.
2. Run the same command locally (drop `-s ci/settings.xml` unless you are deploying).
3. Test failures: open the `surefire-reports` / `cucumber-reports` artifacts on the build result.
