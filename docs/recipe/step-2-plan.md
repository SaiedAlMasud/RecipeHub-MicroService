# Recipe Step 2 Plan — Recipe Service API

**Scope:** Implement the approved recipe service behavior on top of the Step 1 schema and security boundary.

- Add canonical recipe exceptions and handlers (`400 VALIDATION_FAILED`, `403 FORBIDDEN`, `404 RESOURCE_NOT_FOUND`) without turning expected states into 500.
- Add public read endpoints: `GET /api/v1/home`, `GET /api/v1/categories`, `GET /api/v1/recipes` (search/filter/sort/pagination), `GET /api/v1/recipes/{id}` with optional valid bearer for owner drafts.
- Add owner endpoints: `GET /api/v1/recipes/mine`, `POST /api/v1/recipes`, `PUT /api/v1/recipes/{id}`, `DELETE /api/v1/recipes/{id}` with soft delete, ownership rules, strict validation, and lifecycle rules.
- Add internal endpoints: `POST /internal/recipes/summaries`, `POST /internal/recipes/{id}/favorite-count`.
- Add author enrichment client with `X-Internal-Api-Key`, 1 s connect / 2 s read timeouts, `X-Request-Id`, 60 s cache, and `Unknown cook` fallback.
- Add automated HTTP tests for CRUD/lifecycle/ownership, visibility, search/filter/sort/pagination, validation, internal endpoints, and enrichment fallback/cache.
- Run `scripts/verify.sh` and commit once on pass.
