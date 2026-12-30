# Recipe Step 3 Plan — Favorites (Interaction Service)

**Scope:** Implement the approved favorites API and its recipe-service dependency.

- Add a recipe-service internal client using `X-Internal-Api-Key`, `X-Request-Id`, 1 s connect / 2 s read timeouts.
- Add favorites endpoints: `GET /api/v1/favorites`, `PUT /api/v1/favorites/{recipeId}`, `DELETE /api/v1/favorites/{recipeId}`, `GET /api/v1/favorites/status`.
- Enforce bearer identity from `sub`, idempotent mutation, published-recipe validation (`404 RECIPE_NOT_FOUND`), lazy orphan cleanup, `503 DEPENDENCY_UNAVAILABLE` on recipe-service failures, and best-effort favorite-count deltas.
- Add canonical validation/error mapping for page/size/recipeIds and integrated HTTP tests with a local fake recipe-service.
- Run `scripts/verify.sh` and commit once on pass.
