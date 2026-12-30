# Recipe Step 1 Plan — Internal Boundary and Database Foundation

**Scope:** Establish the approved cross-service authentication boundary and both new service schemas before exposing feature endpoints.

- Add the `X-Internal-Api-Key` configuration and filter boundary to auth, recipe, and interaction services; permit `/internal/**` only after the key check and never through the public gateway.
- Add auth-service `GET /internal/users?ids=...` batch user-summary endpoint with 1–100 UUID validation, missing-ID omission, input-order output, and no credential/role leakage.
- Add recipe-service Flyway migration for `pg_trgm`, the five seeded categories, recipes, recipe ingredients, recipe steps, constraints, and indexes from the approved database design.
- Add JPA entities and repositories for categories, recipes, ingredients, and steps; switch recipe/interaction test profiles to real migrations.
- Add HTTP tests for internal key enforcement and auth user summaries, plus recipe schema/seed/constraint tests.
- Update `.env.example` placeholders and docs; run `scripts/verify.sh` and commit once on pass.
