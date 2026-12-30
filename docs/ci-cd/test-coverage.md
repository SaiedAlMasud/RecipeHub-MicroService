# CI test partitions and coverage contract

This document records the Phase 2 local implementation. It does not add GitHub
Actions workflows or publish reports. Backend unit and integration tests use the
complementary JUnit tag `integration`; untagged classes are the unit partition.
The default Maven invocation remains unfiltered. Spring Boot context, HTTP,
repository, schema, and Flyway tests are tagged integration. `AuthorClientTests`
is integration because it starts an ephemeral loopback HTTP server. JWT parsing,
key-file, token, and pure utility tests remain unit tests.

## Commands

From the repository root:

```sh
./backend/mvnw -B -f backend/pom.xml test
./backend/mvnw -B -f backend/pom.xml -Pci-unit,ci-coverage -Dci.partition=unit test
./ci/postgres-test.sh -- ./backend/mvnw -B -f backend/pom.xml -Pci-integration,ci-coverage -Dci.partition=integration test
python3 ci/verify-test-inventory.py ci/test-inventory.json backend
(cd frontend && npm ci && npm test && npm run test:ci)
./ci/merge-coverage.sh UNIT_BUNDLE INTEGRATION_BUNDLE FRONTEND_COVERAGE_BUNDLE
```

The inventory verifier compares class and method identity against the Phase 1
229-case inventory, rejects duplicates, missing or unexpected cases, and fails
if any case failed or skipped. The JUnit tag is class-level, so JUnit applies it
to parameterized and nested cases as well as ordinary methods.

## Backend coverage and runner handoff

JaCoCo 0.8.14 is opt-in under `ci-coverage`; it is compatible with the project’s
Java 21 bytecode. The Surefire argument line includes JaCoCo’s late-evaluated
agent property and retains the existing Mockito agent. Each module writes
`target/jacoco/{unit,integration}.exec`. Coverage is not enabled for the normal
local Maven command and no numerical threshold is imposed.

`ci/report.py backend --partition unit|integration` creates an allowlisted
bundle under `backend/target/ci-reports/backend/{partition}/`: one sanitized
JUnit XML per service, a `manifest.json`, SHA-256 hashes for all compiled
production classes, and (when coverage is enabled) `coverage.exec` per service.
The manifest records schema version, source revision, module counts and test
identities. Failure text, stack traces, stdout and stderr are deliberately
omitted. A failing test command must preserve its own nonzero exit status; report
generation follows separately and must not replace that status.

For separate GitHub runners, upload `backend/target/ci-reports` from each test
job as distinct artifacts named `backend-unit-reports` and
`backend-integration-reports`, preserving the relative `backend/{partition}/`
directory. Download them into separate roots and pass those roots as the first
two arguments to `ci/merge-coverage.sh`. Download the frontend artifact into
`frontend/target/ci-reports`, preserving its `frontend/` directory. Use the
approved 14-day retention. All three artifacts must come from the same source
revision and workflow run.
The coverage job checks the recorded source revision and SHA-256 map for every
production class against both partitions and a fresh compile from the same
checkout before merging. This rejects stale, mixed-revision, or mismatched
class files. It transfers execution data and manifests, never compiled classes.
The fresh checkout’s matching classes and sources are used for report
generation. Artifact metadata must also carry the full source commit and run ID.

`ci/merge-coverage.sh` merges each module’s unit and integration execution data
and first compiles production classes from the report job checkout. It rejects
source revision, tracked source digest, workflow run ID, and per-class SHA-256
mismatches. It emits:

| Report | XML | HTML |
|---|---|---|
| Auth service | `backend/target/ci-coverage/auth-service/jacoco.xml` | `backend/target/ci-coverage/auth-service/html/index.html` |
| Recipe service | `backend/target/ci-coverage/recipe-service/jacoco.xml` | `backend/target/ci-coverage/recipe-service/html/index.html` |
| Interaction service | `backend/target/ci-coverage/interaction-service/jacoco.xml` | `backend/target/ci-coverage/interaction-service/html/index.html` |
| Backend aggregate | `backend/target/ci-coverage/aggregate/jacoco.xml` | `backend/target/ci-coverage/aggregate/html/index.html` |

All XML reports include line and branch counters. Report generation fails if
execution data is absent, checksums differ, class fingerprints do not match, or
reports have no executed line data. The JaCoCo CLI is downloaded at the locked
0.8.14 URL and verified against the SHA-256 in `ci/toolchain.lock.json` before
use. Business logic is not excluded. JaCoCo’s own non-source class metadata is
not part of the source denominator.

## Frontend coverage and report safety

Vitest 5.1.2 uses the exact `@vitest/coverage-v8` 5.1.2 provider. `npm ci`
uses the committed lockfile. `npm test` remains unchanged; `npm run test:ci`
also emits V8 coverage and JUnit. Coverage includes `src/**/*.{ts,tsx}` so
untested application source is visible, and excludes only test setup, test/spec
files, and declaration files. No thresholds are configured.

The frontend bundle is written under `frontend/target/ci-reports/frontend/`:
sanitized `junit.xml`, `manifest.json`, and `coverage/{index.html,lcov.info,
coverage-summary.json}`. The HTML and JSON summary include line, branch,
function, and statement measurements. The wrapper preserves Vitest’s exit
status while generating safe diagnostics. Raw JUnit failure content remains
local and is not an artifact input.

Backend report artifacts follow `backend-{unit|integration}-reports`;
coverage/report artifacts follow `backend-coverage` and `frontend-coverage`.
All reports are tied to source SHA and workflow run ID and use the approved
14-day retention. Reports must be sanitized and checked for credential-bearing
data before upload; private keys, environment files, cookies, credentials,
unfiltered Surefire XML, raw logs, and raw Vitest diagnostics are never
artifact inputs. Failed jobs upload only successfully generated safe bundles.

## Phase 2 evidence

The Phase 1 inventory is 133 auth, 52 recipe, and 44 interaction tests. The
initial classification yields 56 unit and 173 integration cases. Final test
results, measured timings, coverage percentages and bundle sizes are recorded
in the Phase 2 completion report / local commit report, rather than asserted in
advance here.
