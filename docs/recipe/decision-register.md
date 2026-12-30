# Recipe Phase — Decision Register

**Date:** 2026-12-30  
**Scope:** Approved recipe and favorites implementation for the current phase.  
**Authority:** `plan.md`, `docs/phase-1/*`, and the implementation direction recorded for this phase.

The Phase-1 technical decisions that were open before recipe work are resolved using the documented recommendations. These decisions are now binding for this phase unless explicitly changed.

| Decision | Adopted outcome | Implementation notes |
|---|---|---|
| D3 — Internal service authentication | `X-Internal-Api-Key` from `INTERNAL_API_KEY` environment variable for `/internal/**` | Header is required on all internal endpoints, compared in constant time, never logged. Nginx blocks `/internal/**` and strips client-supplied `X-Internal-Api-Key`. Empty/unconfigured key denies access. mTLS remains future infrastructure hardening. |
| D4 — Recipe images | `imageUrl` only (absolute `http`/`https`, max 2048) | No upload endpoint, file storage, or drop-zone upload behavior in this phase. Design placeholder illustration is shown when null. |
| D5 — Ingredient units and scaling | Persist `unit` per ingredient; scale by `quantity × selectedServings / recipe.servings`; max servings 100; null quantity is not scaled | Display uses common fractions when close (¼, ½, ⅓, ⅔, ¾) otherwise two decimals. No server-side mutation/endpoint. |
| D6 — Categories and “Quick & easy” | Five seeded fixed categories: Breakfast, Lunch, Dinner, Dessert, Vegetarian | Seeded by recipe-service Flyway migration with stable UUIDs and sort order 1–5. No admin category management. “Quick & easy” links to `/recipes?cookTime=under30`, not a category. |
| D7 — Home lists | Seeded/curated `featured` + `featured_rank`; popular by `favorite_count desc, published_at desc` | No admin curation UI. Featured list limited in recipe-service query; popular limited in home aggregate. |
| D8 — Discovery semantics | `q` matches title or ingredient item (case-insensitive); category OR within group; difficulty OR within group; cookTime (`under30`, `30to60`, `over60`) OR within group; groups AND; sort `newest`/`popular`/`quickest`; default page size 9, max 50 | Only published, non-deleted recipes. Backend pagination and filtering. Unknown query params ignored; invalid known values return `400 VALIDATION_FAILED`. |
| D9 — Delete semantics | Soft delete with `deleted_at` | Deleted recipes hidden from public/owner lists/details/internal summaries; owner repeat delete is idempotent; favorites handled lazily. |
| D11 — Profile fields | `displayName`, read-only `email`, `avatarUrl` | Already implemented in the authentication phase. |
| D12 — Derived UI states | Derive loading, empty, error, 404/403, saved/profile, edit-recipe, ownership controls, dialogs, and alerts from the existing design system | No redesign of reference pages. |
| D15 — Cook’s tip and sharing | Optional `cookTip` input (max 500) and Detail display; Share uses Web Share API with clipboard-link fallback | Clipboard fallback shows a safe confirmation/feedback; no new dependency. |
| D23 — Ownership responses | Published recipe owned by another user: `403 FORBIDDEN` on update/delete; draft/deleted/missing: `404 RESOURCE_NOT_FOUND` | Ownership derives only from JWT `sub`. |
| P5 — Interactions | Favorites only | Likes, comments, ratings, reports, notifications, premium, admin are not implemented. |
| P8 — Favorite count | Denormalized `favorite_count` in recipe-service, updated through internal endpoint by interaction-service | Best effort; failures are logged and do not fail the favorite mutation. |
| P9 — Author enrichment | Recipe-service batch calls auth-service `/internal/users` with 60 s cache and fallback `Unknown cook` | One batch call per response; profile changes may lag by cache TTL. |
| P11 / D23 — Invisible resources | Use ownership rules above; no cross-service database access | Gateway blocks all `/internal/**`. |
| Service call configuration | `RECIPE_AUTH_SERVICE_URL` default `http://127.0.0.1:8081`; `INTERACTION_RECIPE_SERVICE_URL` default `http://127.0.0.1:8082`; connect timeout 1 s, read timeout 2 s | URLs/timeouts via configuration, no service discovery. Final environment values are supplied at runtime; `.env.example` contains placeholders only. |
