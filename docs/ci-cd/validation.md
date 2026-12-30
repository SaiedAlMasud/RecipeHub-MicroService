# CI validation

GitHub Actions is the CI entry point. Run the same required checks using
`workflow_dispatch`; job definitions are reusable workflows under
`.github/workflows/` and are validated with actionlint in the lint job.

The workflow has no Python-based CI scripts or test harnesses. It uses the
Maven Wrapper, npm scripts, GitHub Actions, Semgrep, Gitleaks, Trivy, Docker,
Checkstyle, SpotBugs, and ShellCheck directly from YAML-defined jobs.

## Gates

- **Lint:** actionlint, Maven Checkstyle, frontend ESLint and TypeScript,
  ShellCheck, and `docker compose config --quiet`.
- **SAST:** Semgrep CE with the repository's local rule file. Tool errors and
  ERROR findings fail the gate.
- **SCA:** Trivy scans backend and frontend dependency manifests including
  development dependencies. The Maven Wrapper resolves dependencies first;
  Trivy uses offline dependency identification to avoid Maven Central
  rate-limit failures. Vulnerability findings are report-only; resolution,
  scan errors, and missing output fail.
- **Secrets:** Gitleaks scans fetched Git history and working files with
  redaction enabled. Findings fail the gate.
- **Tests:** unit tests and PostgreSQL-backed integration tests run as
  separate workflows. Test-only PostgreSQL uses fixed synthetic credentials
  on a fresh hosted runner; no production or developer database is used.
- **Build:** Maven package and frontend build follow successful tests and
  quality analysis.
- **Images:** application image building and Trivy scanning are separate
  reusable workflows connected by a same-run artifact. Image vulnerabilities
  are report-only; tool errors, missing reports, and image secret findings
  fail.

There are no deployment credentials, registry writes, DAST target, or
deployment workflow. DAST requires a separately approved ephemeral target and
scanner before inclusion.
