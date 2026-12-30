# Recipe Phase Report

**Date:** 2026-12-30  
**Scope:** Approved recipe and favorites phase per `plan.md`, `docs/phase-1/*`, and `docs/recipe/*`.

## Delivered

### Internal boundary and data foundation (Step 1)
- Added `X-Internal-Api-Key` enforcement for `/internal/**` across auth, recipe, and interaction services; Nginx strips client-supplied keys and blocks public `/internal/**`.
- Added auth-service batch internal user summary endpoint with UUID validation, input order preservation, and no credential leakage.
- Added recipe-service Flyway schema for categories, recipes, ingredients, steps, trigram indexes, constraints, and five seeded categories.
- Added interaction-service favorites schema and migrated test profiles to real Flyway migrations.

### Recipe service API (Step 2)
- Implemented public categories, home, browse/search/filter/sort/pagination, recipe detail, create, update, and soft delete endpoints.
- Added strict request validation, DTO contracts, ownership checks from JWT `sub`, 401/403/404 semantics, draft/publish lifecycle, and soft-delete visibility rules.
- Added internal recipe summaries and favorite-count delta endpoint.
- Added internal author enrichment with connect/read timeouts, 60-second cache, and `Unknown cook` fallback.

### Favorites API (Step 3)
- Implemented `GET /api/v1/favorites`, `PUT/DELETE /api/v1/favorites/{recipeId}`, and `GET /api/v1/favorites/status`.
- Added published-recipe validation through recipe-service summaries, idempotent mutations, lazy orphan cleanup, and `503 DEPENDENCY_UNAVAILABLE` on dependency failures.
- Added best-effort favorite count synchronization with recipe-service.

### End-to-end verification (Step 4)
- Added `scripts/e2e.sh` exercising real HTTP through Nginx and real services/PostgreSQL: register, login, refresh, create/publish recipe, browse, favorite, logout, and post-logout 401 verification.
- Added failure diagnostics, process cleanup, ephemeral internal-key support without editing `.env`, and temporary Nginx prefix handling.

### Frontend recipe and favorites experience (Step 5)
- Replaced placeholders with design-source pages and components using existing tokens and no new libraries.
- Implemented Home (hero search, category chips, Quick & easy shortcut, featured/popular sections, how-it-works, CTA).
- Implemented Browse with URL-synced search, filters, sort, pagination, empty state, and retry handling.
- Implemented Recipe Detail with author metadata, serving scaling (fractions/two decimals), ingredient checklist, method, cook’s tip, related recipes, save/share, owner edit/delete, and not-found/error states.
- Implemented Recipe create/edit form with local and server validation mapping, dynamic ingredients/steps, image URL preview/placeholder (no upload), draft/publish actions, and edit prefill.
- Implemented My Kitchen with profile header, tabs, recipes table, status badges, delete confirmation, and Recently saved section; added `/dashboard/saved` with pagination and unfavorite actions.
- Added shared UI primitives (`Pagination`, `StatusBadge`), formatting/scaling/error helpers, typed recipe/favorite API modules, and test fixtures.

## Verification Summary

| Check | Result |
|---|---|
| `scripts/verify.sh` | PASS |
| Backend Maven tests | 229 passed (auth 133, recipe 52, interaction 44) |
| Frontend tests | 105 passed across 9 test files |
| Frontend lint | PASS (1 pre-existing Fast Refresh warning in `AuthContext.tsx`) |
| Frontend typecheck | PASS |
| Frontend production build | PASS |
| Nginx gateway smoke tests | PASS |
| `scripts/e2e.sh` real HTTP flow | PASS |

## Known Limitations

- Recipe images are URL-only per D4; there is no image upload/storage.
- Internal service authentication uses a shared configurable key per D3; mTLS remains future infrastructure hardening.
- Author enrichment uses a 60-second cache and falls back to `Unknown cook` when auth-service is unavailable; profile edits may take up to the cache window to appear.
- Favorite count updates are best-effort and eventually consistent.
- Orphaned favorite rows from deleted recipes are filtered and lazily cleaned rather than eagerly deleted across services.
- The automated e2e flow exercises the backend through Nginx with real HTTP; frontend page workflows are covered by Vitest/RTL tests with stubbed HTTP rather than browser-driven end-to-end tests.
- Email remains read-only and cannot be changed in this phase.
