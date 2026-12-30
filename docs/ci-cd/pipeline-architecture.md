# RecipeHub GitHub Actions CI architecture

## Platform-supported layout

RecipeHub uses GitHub Actions. GitHub discovers workflow and reusable-workflow
files only from `.github/workflows/`; a workflow cannot natively include a
reusable job YAML from `ci/`. The supported layout is therefore:

```text
.github/workflows/
├── ci.yml
├── application-build.yml
├── container-scan.yml
├── docker-image-build.yml
├── integration-tests.yml
├── lint.yml
├── quality.yml
├── sast.yml
├── sca.yml
├── secrets.yml
└── unit-tests.yml
ci/
├── checkstyle.xml
└── security/semgrep/rules.yml
```

`ci.yml` is the orchestrator. Each other workflow has one `workflow_call` job
for one gate and is referenced with GitHub's supported reusable-workflow
syntax. `ci/` contains scanner rules and Checkstyle configuration, not workflow
definitions or executable CI helpers. Tool versions, download checksums, and
container digests are declared directly in the workflow YAML.

## Stages and dependencies

The workflow runs on pushes, pull requests, and manual dispatch. Required jobs
have no path filters, so documentation or configuration changes cannot skip a
gate. Pull-request runs may cancel superseded pull-request runs; pushes and
manual runs do not cancel one another.

```mermaid
flowchart TD
    Trigger --> Lint
    Trigger --> SAST
    Trigger --> SCA
    Trigger --> Secrets
    Trigger --> Unit
    Trigger --> Integration
    Lint --> Quality
    Unit --> Quality
    Integration --> Quality
    Unit --> AppBuild
    Integration --> AppBuild
    Quality --> AppBuild
    AppBuild --> ImageBuild
    SAST --> ImageBuild
    SCA --> ImageBuild
    Secrets --> ImageBuild
    ImageBuild --> ContainerScan
    Lint --> Required
    SAST --> Required
    SCA --> Required
    Secrets --> Required
    Unit --> Required
    Integration --> Required
    Quality --> Required
    AppBuild --> Required
    ImageBuild --> Required
    ContainerScan --> Required
```

`Required` uses `always()` and checks every mandatory result. A failure,
cancellation, missing result, or unexpected skip fails the aggregate check.
It has no checkout and no token permissions. Branch protection must require
the verified `CI / Required` context only after a real Actions run confirms
the check name.

| Workflow | Responsibility | Blocking result |
|---|---|---|
| `lint.yml` | actionlint, Checkstyle, ESLint, TypeScript, ShellCheck, Compose config validation | Any tool or validation failure |
| `sast.yml` | Pinned Semgrep CE and the reviewed local rules | Scanner error or an ERROR-severity finding |
| `sca.yml` | Maven Wrapper resolves backend dependencies; Trivy offline-scans backend/frontend dependencies, including development dependencies | Dependency resolution, scanner/database, or report failure; vulnerability findings are report-only |
| `secrets.yml` | Redacted Gitleaks scan of reachable history and checked-out files | Scanner failure or any secret finding |
| `unit-tests.yml` | Backend non-integration tests and frontend Vitest coverage | Test or report failure |
| `integration-tests.yml` | Backend integration tests with isolated job-managed PostgreSQL | Database bootstrap, connectivity, or test failure |
| `quality.yml` | SpotBugs analysis after unit/integration test gates | Analysis error or configured SpotBugs check failure |
| `application-build.yml` | Maven package and frontend production build | Build failure |
| `docker-image-build.yml` | Build four Linux/AMD64 application images from the checked-out SHA | Build or archive failure |
| `container-scan.yml` | Load same-run application image artifact, pull pinned gateway/PostgreSQL images, and run Trivy | Scanner/report/secret failure; image vulnerability findings are report-only |

The image build and container scan are separate gates, so the build exports a
same-run image archive with a 14-day retention period. Only these four
application images are transferred; the gateway and PostgreSQL images are
pulled by immutable digest in the scanning job. No registry push occurs.

## Security boundaries

- The top-level workflow grants only `contents: read`; each reusable job
  declares only the read permission it needs. `Required` declares no
  permissions. No repository secrets, OIDC, package-write, or deployment
  credentials are used.
- Actions are pinned to full commit SHAs in workflow YAML. Tool binaries are
  downloaded from versioned URLs and checked against SHA-256 values in the
  same workflow YAML. Container inputs use immutable digests declared there.
- Dependency caches are disabled to keep trust boundaries and job behavior
  straightforward; every run resolves dependencies from the pinned manifests.
- Checkout uses the event SHA and disables persisted Git credentials.
- Gitleaks scans full fetched history and the checkout with full redaction.
  Findings and scanner errors both fail; no fingerprint exceptions are used.
- Semgrep runs from the digest-pinned image with read-only source/rule mounts,
  no network, reduced capabilities, and only ERROR findings treated as a
  blocking SAST result.
- Trivy dependency and image vulnerability findings remain report-only as
  approved. A missing/stale scanner database, scanner failure, or missing
  report is not report-only. The SCA job resolves Maven dependencies first and
  uses Trivy's offline dependency scan to avoid Maven Central lookup bursts;
  Trivy still updates its vulnerability database. Trivy image secret findings
  block.
- Test credentials are synthetic and limited to the disposable job PostgreSQL
  service. No persistent database, production environment, or deployment is
  accessed.
- There is no deployment job. Deployment remains outside the authorized CI
  foundation scope.

## Deliberately deferred

DAST is not wired yet: there is no approved ephemeral target, authentication
test contract, or pinned DAST tool in the workflow configuration.
Adding a superficial scan of only static assets would not represent coverage
of the application APIs. Select and qualify a DAST target/tool separately
before adding a dedicated reusable workflow. This is not a deployment gate.
