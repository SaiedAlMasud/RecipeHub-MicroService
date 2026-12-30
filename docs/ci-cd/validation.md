# Local validation

Install checksum-verified CLI binaries with `python3 ci/install-validation-tools.py <directory>` and add that directory to your PATH. The installer verifies the Trivy release signature against the pinned publisher workflow identity.

The lint check names are `java`, `eslint`, `typescript`, `shell`, `dockerfile`, `actions`, and `compose`. Run `./ci/lint.sh <check>` for a single check. Run `python3 ci/lint-report.py <check>` to also write the elapsed time and exit status to `backend/target/ci-quality/<check>.json`.

Run `./ci/quality.sh` for SpotBugs on production bytecode. Its sanitized report is `backend/target/ci-quality/spotbugs.json`. Priority 1 findings block under the approved policy.

Hadolint reports the existing DL3008 warning for the backend Dockerfile’s curl installation. ESLint reports the existing React Fast Refresh warning.

Run `./ci/security/check-secrets.sh` and `./ci/security/check-source.sh` from a disposable checkout of the candidate commit. Use the versions from `ci/toolchain.lock.json`. The source scan requires local Docker, Trivy, Java and Maven. The secret scan requires Gitleaks and full available Git history. Reports default to `backend/target/ci-security/`. Zero indicates success. Any nonzero status blocks, including scanner errors and incomplete report inputs. Raw scanner outputs stay in private temporary directories. Treat the reports as public data and retain them for 14 days when integrated with GitHub Actions.

CI-10 reports dependency and image vulnerabilities at every severity, including HIGH, CRITICAL and unfixed findings. Preserve every finding in the sanitized reports. Scanner failures, missing or stale databases, incomplete inventories and missing mandatory reports still fail validation.

Trivy compares all direct and transitive Maven coordinates against both the effective dependency tree and the temporary per-module CycloneDX inventory. It scans the committed npm lockfile with development dependencies included and compares detected inventory to lockfile entries. A registry advisory gap can still produce zero matches. The Java database and the main Trivy vulnerability database are both required and checked for freshness. The Java database is fetched from Aqua Security’s public ECR mirror. Its download and extraction require several gigabytes of free space on the cache filesystem. The default source scan uses the ignored backend build directory for this reason. Set `TRIVY_CACHE_DIR` to a dedicated cache directory for repeated scans. Trivy's configuration scan covers supported Dockerfiles. Compose isolation and Nginx routing parity are separate checks.

CI-21 exceptions apply only to existing finding-based blocking gates. Dependency and image vulnerability findings need no exception and stay visible. Exceptions are versioned and start empty. Their identity fields match complete scanner findings. Approval must come from the owner. Expiry is exclusive in UTC and can be at most 30 calendar days from approval. Genuine credentials require remediation and rotation or revocation.

The frontend Nginx final stage runs as the image's `nginx` user. Nginx listens on container port 8080 and uses `/tmp` for writable state. Compose publishes port 5173 on loopback and checks the frontend health endpoint directly.

## Local regression evidence

The disposable PostgreSQL run passed all 229 backend tests, with 56 unit and 173 integration identities that matched the unfiltered inventory. The partition Maven runs took 9.4 seconds and 97 seconds. JaCoCo class fingerprint verification and the aggregate report passed. Vitest V8 passed 105 tests in 6.55 seconds. The host verification, host E2E, and Docker E2E commands passed. Docker E2E exercised frontend health, the SPA fallback, and the API proxy on external port 5173.

The regular vulnerability database recognized all 146 resolved coordinates per Maven service and 288 npm package coordinates. The infrastructure rescan reported the frontend Dockerfile’s LOW missing image health check finding. Compose defines the frontend health check. SpotBugs recorded 77 medium and 13 low findings in a 22,075-byte sanitized report. The candidate Gitleaks check took 8.8 seconds and found no leaks. The synthetic Gitleaks and Semgrep fixtures blocked as expected.

| Local check | Elapsed seconds |
|---|---:|
| Checkstyle | 1.88 |
| ESLint | 2.70 |
| TypeScript | 2.30 |
| ShellCheck | 0.50 |
| Hadolint | 0.08 |
| actionlint fixture | 0.02 |
| Compose structure and Nginx parity | 0.30 |
| SpotBugs with production compilation | 15.54 |
| Gitleaks on the candidate and available history | 8.76 |

The complete source gate passed in 12.74 seconds with warm, validated databases and produced a 359-byte Trivy report and a 3-byte Semgrep report. The cold Java database refresh on the disk-backed cache took about 2 minutes 35 seconds and left a 1.6 GB Java database alongside the 1.9 GB vulnerability database. The earlier registry stream and temporary-filesystem extraction failures blocked validation until the disk-backed retry succeeded.

## Phase 4 local image validation

Use a fresh report directory, a disk-backed Trivy cache containing both fresh databases, and the verified CLI binaries on PATH. Run `./ci/docker-images.sh <report-directory> <cache-directory> --verify-rebuild` from a clean commit. The command uses a temporary Buildx builder, the locked BuildKit and backend base images, and a Git snapshot as the build context. It tags each application image with the full commit SHA and checks Buildx's manifest or configuration digest against the local image ID. The repeat mode verifies that a second build with the same inputs produces the same image ID using the builder's cache. It does not claim cold byte-for-byte reproducibility.

The command resolves the two Compose pins to Linux AMD64 manifest digests and scans all six immutable local image IDs. Each image has a CycloneDX SBOM and a vulnerability JSON report. The summary contains image IDs, severity counts and scan timings. Vulnerabilities of any severity are report-only. Missing or malformed reports, image or SBOM identity mismatches, scanner or database failures, and image secret findings fail the command. The output directory must be new or empty, which prevents prior reports from masquerading as current results.

The approved Phase 5 skip retires image archives, inter-job transfer and scan receipts. The existing Docker E2E script remains the local functional regression check.
