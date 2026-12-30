# Docker Phase Plan

**Status:** Approved (2026-12-30)  
**Scope:** Local multi-service Docker images and Docker Compose for RecipeHub.

## Approach

- **Backend:** one parameterised `backend/Dockerfile` with `SERVICE` and `SERVICE_PORT`
  build args. This is simpler than three near-identical Dockerfiles and keeps the
  Maven reactor and layer extraction in one place. Stages: deps (poms + wrapper,
  BuildKit Maven cache mount), build (`-pl <module> -am`, tests skipped), layers
  (Spring Boot layered jar extraction), runtime (pinned Java 21 JRE, non-root,
  healthcheck, container-aware JVM options).
- **Frontend:** multi-stage `frontend/Dockerfile`: `npm ci` with npm cache mount,
  `npm run build`, then a pinned Nginx image serving the static build.
- **Gateway:** Docker-specific Nginx config under `infrastructure/docker/nginx/`
  using Compose service names. The local `infrastructure/nginx/` config is not
  modified; shared snippets are mounted/copied unchanged. A comparison test checks
  routing and blocking rules against the local gateway config.
- **Compose:** pinned PostgreSQL 18, three backend services, gateway, and
  frontend. Only gateway/frontend publish ports. Backend services and PostgreSQL
  stay on an internal network. First-start database/role setup runs the existing
  `database/setup-local-postgresql.sql`.
- **Secrets:** no secrets in images, layers, or Compose. `.env.docker.example`
  contains placeholders only; `scripts/docker-setup.sh` generates the ignored
  `.env.docker` and JWT key files without printing secret values. The private key
  is mounted read-only only into `auth-service`; public JWKS into all services.
- **Local HTTP:** Docker Compose sets the existing auth cookie/origin environment
  overrides for plain-HTTP local use; application defaults remain secure.
- **Caching proof:** measure clean build and rebuilds after Java, frontend, and pom
  edits, recording time and reused layers.
- **Verification:** `scripts/verify.sh` and `scripts/e2e.sh` continue to pass
  unchanged; `scripts/docker-e2e.sh` builds, starts Compose, runs the end-to-end
  flow through the gateway, and always tears down.
