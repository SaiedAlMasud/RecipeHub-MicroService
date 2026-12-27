# RecipeHub — Toolchain and Versions

**Date:** 2026-12-27  
**Step:** Foundation Step 2 (toolchain installation and dependency/version verification)  
**Pinning:** Exact versions are pinned in `backend/pom.xml`, the three service `pom.xml` files, `backend/.mvn/wrapper/maven-wrapper.properties`, `.nvmrc`, `frontend/package.json`, and `frontend/package-lock.json`.

## Approved and pinned versions

### Backend and platform

| Component | Pinned / verified version | Where pinned |
|---|---|---|
| Java | OpenJDK `21.0.13.1` (Java 21 LTS) | `JAVA_HOME`; `<java.version>21</java.version>` in `backend/pom.xml` |
| Maven | `3.9.12` | Maven Wrapper `3.4.0` (`distributionType=only-script`) in `backend/.mvn/wrapper/maven-wrapper.properties` |
| Spring Boot | `4.2.1` | Parent in `backend/pom.xml` |
| Spring Framework / Spring MVC | `7.1.1` | Managed by Spring Boot `4.2.1` |
| Hibernate ORM | `7.4.18.Final` | Managed by Spring Boot `4.2.1` |
| Hibernate Validator | `9.1.6.Final` | Managed by Spring Boot `4.2.1` |
| Tomcat (embedded) | `11.0.30` | Managed by Spring Boot `4.2.1` |
| Flyway (`flyway-core`, `flyway-database-postgresql`) | `12.11.0` | Managed by Spring Boot `4.2.1` |
| PostgreSQL JDBC driver | `42.7.15` | Managed by Spring Boot `4.2.1` |
| springdoc-openapi (`springdoc-openapi-starter-webmvc-ui`) | `3.3.1` | Explicit version in each service `pom.xml` |
| JUnit Jupiter / Mockito / AssertJ | `6.1.3` / `5.24.0` / `3.27.7` | Managed by Spring Boot `4.2.1` |
| PostgreSQL server and client | `18.7` (Ubuntu `18.7-0ubuntu0.26.04.1`) | Local environment |
| Nginx (Open Source) | `1.28.3` (Ubuntu) | Local environment; config in `infrastructure/nginx/` |
| Node.js | `22.24.0` | `.nvmrc` and local nvm install |
| npm | `10.9.9` | Bundled with Node.js `22.24.0` |
| Git | `2.53.0` | Local environment |

### Frontend direct dependencies (`frontend/package.json`, exact versions + `package-lock.json` lockfileVersion 3)

| Component | Version |
|---|---|
| React / React DOM | `19.3.1` / `19.3.1` |
| React Router DOM | `7.18.8` |
| TypeScript | `6.0.3` |
| Vite | `8.4.6` |
| `@vitejs/plugin-react` | `6.4.0` |
| Tailwind CSS / `@tailwindcss/vite` | `4.3.5` / `4.3.5` |
| ESLint / `@eslint/js` | `10.17.0` / `10.0.1` |
| typescript-eslint | `8.77.0` |
| `eslint-plugin-react-hooks` / `eslint-plugin-react-refresh` | `7.1.1` / `0.5.8` |
| `globals` | `17.15.1` |
| Vitest | `5.1.2` |
| `@testing-library/react` / `jest-dom` / `user-event` | `16.3.3` / `8.0.0` / `14.6.15` |
| `jsdom` | `31.3.0` |
| `@types/react` / `@types/react-dom` | `19.3.4` / `19.3.0` |

## Compatibility evidence

| Compatibility check | Evidence / source |
|---|---|
| Java 21 + Spring Boot 4.2.1 | Spring Boot 4.2 requires at least Java 17 and supports up to Java 27; Maven 3.6.3+ is supported. Java 21 and Maven 3.9.12 are within range. <https://docs.spring.io/spring-boot/4.2.1/system-requirements.html> |
| Spring Boot managed dependency alignment | Spring Boot `4.2.1` BOM manages Spring Framework `7.1.1`, Hibernate `7.4.18.Final`, Flyway `12.11.0`, PostgreSQL JDBC `42.7.15`, Tomcat `11.0.30`, JUnit `6.1.3`, Mockito `5.24.0`, and AssertJ `3.27.7` consistently. <https://docs.spring.io/spring-boot/4.2.1/appendix/dependency-versions/coordinates.html> |
| Spring Boot + Maven Wrapper | Spring Boot 4.2 supports Maven 3.6.3 or later; the wrapper pins Maven `3.9.12`. <https://docs.spring.io/spring-boot/4.2.1/system-requirements.html> |
| springdoc-openapi 3.3.1 + Spring Boot 4 | springdoc-openapi 3.x is compatible with Spring Boot 4, and `3.3.1` is the current stable version in the 3.x line. <https://springdoc.org/faq.html> |
| Flyway 12.11.0 + PostgreSQL 18 | Flyway lists PostgreSQL 18 as a supported version (`12`–`18` in the supported databases table) and requires the `flyway-database-postgresql` module, which is declared in every service. <https://documentation.red-gate.com/fd/supported-databases-and-versions-143754067.html> and <https://documentation.red-gate.com/fd/postgresql-database-277579325.html> |
| Node 22.24.0 + Vite 8.4.6 | Vite 8 requires Node.js `20.19+` or `22.12+`; the installed `vite@8.4.6` declares `engines.node: ^20.19.0 || >=22.12.0`. <https://vite.dev/guide/> |
| Node 22.24.0 + Vitest 5.1.2 | Vitest requires Vite `>=6.4.0` and Node `>=22.12.0`; Vitest `5.1.2` declares a Vite peer range of `^6.4.0 || ^7.0.0 || ^8.0.0`. <https://vitest.dev/guide/> |
| Node 22.24.0 + Tailwind CSS 4.3.5 | Tailwind CSS v4 is installed as the `@tailwindcss/vite` plugin; `@tailwindcss/vite@4.3.5` accepts Vite `^5.2.0 || ^6 || ^7 || ^8`. <https://tailwindcss.com/docs/installation/using-vite> |
| Node 22.24.0 + ESLint 10.17.0 | ESLint 10 requires Node.js `^20.19.0`, `^22.13.0`, or `>=24`; Node `22.24.0` is within range. <https://eslint.org/docs/latest/use/getting-started> |
| TypeScript 6.0.3 + typescript-eslint 8.77.0 | typescript-eslint 8.77.0 supports TypeScript `>=4.8.4 <6.1.0`, ESLint `^8.57.0 || ^9.0.0 || ^10.0.0`, and Node `^18.18.0 || ^20.9.0 || >=21.1.0`. TypeScript `6.0.3` and ESLint `10.17.0` are within range. <https://typescript-eslint.io/users/dependency-versions/> |
| React 19.3.1 + React Router DOM 7.18.8 | `react-router-dom@7.18.8` declares peer dependencies `react >=18` and `react-dom >=18` and `engines.node >=20.0.0`. <https://www.npmjs.com/package/react-router-dom/v/7.18.8> |
| React 19.3.1 + React Testing Library 16.3.3 | `@testing-library/react@16.3.3` declares peer dependencies `react ^18.0.0 || ^19.0.0` and `react-dom ^18.0.0 || ^19.0.0`. <https://www.npmjs.com/package/@testing-library/react/v/16.3.3> |
| Node 22.24.0 + jsdom 31.3.0 | `jsdom@31.3.0` declares `engines.node: ^22.22.2 || ^24.15.0 || >=26.0.0`; Node `22.24.0` is within range. <https://www.npmjs.com/package/jsdom/v/31.3.0> |
| Nginx 1.28.3 modules | Local `nginx -V` reports the `http_auth_request_module`, `http_realip_module`, `http_ssl_module`, `http_v2_module`, `http_v3_module`, and standard rewrite/proxy modules. `http_auth_request_module` is available for the documented `auth_request` JWT option; no third-party/`njs` module is installed or used. <https://nginx.org/en/docs/http/ngx_http_auth_request_module.html> and <https://nginx.org/en/CHANGES> |
| Formatting convention | `.editorconfig` configures UTF-8, LF, final newline, and 2-space indentation (4 spaces for Java/XML); documented in `README.md`. No formatter dependency is added. |

## Current local environment observations

Observed on 2026-12-27 in this environment:

| Component | Command | Observed |
|---|---|---|
| Java runtime | `java -version` | `openjdk version "21.0.13.1" 2026-11-17` (OpenJDK 21) |
| Java compiler | `javac -version` | `javac 21.0.13.1` |
| `JAVA_HOME` | `echo "$JAVA_HOME"` | `/usr/lib/jvm/java-21-openjdk-amd64` |
| Java path | `which java` | `/usr/bin/java` |
| Maven (system) | `mvn -v` | `Apache Maven 3.9.12` on Java `21.0.13.1` |
| Maven Wrapper | `./backend/mvnw -v` | `Apache Maven 3.9.12` on Java `21.0.13.1` (wrapper distribution `3.9.12`) |
| Node.js | `node -v` | `v22.24.0` (`/home/ankon/.nvm/versions/node/v22.24.0/bin/node`) |
| npm | `npm -v` | `10.9.9` (`/home/ankon/.nvm/versions/node/v22.24.0/bin/npm`) |
| `.nvmrc` | `cat .nvmrc` | `22.24.0` |
| PostgreSQL client | `psql --version` | `psql (PostgreSQL) 18.7 (Ubuntu 18.7-0ubuntu0.26.04.1)` |
| Nginx | `nginx -v` / `nginx -V` | `nginx version: nginx/1.28.3 (Ubuntu)`, built with OpenSSL `3.5.5`; `http_auth_request_module` present |
| Git | `git --version` | `git version 2.53.0` |

Notes:

- `scripts/verify.sh` loads `.env` and activates `.nvmrc` through nvm when available, so frontend commands use Node `22.24.0` and npm `10.9.9`.
- `JAVA_HOME` is set to `/usr/lib/jvm/java-21-openjdk-amd64` and Maven/Maven Wrapper both resolve to the same Java 21 runtime.
- No `spring-cloud-*`, Spring Cloud Gateway, H2, MSW, Playwright, Pact, or contract-testing dependency is present.
