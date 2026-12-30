# RecipeHub CI implementation plan

## Scope and platform

The 2026-12-30 request authorizes the local CI implementation revision. The
platform is GitHub Actions. Its supported reusable-workflow mechanism requires
workflow files to be under `.github/workflows/`; GitHub does not load a main
workflow or reusable workflow from `ci/`. Keep pipeline/job YAML in
`.github/workflows/` and keep `ci/` for scanner rules and style configuration.

The pipeline uses one reusable YAML workflow per gate and an orchestrator
with explicit `needs`. Jobs run on `ubuntu-24.04`, use least permissions, and
pin third-party actions to full commit SHAs directly in workflow YAML.
No Python helper, Python test, local CI script, repository secret, registry
push, deployment, or production service is part of the CI job implementation.
Dependency caching is disabled so trust depends only on the current run's
lockfiles and pinned tools.

## Delivery order

1. **Lint and source security:** run actionlint, Checkstyle, ESLint,
   TypeScript, ShellCheck, Compose config validation, Semgrep, Trivy dependency
   scanning, and redacted Gitleaks history/working-tree scans.
2. **Tests:** run backend/frontend unit tests and backend integration tests
   separately. The integration workflow provisions only its own pinned
   PostgreSQL service, creates the existing synthetic test databases/roles,
   and checks connectivity before the Maven integration profile.
3. **Quality and build:** run SpotBugs after test gates, then package backend
   modules and build the frontend.
4. **Image gates:** build four app images from the checked-out SHA, export a
   same-run artifact, then load and scan those images alongside the immutable
   gateway and PostgreSQL image references. Vulnerability findings are
   report-only; scanner errors, missing reports, and image secret findings
   fail.
5. **Aggregate check:** `Required` runs even when another job fails or skips
   and passes only when every required result equals `success`.

The workflow does not use a deployment job. DAST remains deferred until a
safe ephemeral application target and a pinned/approved DAST tool are
available. A static-asset-only scan is not represented as full API DAST.

## Validation and rollout boundary

Local validation is limited to commands that do not access production:

- `npm --prefix frontend ci`
- `npm --prefix frontend run test:ci`
- `npm --prefix frontend run lint`
- `npm --prefix frontend run typecheck`
- `./backend/mvnw -B -f backend/pom.xml -Pci-unit,ci-coverage test`
- `./backend/mvnw -B -f backend/pom.xml -Pci-quality compile spotbugs:spotbugs spotbugs:check`
- `docker compose --env-file /dev/null config --quiet`

GitHub Actions syntax validation must cover every workflow, and the project
test/build gates must pass before any owner considers remote rollout. This
change does not alter branch protection, default branch, GitHub repository
settings, runner billing, artifact quotas, registry state, or deployment
configuration. Those actions remain separately owner-controlled.
