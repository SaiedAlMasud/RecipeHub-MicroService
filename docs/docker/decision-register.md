# Docker Phase — Decision Register

**Date:** 2026-12-30  
**Scope:** Docker images, local Docker Compose, and Docker tooling.  
**Authority:** Project-owner approval to start the previously deferred Docker
phase (plan.md Phase 8 Docker portion only, not CI/CD or deployment).

## Approval

The project owner approved starting the Docker phase on 2026-12-30 with the
scope captured in `docs/docker/docker-plan.md`. Local (non-Docker) behaviour and
verification scripts must remain valid; no CI/CD or deployment work is included.

## Adopted decisions

| Decision | Adopted outcome | Notes |
|---|---|---|
| Backend Dockerfile layout | One parameterised `backend/Dockerfile` using `SERVICE` / `SERVICE_PORT` build args | Avoids three near-identical files; shares Maven reactor and layer extraction logic. |
| Backend dependency caching | BuildKit cache mount for `/root/.m2`; copy only poms and Maven wrapper before resolving | Dependency layer reused until a pom/wrapper changes. |
| Backend build | `./mvnw -pl ${SERVICE} -am -Dmaven.test.skip=true package` | Image builds skip test compilation and execution. `scripts/verify.sh` runs tests. |
| Backend runtime | Spring Boot layered jar layers in order dependencies, loader, snapshot-dependencies, application; pinned Java 21 JRE; non-root user; `/actuator/health` healthcheck | Runtime layers are copied independently with `COPY --link`. Only the application layer changes on ordinary Java edits. |
| Frontend | Pinned Node build with npm cache mount and `npm ci`; final pinned Nginx image | npm only; no pnpm/yarn. |
| Gateway | Docker-specific Nginx config under `infrastructure/docker/nginx/` with service-name upstreams | Local Nginx config and snippets remain the reference; routing rules compared by test. |
| Compose | PostgreSQL 18, three services, gateway, frontend; internal network for services/database; only gateway/frontend publish ports | Healthchecks and `depends_on: condition: service_healthy`; databases/roles from existing local SQL. |
| Secrets | `scripts/docker-setup.sh` generates ignored `.env.docker` and `.env.docker.example` from a tracked settings template and stores credentials in an ignored mode-0700 directory | No secrets in images, layers, or Compose. Private key mounted read-only only into auth-service; public JWKS into all three. |
| Backend bind address | Compose sets `SERVER_ADDRESS=0.0.0.0` using Spring Boot’s environment override | The host default remains `127.0.0.1`. |
| Local HTTP auth settings | Compose sets the existing `AUTH_REFRESH_COOKIE_SECURE` and `AUTH_ALLOWED_ORIGINS` overrides. `RECIPEHUB_DOCKER_ORIGIN` configures both Nginx and auth-service | Secure-cookie default remains `true`. |
| End-to-end Docker verification | `scripts/docker-e2e.sh` builds, starts Compose, runs the gateway flow, and always tears down | Separate from the unchanged local `scripts/e2e.sh`. |
