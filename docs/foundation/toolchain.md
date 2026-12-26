# RecipeHub — Toolchain and Versions

**Date:** 2026-12-26  
**Step:** Foundation Step 3 (toolchain and versions)

## Approved versions

| Component | Approved version |
|---|---|
| Java | 21 |
| Maven | 3.9.12 |
| Nginx | 1.28.3 |
| Node.js | 22.24.0 |
| npm | 10.9.9 |
| PostgreSQL | 18.7 |
| Spring Boot | 4.2.1 |

## Local verification

| Component | Command | Observed |
|---|---|---|
| Java runtime | `java -version` | `openjdk 21.0.13.1 2026-11-17` (Java 21) |
| Java compiler | `javac -version` | `javac 21.0.13.1` |
| Maven | `mvn -version` | `Apache Maven 3.9.12` (running on Java 21.0.13.1) |
| Nginx | `nginx -v` | `nginx/1.28.3 (Ubuntu)` |
| Node.js (current shell) | `node -v` | `v22.22.1` (`/usr/bin/node`) |
| npm (current shell) | `npm -v` | `npm: command not found` |
| Node.js (nvm install) | `~/.nvm/versions/node/v22.24.0/bin/node -v` | `v22.24.0` (not active on PATH) |
| npm (nvm install) | `~/.nvm/versions/node/v22.24.0/bin/npm -v` | `10.9.9` (not active on PATH) |
| PostgreSQL client | `psql --version` | `psql (PostgreSQL) 18.7 (Ubuntu 18.7-0ubuntu0.26.04.1)` |
| `JAVA_HOME` | `echo "$JAVA_HOME"` | *(empty / unset)* |

## Notes and mismatches

- **Node.js mismatch:** the current shell resolves `node` to `/usr/bin/node` = `v22.22.1`, while the
  approved version `22.24.0` is installed via nvm at `~/.nvm/versions/node/v22.24.0` but is not active
  on PATH in this shell.
- **npm not available:** `npm` is not found on the current PATH. The approved npm `10.9.9` is installed
  at `~/.nvm/versions/node/v22.24.0/bin/npm` but is not active unless nvm is loaded and Node 22.24.0 is
  selected.
- **`JAVA_HOME` is unset:** Java 21 is on `PATH` (`/usr/lib/jvm/java-21-openjdk-amd64/bin/java`), and
  Maven detects it, but the `JAVA_HOME` environment variable is not configured.
- **Spring Boot 4.2.1** is the approved backend framework version; it is not an installed system tool
  and will be pinned in the Maven build in a later foundation step.

## Node version pin

`.nvmrc` at the repository root pins Node.js to `22.24.0`.
