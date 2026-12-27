# RecipeHub — Phase 1: API Contract Design

> **Historical snapshot:** This Phase 1 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Status:** Phase 1 design deliverable — awaiting approval
**Date:** 2026-12-26
**Scope:** Contract design only. No controllers, endpoints, or OpenAPI files were implemented.

Related: `authentication-design.md`, `microservices-design.md`, `database-design.md`, `service-communication.md`, `frontend-architecture.md`.

---

## 1. API Conventions

### 1.1 Base URL and versioning

- Public API prefix: `/api/v1` (base URL configured on the frontend via `VITE_API_BASE_URL`, default `/api/v1`).
- Version is part of the path; breaking changes require a new version (`/api/v2`). Existing contracts are not silently broken.
- All public endpoints are reached through the API Gateway only.
- Internal service endpoints live under `/internal/**` on each service and are **not** routed by the gateway.

### 1.2 Format

- JSON request and response bodies; `Content-Type: application/json` for bodies.
- Field names use `camelCase`; timestamps are ISO-8601 UTC (`2026-12-26T10:00:00Z`).
- IDs are UUID strings.
- Nullable fields are explicit (`null`) where useful; absent optional fields mean unchanged/not set as appropriate.
- Request bodies with unknown fields: rejected with `400 VALIDATION_FAILED` (proposed; consistent strictness).

### 1.3 Authentication and authorization headers

- Access token: `Authorization: Bearer <jwt>`.
- Refresh cookie: `recipehub_refresh` sent automatically with `credentials: include`; only used by `/api/v1/auth/refresh` and `/api/v1/auth/logout`.
- Cookie-authenticated endpoints require `X-CSRF-Header: 1`.
- Request correlation: `X-Request-Id` (optional from client; gateway generates if absent; echoed in responses/errors).

### 1.4 Error envelope

All errors (gateway and services) return:

```json
{
  "timestamp": "2026-12-26T10:00:00Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Request validation failed",
  "details": [
    { "field": "title", "message": "must be between 3 and 120 characters" }
  ],
  "path": "/api/v1/recipes",
  "requestId": "6f0f7e2a-..."
}
```

- `details` is present for validation errors (list of `{field, message}`), otherwise omitted or empty.
- `message` is human-readable, safe, and never contains stack traces, SQL, class names, secrets, or internal hosts.

**Canonical error codes**

| HTTP | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Invalid body/query/path parameters |
| 400 | `MALFORMED_REQUEST` | Unparseable JSON / bad UUID syntax |
| 401 | `AUTHENTICATION_REQUIRED` | No token on protected endpoint |
| 401 | `INVALID_TOKEN` / `TOKEN_EXPIRED` | Invalid/expired access token |
| 401 | `INVALID_CREDENTIALS` | Login failed (generic; no enumeration) |
| 401 | `INVALID_REFRESH_TOKEN` / `REFRESH_TOKEN_REUSED` | Refresh cookie invalid/reused (client clears session) |
| 403 | `FORBIDDEN` | Authenticated but not allowed (ownership/role) |
| 403 | `CSRF_HEADER_MISSING` | Cookie-authenticated request without CSRF header |
| 404 | `RESOURCE_NOT_FOUND` | Missing or not visible resource |
| 404 | `RECIPE_NOT_FOUND` | Favorite target recipe missing/not published |
| 405 | `METHOD_NOT_ALLOWED` | Wrong HTTP method |
| 409 | `EMAIL_ALREADY_EXISTS` | Registration duplicate email |
| 409 | `CONFLICT` | Other state conflict |
| 429 | `RATE_LIMITED` | Future rate limiting (not MVP) |
| 500 | `INTERNAL_ERROR` | Unexpected server error |
| 503 | `DEPENDENCY_UNAVAILABLE` | Required downstream service unavailable |
| 504 | `GATEWAY_TIMEOUT` | Downstream timeout at gateway |

### 1.5 Pagination

- Query params: `page` (1-based, default `1`, minimum 1), `size` (default `9`, range 1–50).
- Response shape for all paginated collections:

```json
{
  "content": [],
  "page": 1,
  "size": 9,
  "totalElements": 0,
  "totalPages": 0
}
```

- Out-of-range page returns empty `content` with correct metadata (not an error).
- Invalid `page`/`size` → `400 VALIDATION_FAILED`.

### 1.6 Filtering and sorting (recipes)

- Query params:
  - `q`: optional text; case-insensitive match on recipe title or ingredient item; trimmed; max 100 chars.
  - `category`: repeated (`category=breakfast&category=dinner`) or comma-separated slugs — values are category slugs; OR within parameter.
  - `difficulty`: repeated values from `EASY|MEDIUM|HARD`; OR within.
  - `cookTime`: repeated values from `under30|30to60|over60` based on total time (prep + cook); OR within.
  - All different filter groups ANDed together. Only `PUBLISHED`, non-deleted recipes.
  - `sort`: `newest` (default) | `popular` | `quickest`.
- Unknown query params are ignored or rejected — proposed: ignore unknown query params for forward compatibility, validate known ones.
- Invalid enum/format → `400 VALIDATION_FAILED`.

### 1.7 OpenAPI

- Each service maintains an OpenAPI 3.x contract (generated/validated with springdoc) for its own public and internal endpoints.
- This document is the design baseline; implementation OpenAPI specs must match it. Breaking deviations require updating design/approval.
- Swagger UI enabled in development only; production exposure is a later decision.

---

## 2. Shared Response Models

### `UserProfile`

```json
{
  "id": "uuid",
  "email": "user@example.com",
  "displayName": "Nusrat J.",
  "avatarUrl": "https://example.com/avatar.jpg",
  "roles": ["ROLE_USER"],
  "createdAt": "2026-12-26T10:00:00Z"
}
```

`avatarUrl` may be `null`.

### `AuthResponse` (returned by register, login, refresh)

```json
{
  "accessToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": { /* UserProfile */ }
}
```

The refresh token is never included in JSON; it is set as a `Set-Cookie` header.

### `Category`

```json
{ "id": "uuid", "name": "Dinner", "slug": "dinner", "sortOrder": 3 }
```

### `AuthorSummary`

```json
{ "id": "uuid", "displayName": "Nusrat J.", "avatarUrl": null }
```

Fallback when auth-service is unavailable: `displayName: "Unknown cook"`, `avatarUrl: null`.

### `RecipeSummary` (cards, lists, favorites)

```json
{
  "id": "uuid",
  "title": "Shorshe Ilish",
  "description": "Hilsa steaks simmered in a sharp, silky mustard sauce.",
  "category": { "id": "uuid", "name": "Dinner", "slug": "dinner" },
  "difficulty": "MEDIUM",
  "prepMinutes": 15,
  "cookMinutes": 25,
  "totalMinutes": 40,
  "servings": 4,
  "imageUrl": null,
  "status": "PUBLISHED",
  "author": { /* AuthorSummary */ },
  "favoriteCount": 12,
  "publishedAt": "2026-12-20T10:00:00Z",
  "updatedAt": "2026-12-24T10:00:00Z"
}
```

- `totalMinutes` = prep + cook (derived, read-only).
- `status` included for owner listings; public list/detail always `PUBLISHED`.

### `RecipeDetail` (extends RecipeSummary fields)

```json
{
  "...RecipeSummary fields...",
  "cookTip": "Don't grind the mustard for too long.",
  "ingredients": [
    { "position": 1, "quantity": 4, "unit": null, "item": "hilsa (ilish) steaks" },
    { "position": 2, "quantity": 3, "unit": "tbsp", "item": "mustard seeds, soaked" },
    { "position": 9, "quantity": null, "unit": null, "item": "salt, to taste" }
  ],
  "steps": [
    { "position": 1, "instruction": "Rub the fish with turmeric and salt..." }
  ],
  "createdAt": "2026-12-20T09:00:00Z",
  "publishedAt": "2026-12-20T10:00:00Z"
}
```

### Recipe write request (`RecipeUpsertRequest`)

```json
{
  "title": "Shorshe Ilish",
  "description": "Hilsa steaks simmered in a sharp, silky mustard sauce.",
  "categoryId": "uuid",
  "difficulty": "MEDIUM",
  "prepMinutes": 15,
  "cookMinutes": 25,
  "servings": 4,
  "cookTip": "Don't grind the mustard for too long.",
  "imageUrl": null,
  "status": "PUBLISHED",
  "ingredients": [
    { "quantity": 4, "unit": null, "item": "hilsa (ilish) steaks" },
    { "quantity": 3, "unit": "tbsp", "item": "mustard seeds, soaked" }
  ],
  "steps": [
    "Rub the fish with turmeric and salt and leave it to marinate for 10 minutes."
  ]
}
```

- `ingredients` and `steps` arrays are ordered; the server assigns `position` 1..N from array order (client-supplied positions, if any, are rejected as unknown fields).
- `status` optional on create (default `DRAFT`); required/allowed values `DRAFT|PUBLISHED` on update.

---

## 3. Auth & User Endpoints (auth-service)

### 3.1 `POST /api/v1/auth/register`

- **Purpose:** create an account and sign in.
- **Auth:** public. **Authz:** none.
- **Request:**

```json
{ "displayName": "Nusrat J.", "email": "nusrat@example.com", "password": "correct horse battery", "avatarUrl": null }
```

- **Validation:** `displayName` required 2–100 chars; `email` valid, ≤320, normalized lowercase; `password` 8–72 bytes, not blank; `avatarUrl` optional absolute http/https URL ≤2048.
- **Success:** `201 Created` — `AuthResponse`; `Set-Cookie: recipehub_refresh=...`.
- **Errors:** `400 VALIDATION_FAILED`; `409 EMAIL_ALREADY_EXISTS`.

### 3.2 `POST /api/v1/auth/login`

- **Purpose:** authenticate with email/password.
- **Auth:** public. **Authz:** none.
- **Request:** `{ "email": "...", "password": "..." }`.
- **Validation:** both required; email format; password non-blank (no policy re-check on login beyond verification).
- **Success:** `200 OK` — `AuthResponse`; `Set-Cookie` refresh cookie.
- **Errors:** `400 VALIDATION_FAILED`; `401 INVALID_CREDENTIALS` (generic for unknown email, wrong password, or disabled account).

### 3.3 `POST /api/v1/auth/refresh`

- **Purpose:** rotate the refresh token and issue a new access token.
- **Auth:** refresh cookie + `X-CSRF-Header: 1`; no Bearer required. **Authz:** token ownership by possession.
- **Request body:** none.
- **Success:** `200 OK` — `AuthResponse`; new `Set-Cookie` refresh cookie.
- **Errors:** `401 INVALID_REFRESH_TOKEN` (missing/expired/unknown), `401 REFRESH_TOKEN_REUSED` (family revoked), `403 CSRF_HEADER_MISSING`; response clears cookie on auth failure.

### 3.4 `POST /api/v1/auth/logout`

- **Purpose:** revoke current refresh token and clear cookie.
- **Auth:** refresh cookie + `X-CSRF-Header: 1`. **Authz:** possession of token.
- **Request body:** none.
- **Success:** `204 No Content`; `Set-Cookie` clearing the refresh cookie. Idempotent.
- **Errors:** `403 CSRF_HEADER_MISSING`. A missing/invalid/expired refresh cookie is not an error for logout: the cookie is still cleared and `204` is returned (idempotent).

### 3.5 `POST /api/v1/auth/logout-all`

- **Purpose:** revoke all refresh tokens for the current user.
- **Auth:** Bearer required. **Authz:** self only.
- **Request body:** none.
- **Success:** `204 No Content`.
- **Errors:** `401 AUTHENTICATION_REQUIRED`/`INVALID_TOKEN`/`TOKEN_EXPIRED`.

### 3.6 `GET /api/v1/users/me`

- **Purpose:** current user's profile.
- **Auth:** Bearer. **Authz:** self.
- **Success:** `200 OK` — `UserProfile`.
- **Errors:** `401`.

### 3.7 `PATCH /api/v1/users/me`

- **Purpose:** update own display name and/or avatar URL.
- **Auth:** Bearer. **Authz:** self.
- **Request:** partial `{ "displayName"?: string, "avatarUrl"?: string|null }`. Email/password/roles are not accepted.
- **Validation:** displayName 2–100 if present; avatarUrl absolute http/https ≤2048 or null.
- **Success:** `200 OK` — updated `UserProfile`.
- **Errors:** `400 VALIDATION_FAILED`; `401`.

### 3.8 `PUT /api/v1/users/me/password`

- **Purpose:** change password.
- **Auth:** Bearer (and optional refresh cookie to preserve current session). **Authz:** self.
- **Request:** `{ "currentPassword": "...", "newPassword": "..." }`.
- **Validation:** both required; newPassword 8–72 bytes, not blank, different from current.
- **Success:** `204 No Content`; other refresh-token families revoked (current family preserved when cookie identifies it).
- **Errors:** `400 VALIDATION_FAILED` with a field error on `currentPassword` when the current password is incorrect (does not log the user out); `400 VALIDATION_FAILED` for new-password policy violations; `401` only when the access token is missing/invalid.

### 3.9 `GET /.well-known/jwks.json`

- **Purpose:** public JWK Set for JWT verification.
- **Auth:** public. **Success:** `200 OK` JSON `{ "keys": [...] }` with cache headers.
- **Errors:** `500 INTERNAL_ERROR` only on misconfiguration.

### 3.10 Internal: `GET /internal/users?ids=uuid1,uuid2`

- **Purpose:** batch user summaries for author enrichment.
- **Auth:** `X-Internal-Api-Key` (not routed by gateway).
- **Request:** query `ids` comma-separated UUIDs, 1–100.
- **Success:** `200 OK` — `{ "users": [{ "id": "uuid", "displayName": "...", "avatarUrl": null }] }` (missing IDs omitted).
- **Errors:** `400 VALIDATION_FAILED`; `401 INTERNAL_UNAUTHORIZED` (or 403) for bad/missing key.

---

## 4. Recipe Endpoints (recipe-service)

### 4.1 `GET /api/v1/home`

- **Purpose:** home page aggregate data: categories, featured recipes, popular recipes.
- **Auth:** public (optional Bearer; token validated if present). **Authz:** none.
- **Success:** `200 OK`:

```json
{
  "featured": [ /* RecipeSummary[] */ ],
  "popular": [ /* RecipeSummary[] */ ],
  "categories": [ /* Category[] */ ]
}
```

- **Errors:** `401 INVALID_TOKEN`/`TOKEN_EXPIRED` if an invalid token is supplied.

### 4.2 `GET /api/v1/categories`

- **Purpose:** list recipe categories.
- **Auth:** public. **Authz:** none.
- **Success:** `200 OK` — `Category[]` ordered by `sortOrder`.
- **Errors:** `500`.

### 4.3 `GET /api/v1/recipes`

- **Purpose:** browse/search/filter/sort published recipes with pagination.
- **Auth:** public (optional Bearer). **Authz:** none.
- **Query params:** `q`, `category`, `difficulty`, `cookTime`, `sort`, `page`, `size` (see §1.5–1.6).
- **Success:** `200 OK` — paginated `RecipeSummary` (`content`).
- **Errors:** `400 VALIDATION_FAILED` for invalid enum/number/length; `401` for invalid token if supplied.

### 4.4 `GET /api/v1/recipes/mine`

- **Purpose:** list the authenticated user's recipes in all statuses (dashboard).
- **Auth:** Bearer. **Authz:** self (only recipes with `author_id = sub`).
- **Query params:** `status` optional (`DRAFT|PUBLISHED`), `sort` optional (`updated` default | `created` | `title`), `page`, `size` (default 9; dashboard may request larger ≤50).
- **Success:** `200 OK` — paginated `RecipeSummary` including `status`.
- **Errors:** `400`; `401`.

### 4.5 `GET /api/v1/recipes/{id}`

- **Purpose:** recipe detail.
- **Auth:** public; optional Bearer for owners viewing drafts. **Authz:** `PUBLISHED` non-deleted visible to all; `DRAFT` visible only to owner; anything else hidden.
- **Success:** `200 OK` — `RecipeDetail`.
- **Errors:** `400 MALFORMED_REQUEST` for invalid UUID; `404 RESOURCE_NOT_FOUND` if absent, deleted, draft not owned, or not visible; `401` if invalid Bearer token supplied.

### 4.6 `POST /api/v1/recipes`

- **Purpose:** create a recipe (draft or publish immediately).
- **Auth:** Bearer. **Authz:** any authenticated user; `author_id` from token.
- **Request:** `RecipeUpsertRequest`; `status` defaults to `DRAFT` if omitted.
- **Success:** `201 Created` — `RecipeDetail`; `Location: /api/v1/recipes/{id}`.
- **Validation (from `RecipeUpsertRequest`):**
  - `title` 3–120; `description` 1–1000; `categoryId` must exist;
  - `difficulty` enum; `prepMinutes`/`cookMinutes` 0–1440, not both 0; `servings` 1–100;
  - `cookTip` ≤500; `imageUrl` absolute http/https ≤2048 or null;
  - `ingredients` 1–50, each `item` 1–200, `unit` ≤50, `quantity` > 0 and ≤ 999999.99 or null;
  - `steps` 1–50, each `instruction` 1–2000;
  - `status` `DRAFT|PUBLISHED`.
- **Errors:** `400 VALIDATION_FAILED`; `401`.

### 4.7 `PUT /api/v1/recipes/{id}`

- **Purpose:** update a recipe (content and/or lifecycle status).
- **Auth:** Bearer. **Authz:** owner only.
- **Request:** full `RecipeUpsertRequest`.
- **Success:** `200 OK` — updated `RecipeDetail`.
- **Errors:** `400 VALIDATION_FAILED`; `401`; `403 FORBIDDEN` (published recipe owned by another user); `404 RESOURCE_NOT_FOUND` (not found/deleted or draft owned by someone else). Unknown category → `400 VALIDATION_FAILED` field `categoryId`.

### 4.8 `DELETE /api/v1/recipes/{id}`

- **Purpose:** delete a recipe (soft delete proposed).
- **Auth:** Bearer. **Authz:** owner only.
- **Success:** `204 No Content`. Idempotent for the owner: first delete soft-deletes; repeating delete on an already-deleted recipe owned by the caller also returns `204`.
- **Errors:** `401`; `403 FORBIDDEN` when a non-owner attempts to delete another user's non-deleted published recipe; `404 RESOURCE_NOT_FOUND` when the recipe never existed, is deleted (non-owner), or is a draft owned by another user.

### 4.9 Internal: `POST /internal/recipes/summaries`

- **Purpose:** batch summaries of currently published, non-deleted recipes for interaction-service (validation + favorites enrichment).
- **Auth:** `X-Internal-Api-Key`. **Request:** `{ "recipeIds": ["uuid", ...] }` (1–100).
- **Success:** `200 OK` — `{ "recipes": [ /* RecipeSummary (public fields only) */ ] }`; missing/unpublished/deleted IDs omitted.
- **Errors:** `400`; `401 INTERNAL_UNAUTHORIZED`.

### 4.10 Internal: `POST /internal/recipes/{id}/favorite-count`

- **Purpose:** apply a favorite count delta.
- **Auth:** `X-Internal-Api-Key`. **Request:** `{ "delta": 1 }` or `{ "delta": -1 }`.
- **Behavior:** atomically updates `favorite_count` (not below 0); if recipe missing → `404`. Idempotency is caller's responsibility (only called when a favorite row is actually inserted/deleted).
- **Success:** `204 No Content`.
- **Errors:** `400`; `401`; `404`.

---

## 5. Favorites Endpoints (interaction-service)

### 5.1 `GET /api/v1/favorites`

- **Purpose:** paginated list of the authenticated user's favorites, enriched with recipe summaries.
- **Auth:** Bearer. **Authz:** self only (scoped by `sub`).
- **Query params:** `page` (≥1, default 1), `size` (1–50, default 9).
- **Success:** `200 OK` — paginated items:

```json
{
  "content": [
    {
      "recipeId": "uuid",
      "favoritedAt": "2026-12-26T10:00:00Z",
      "recipe": { /* RecipeSummary */ }
    }
  ],
  "page": 1, "size": 9, "totalElements": 1, "totalPages": 1
}
```

- Only favorites whose recipes are still published/non-deleted are returned; orphaned rows are removed lazily (best effort).
- **Errors:** `400 VALIDATION_FAILED`; `401`; `503 DEPENDENCY_UNAVAILABLE` if recipe-service cannot be reached.

### 5.2 `PUT /api/v1/favorites/{recipeId}`

- **Purpose:** idempotently add a recipe to the current user's favorites.
- **Auth:** Bearer. **Authz:** self; target recipe must be public/published (validated via recipe-service).
- **Request body:** none.
- **Success:** `204 No Content` (whether newly created or already saved).
- **Errors:** `400 MALFORMED_REQUEST` (bad UUID); `401`; `404 RECIPE_NOT_FOUND`; `503 DEPENDENCY_UNAVAILABLE` if validation cannot be performed.

### 5.3 `DELETE /api/v1/favorites/{recipeId}`

- **Purpose:** idempotently remove a favorite.
- **Auth:** Bearer. **Authz:** self only.
- **Request body:** none.
- **Success:** `204 No Content` (also if not currently favorited).
- **Errors:** `400 MALFORMED_REQUEST`; `401`. (No recipe existence check.)

### 5.4 `GET /api/v1/favorites/status?recipeIds=...`

- **Purpose:** batch favorite status for the current user (used by recipe detail/cards).
- **Auth:** Bearer. **Authz:** self.
- **Query params:** `recipeIds` comma-separated UUIDs, 1–100.
- **Success:** `200 OK`:

```json
{ "favoritedRecipeIds": ["uuid"] }
```

- **Errors:** `400 VALIDATION_FAILED`; `401`.

---

## 6. Gateway-Level Behavior

| Situation | Gateway response |
|---|---|
| Request to `/internal/**` | `404 RESOURCE_NOT_FOUND` |
| Unknown path | `404 RESOURCE_NOT_FOUND` |
| Missing/invalid/expired Bearer on protected route | `401` matching envelope |
| Service connection refused / unavailable | `503 DEPENDENCY_UNAVAILABLE` |
| Service timeout | `504 GATEWAY_TIMEOUT` |
| CORS disallowed origin | Standard CORS rejection (no `Access-Control-Allow-Origin`) |
| Method not allowed by route/method rules | `405 METHOD_NOT_ALLOWED` or service error |

Gateway protected path rules (proposed):

- Public: `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`, `GET /.well-known/jwks.json`, `GET /api/v1/home`, `GET /api/v1/categories`, `GET /api/v1/recipes`, `GET /api/v1/recipes/{id}`.
- Protected: `POST /api/v1/auth/logout-all`, all `/api/v1/users/**` except none, `GET /api/v1/recipes/mine`, `POST/PUT/DELETE /api/v1/recipes/**`, all `/api/v1/favorites/**`.
- Any request carrying an `Authorization` header is validated even on public routes; invalid token → `401`.

---

## 7. Validation Summary Matrix

| Field | Rule |
|---|---|
| email | valid email, ≤320 chars, normalized lowercase, unique |
| password | 8–72 bytes UTF-8, not blank |
| displayName | 2–100 chars trimmed |
| avatarUrl / imageUrl | optional, absolute `http`/`https`, ≤2048 |
| title | 3–120 chars trimmed |
| description | 1–1000 chars |
| categoryId | must reference an existing category |
| difficulty | `EASY | MEDIUM | HARD` |
| prepMinutes / cookMinutes | integer 0–1440, not both 0 |
| servings | integer 1–100 |
| cookTip | ≤500 chars |
| ingredient.item | 1–200 chars required |
| ingredient.unit | ≤50 chars optional |
| ingredient.quantity | >0, ≤999999.99, numeric with ≤2 decimals; null allowed |
| ingredients count | 1–50 |
| step.instruction | 1–2000 chars |
| steps count | 1–50 |
| status | `DRAFT | PUBLISHED` |
| page / size | page ≥1; size 1–50 |
| q | ≤100 chars, trimmed |
| recipeIds batch | 1–100 valid UUIDs |

---

## 8. Deferred Endpoints (NOT in MVP contract)

Not designed as active endpoints; to be specified only after approval of their features/designs:

- Password reset request/confirm, email verification.
- Likes/unlikes, comments, ratings.
- Reports and moderation/admin endpoints.
- Admin user/category management.
- Notifications, premium/subscription/payment.
- Recipe image upload (only `imageUrl` is in MVP).
- Batch "is favorited" is provided only via `/favorites/status`; no favorite info is embedded in recipe responses (avoids coupling recipe-service to interaction-service).
