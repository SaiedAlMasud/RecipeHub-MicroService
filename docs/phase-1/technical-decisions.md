# RecipeHub — Phase 1: Technical Decisions, Risks, and Open Questions

> **Historical snapshot:** This Phase 1 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Status:** Phase 1 design deliverable — awaiting approval
**Date:** 2026-12-26
**Scope:** Decision register only. Nothing in this document is implemented.

Related: all other `docs/phase-1/*.md` documents.

---

## 1. Decision Status Legend

- **Confirmed** — explicitly decided by the project owner; do not change without approval.
- **Validated / Proposed** — design recommendation derived from Phase 0 and the design reference; requires approval before the dependent implementation phase.
- **Deferred** — explicitly not part of MVP; requires requirements, design, and approval before any work.
- **Blocking** — the phase indicated cannot start/complete without the decision.

---

## 2. Confirmed Decisions (Do Not Change)

| # | Decision |
|---|---|
| C1 | Frontend: React + TypeScript + Vite; follows `design/RecipeHub redesign.html`. |
| C2 | Backend: Java + Spring Boot; microservices architecture. |
| C3 | Authentication: Spring Security; email + password; **no Google login**; no external auth provider for MVP. |
| C4 | Database: PostgreSQL; each microservice owns a separate database; initially one local PostgreSQL server instance may host them; no shared application database; no direct cross-service DB access; no cross-database foreign keys. |
| C5 | Databases: `auth_db`, `recipe_db`, `interaction_db`. |
| C6 | Infrastructure: Docker, CI/CD, deployment are later phases; no implementation now. |
| C7 | Three business services + API Gateway; no speculative extra services. |

---

## 3. Validated / Proposed Design Decisions

These are recommended by this design and should be approved as a package (individual items can be overridden):

| # | Proposed decision | Reference |
|---|---|---|
| P1 | JWT access (RS256, 15 min) + opaque refresh token (7 days, rotating, SHA-256 hash in DB, HttpOnly/Secure/SameSite=Strict cookie). | `authentication-design.md` |
| P2 | Each service validates JWTs as a resource server; gateway validates at the edge; no shared session store. | `authentication-design.md` |
| P3 | Base API `/api/v1`; consistent error envelope; 1-based pagination (`page` default 1, `size` default 9 max 50). | `api-contracts.md` |
| P4 | Registration returns access token + refresh cookie (auto-login). | `microservices-design.md` |
| P5 | Favorites is the only interaction in MVP; likes/comments/ratings/reports deferred. | `microservices-design.md` |
| P6 | Recipe `fields`: difficulty, cook's tip, draft/published status included (design-derived). | `microservices-design.md` |
| P7 | Structured ingredients (`quantity`, `unit`, `item`) to enable serving scaling. | `database-design.md` |
| P8 | `favorite_count` denormalized in `recipe_db`, updated by interaction-service via internal API (best effort). | `service-communication.md` |
| P9 | Author data enriched by recipe-service calling auth-service internal batch API with 60 s cache and fallback. | `service-communication.md` |
| P10 | Access-token revocation is not immediate; residual validity ≤ 15 min. | `authentication-design.md` |
| P11 | Ownership failure: published resource owned by another → 403; invisible draft/deleted resource → 404. | `api-contracts.md` |
| P12 | Password policy: 8–72 bytes, BCrypt strength 12. | `authentication-design.md` |
| P13 | Soft delete for recipes (proposed; see D9). | `microservices-design.md` |
| P14 | Internal `/internal/**` endpoints protected by `X-Internal-Api-Key` for MVP (proposed; see D3). | `service-communication.md` |
| P15 | No message broker, no Redis, no distributed transactions in MVP. | `service-communication.md` |

---

## 4. Open Decisions Requiring Approval

Each item lists: **Decision required / Options / Recommended / Reasoning / Blocking**.

### D1 — API Gateway (Approved)
- **Approved outcome:** Use **Nginx** as the API Gateway/reverse proxy. Do not add Spring Cloud Gateway.
- **Constraint:** Nginx Open Source does not provide built-in JWT validation equivalent to Spring Cloud Gateway. The edge JWT validation approach must be documented and validated before authentication implementation; every backend service must independently validate access JWTs.
- **Blocking:** Resolved for foundation phase; edge JWT validation remains an authentication-phase design item.

### D2 — Exact dependency versions (Spring Boot 4.2.1 Approved)
- **Approved outcome:** **Spring Boot 4.2.1 is approved.**
- **Decision required:** Verify and pin compatible stable versions for Java LTS, PostgreSQL major, springdoc, Flyway, Tailwind major (v3 vs v4), React/TypeScript/Vite/Node at Foundation start.
- **Recommended:** Verify and pin a compatible stable set at the start of the foundation phase (Java 21 LTS, Spring Boot 4.2.1, PostgreSQL 18-compatible Flyway, Tailwind one major chosen once).
- **Reasoning:** Avoids version guesses and incompatibilities; remaining stack versions must be verified and pinned.
- **Blocking:** **Yes — foundation phase.**

### D3 — Internal service-to-service authentication
- **Decision required:** How `/internal/**` endpoints authenticate service callers in MVP.
- **Options:** (a) shared secret header `X-Internal-Api-Key` from env; (b) mTLS/service certificates now; (c) forward end-user JWT.
- **Recommended:** (a) API key header for MVP, with network isolation/mTLS later when infrastructure exists.
- **Reasoning:** Works for guest-triggered calls (author enrichment) where no user JWT exists; no extra infrastructure; not hardcoded. mTLS is stronger but premature without container/network phase. Forwarding user JWT fails for anonymous browsing.
- **Blocking:** **Yes — cross-service integration (recipe/interaction phases)**; can be decided before Phase 3/4. Not needed for auth-only Phase 2.

### D4 — Recipe image handling
- **Decision required:** Image URL only vs file upload vs both.
- **Options:** (a) URL only; (b) upload to local/service storage; (c) both; (d) object storage (deferred).
- **Recommended:** (a) URL only for MVP (`imageUrl` field); keep abstraction for later upload/object storage; UI shows URL input (drop-zone upload disabled/hidden until approved).
- **Reasoning:** Design shows both, but upload requires storage, validation, security, and deployment decisions; URL-only satisfies MVP recipe display. Phase 0 recommended URL-only.
- **Blocking:** **Yes — recipe creation phase (Phase 3).**

### D5 — Ingredient unit field and serving scaling rounding
- **Decision required:** (i) Add a Unit input to each ingredient row (design has only Amount + Ingredient); (ii) define scaling display/rounding rules.
- **Options:** (i.a) Add `unit` field to form and API; (i.b) keep combined "amount text" and parse for scaling. (ii.a) common fractions (¼, ½, ⅓, ¾, ⅔) to nearest practical value; (ii.b) decimal rounded to 2 decimals; (ii.c) round to nearest 0.25.
- **Recommended:** (i.a) add Unit field (small, design-system-consistent extension); (ii) display scaled quantities using nearest common fraction when close, else 2 decimals, cap at max servings 100; non-numeric (null quantity) not scaled.
- **Reasoning:** Reliable scaling requires structured quantity + unit; free-text parsing is fragile. Fraction display matches the design's existing "½ tsp" style.
- **Blocking:** **Yes — Phase 3 recipe form/detail.**

### D6 — Categories model and "Quick & easy" chip
- **Decision required:** Fixed seeded categories vs admin-managed; and the meaning of "Quick & easy".
- **Options:** (a) seed 5 categories (Breakfast, Lunch, Dinner, Dessert, Vegetarian) in Flyway; admin management later; (b) admin-managed from start. For "Quick & easy": (x) shortcut to cooking-time filter; (y) make it a category; (z) remove.
- **Recommended:** (a) fixed seeded 5; (x) treat "Quick & easy" as a link to `/recipes?cookTime=under30` (not a category).
- **Reasoning:** Admin UI/design/workflow does not exist; seeding matches design category list; "Quick & easy" is a quality/time shortcut, not a cuisine/category, and isn't in the Add Recipe category select.
- **Blocking:** **Yes — Phase 3 (schema/seed) and Phase 4 (home chip).**

### D7 — Home "Featured" and "Popular" data source
- **Decision required:** How home lists are populated.
- **Options:** (a) seeded/curated `featured` flag + `favorite_count` for popular; (b) computed by favorites only; (c) admin-managed curation.
- **Recommended:** (a) `featured`/`featured_rank` set in seed data for MVP (later admin-managed); popular by `favorite_count` desc then `published_at` desc.
- **Reasoning:** Cross-service aggregates are not directly queryable; seeded featured gives deterministic home content; `favorite_count` is maintained in recipe-service as designed.
- **Blocking:** **Yes — Phase 4.**

### D8 — Discovery filter/search semantics and page size
- **Decision required:** Confirm exact browse behavior.
- **Options:** (a) design set: `q` searches title + ingredient item; category multi-select (OR); difficulty multi-select (OR); cookTime buckets under30/30to60/over60 (OR); groups AND; sorts newest/popular/quickest; page size 9; (b) alternative filter set.
- **Recommended:** (a).
- **Reasoning:** Directly maps the Browse design and API contract; backend pagination prevents loading all recipes.
- **Blocking:** **Yes — Phase 4.**

### D9 — Recipe deletion semantics
- **Decision required:** Hard delete vs soft delete.
- **Options:** (a) soft delete (`deleted_at`, hidden everywhere, recoverable); (b) hard delete (cascade ingredients/steps).
- **Recommended:** (a) soft delete.
- **Reasoning:** Safer for user data/future moderation; preserves history; favorites handled lazily; API behavior (204, no longer visible) is the same. Hard delete can be revisited for account-deletion requirements.
- **Blocking:** **Yes — Phase 3 schema.**

### D10 — Refresh token family absolute lifetime
- **Decision required:** Should rotating refresh tokens have an absolute session cap?
- **Options:** (a) 30-day absolute family lifetime + 7-day per-token TTL; (b) purely sliding 7-day TTL indefinitely.
- **Recommended:** (a) 30 days absolute (configurable).
- **Reasoning:** Limits indefinite session extension from a stolen cookie while preserving the validated 7-day refresh token lifetime.
- **Blocking:** **No — can be finalized in Phase 2 configuration; recommended now.**

### D11 — Profile fields and edit screen
- **Decision required:** Confirm profile fields and approve a design approach for the undesigned Profile/Edit Profile views.
- **Options:** Fields: (a) displayName, email (read-only), avatarUrl only; (b) add bio etc. Screens: (x) provide designs; (y) derive from design system.
- **Recommended:** (a) three fields matching registration; (y) derive Profile/Edit Profile views from the existing design system with approval.
- **Reasoning:** Matches registration design and `UserProfile` API; no requirement exists for bio.
- **Blocking:** **Yes — Phase 2/6 frontend profile screens.**

### D12 — Missing design states/screens (derived patterns)
- **Decision required:** Approve deriving undesigned states/screens from the design system, or provide designs.
- **Options:** (a) provide designs for loading, empty, error, 404/403, Saved full view, Profile, Edit Profile, confirm dialogs, toasts; (b) approve deriving them consistently from existing tokens/components.
- **Recommended:** (b) approve derived patterns for: loading skeletons/spinners, empty states, error/retry states, 404/403 pages, confirmation dialogs, toasts, Saved/Profile/Edit Profile screens, edit-mode recipe form, owner edit/delete controls on detail.
- **Reasoning:** Many screens/states have no reference; waiting blocks frontend work; deriving from the established design system preserves visual identity.
- **Blocking:** **Yes — relevant frontend phases (Phase 2 profile, Phase 3 edit/delete, Phase 4 empty/error states).**

### D13 — Fonts hosting
- **Decision required:** Self-host Fraunces/Inter woff2 vs Google Fonts CDN.
- **Options:** (a) self-host woff2 (OFL) in `frontend/src/assets`; (b) Google Fonts CDN; (c) embedded export fonts (not recommended as runtime dependency).
- **Recommended:** (a) self-host.
- **Reasoning:** No third-party runtime dependency, privacy/offline-friendly, OFL permits redistribution. Font files can be obtained from Google Fonts OFL.
- **Blocking:** **Yes — frontend foundation.**

### D14 — Footer contact content
- **Decision required:** Keep placeholder email/phone/address/social links or provide real values.
- **Options:** (a) provide real values; (b) render as non-functional placeholders (no fake contact claims) until real values exist.
- **Recommended:** (b) mark as placeholders/non-links until real values are supplied.
- **Reasoning:** Design values (`support@recipehub.com`, `+880 1234-567890`, Dhaka) appear to be placeholders; avoid publishing misleading contact details.
- **Blocking:** **No — cosmetic/content; decide before frontend completion.**

### D15 — Recipe form fields missing from design (Cook's tip) and share behavior
- **Decision required:** Add Cook's tip input to the Add/Edit form (detail displays it); define Share button behavior.
- **Options:** Cook's tip: (a) add optional textarea to form; (b) remove tip from detail. Share: (x) Web Share API with clipboard fallback; (y) copy link only; (z) omit.
- **Recommended:** (a) add optional Cook's tip field; (x) Web Share with clipboard fallback (copy link).
- **Reasoning:** Detail page displays Cook's tip, so it must be enterable; share is shown on detail and Web Share + clipboard works without new dependencies.
- **Blocking:** **Yes — Phase 3 frontend.**

### D16 — Admin bootstrap and optional feature scope
- **Decision required:** Confirm likes/comments/ratings/reports/notifications/premium remain deferred; decide admin bootstrap mechanism (needed only when admin is built).
- **Options:** (a) defer all optional features; bootstrap admin later via operator config/migration; (b) include any now.
- **Recommended:** (a) defer; no admin endpoints in MVP; when needed, promote a configured existing user by email via an operator-run mechanism (no default credentials).
- **Reasoning:** No designs/requirements exist for these; plan forbids unapproved features; admin bootstrap isn't needed until admin scope is approved.
- **Blocking:** **No for MVP; yes for admin phase (Phase 5+).**

### D17 — Email-dependent flows (password reset, email verification)
- **Decision required:** Include in MVP? Which email provider?
- **Options:** (a) defer both until an email provider is approved; (b) implement with an approved provider now.
- **Recommended:** (a) defer; include no reset/verification endpoints/tables in MVP; document limitation.
- **Reasoning:** No provider/templates/secrets approved; adds external dependency and security surface. Plan says evaluate before implementation.
- **Blocking:** **No — explicitly deferred; needed before those features.**

### D18 — Testing databases and additional test tools (Approved)
- **Decision required:** Approve test infrastructure/tools.
- **Options:** (a) early phases use local PostgreSQL for integration/migration tests; Testcontainers when Docker approved (Phase 8); contract testing via OpenAPI checks now and Spring Cloud Contract/Pact once approved; MSW and Playwright require approval. (b) introduce Docker earlier/Testcontainers now.
- **Recommended:** (a), explicitly approving MSW (frontend API mocking), Playwright (E2E), and one contract-testing tool when those phases arrive.
- **Approved/recorded outcome:** Local PostgreSQL is used with a separate `*_db_test` database per service: `auth_db_test`, `recipe_db_test`, and `interaction_db_test`, each owned by and accessible only to its corresponding service's least-privilege role. Docker/Testcontainers remain deferred to Phase 8; no H2 fallback.
- **Reasoning:** Docker is a later phase; real PostgreSQL is required (H2 not acceptable); tools improve test quality but are not in the currently approved stack.
- **Blocking:** **Yes for foundation/Phase 2 testing setup (local PostgreSQL decision); later tools block their respective phases only.**

### D19 — Git initialization
- **Decision required:** Initialize Git and first commit in the foundation phase.
- **Options:** (a) yes; (b) no.
- **Recommended:** (a) yes.
- **Reasoning:** Plan requires Git/GitHub; workspace currently is not a repository. Complete `.gitignore` before first commit; no secrets committed.
- **Blocking:** **Yes — foundation phase (repository workflow).**

### D20 — Legacy `database/migrations/` directory
- **Decision required:** Remove/deprecate the shared placeholder directory.
- **Options:** (a) deprecate and leave empty (no use); (b) remove it in foundation phase.
- **Recommended:** (a) deprecate now; remove after approval in foundation phase.
- **Reasoning:** Migrations are owned per service; a shared directory would confuse ownership. No files exist there.
- **Blocking:** **No.**

### D21 — Access token / login hardening extras
- **Decision required:** Approve basic login throttling in MVP and whether refresh/logout endpoints need dual CSRF token vs custom header + SameSite.
- **Options:** (a) custom `X-CSRF-Header` + SameSite=Strict + Origin allow-list; basic login throttling later; (b) implement full CSRF token double-submit + rate limiting now.
- **Recommended:** (a); evaluate rate limiting/denylist in a later hardening phase.
- **Reasoning:** Layered CSRF mitigations are sufficient for JSON API; rate limiting requires storage/design. Basic throttling can be added in Phase 2 without extra infrastructure if desired.
- **Blocking:** **No — Phase 2 can proceed with recommended approach.**

### D22 — Registration duplicate-email enumeration trade-off
- **Decision required:** Accept `409 EMAIL_ALREADY_EXISTS` on registration (reveals whether an email exists) vs always generic success/email flow.
- **Options:** (a) 409 with generic message (current contract); (b) generic response + email verification (requires email provider — deferred).
- **Recommended:** (a) for MVP, documented privacy trade-off; revisit with email verification.
- **Reasoning:** Email verification is deferred; without it, users need immediate feedback; login remains enumeration-safe.
- **Blocking:** **No — contract already assumes (a); confirm.**

### D23 — Ownership error status for published recipe modification
- **Decision required:** Confirm 403 vs 404 when an authenticated non-owner tries to update/delete another user's published recipe.
- **Options:** (a) 403 FORBIDDEN for published resources, 404 for drafts/deleted/missing; (b) always 404.
- **Recommended:** (a) as documented in API contracts.
- **Reasoning:** Clear semantics; draft existence is still hidden. If hiding existence of published recipes is desired, switch to 404.
- **Blocking:** **No — can confirm before Phase 3 API implementation.**

---

## 5. Risks Register

| # | Risk | Area | Likelihood / Impact | Mitigation |
|---|---|---|---|---|
| R1 | Gateway/dependency version incompatibility | Build/deps | Medium / Medium | D1/D2: use Nginx gateway, Spring Boot 4.2.1 approved; pin remaining compatible versions and verify in foundation |
| R2 | Scope creep into deferred features (likes, comments, notifications, payments, moderation) | Delivery | High / High | Confirmed MVP scope; only approved features; defer service creation |
| R3 | Missing design screens/states lead to inconsistent UI | Frontend | High / Medium | D12: approve derived patterns or provide designs |
| R4 | Token security mistakes (localStorage, refresh reuse, weak keys, missing CSRF) | Security | Medium / High | Follow auth design; security tests; secrets via env; review checklist |
| R5 | Internal APIs exposed through gateway or weakly protected | Security | Medium / High | Gateway blocks `/internal/**` and strips headers; internal API key; tests; network isolation later |
| R6 | Distributed data inconsistency (favorite_count drift, orphaned favorites, stale author names) | Data | Medium / Medium | Best-effort updates, lazy cleanup, cache TTL, fallback, documented eventual consistency |
| R7 | Missing email provider leaves no password reset | Product/Security | Medium / Medium | Explicitly deferred (D17); document MVP limitation |
| R8 | Ingredient scaling correctness/rounding disputes | Product | Medium / Medium | D5: approve model and rounding rules before Phase 3 |
| R9 | Image storage decision blocks creation UX | Product | Medium / Medium | D4: URL-only MVP; storage abstraction later |
| R10 | No Docker/Testcontainers in early phases slows reliable test setup | Testing | Medium / Medium | D18: local PostgreSQL with per-service test databases |
| R11 | Secrets committed (DB passwords, JWT private key, internal API key) | Security | Medium / High | `.env.example` only, `.gitignore` `.env*`, env injection, no secrets in docs |
| R12 | Spring Security + resource servers misconfigured (token accepted where not intended, CORS too broad) | Security | Medium / High | Explicit matchers, tests per endpoint, narrow CORS, CORS at gateway only |
| R13 | Favorite count race/concurrency drift | Data | Medium / Low | Atomic SQL increment with non-negative check; best-effort; reconcile later if needed |
| R14 | Browse/search performance degrades with ingredient joins/trigram | Performance | Medium / Medium | Indexes per DB design; `EXPLAIN ANALYZE`; pagination enforced; benchmark with synthetic data |
| R15 | Admin/moderation features built ad hoc without designs | Process | Medium / Medium | Deferred; require requirements/design/approval (D16) |
| R16 | Over-engineering with shared libraries/extra infra | Architecture | Low / Medium | No shared code module, no broker/Redis, minimal services |
| R17 | Git repo absent / history lost | Process | Low / Low | D19: initialize in foundation phase |
| R18 | SameSite=Strict cookie assumption breaks in cross-site deployment | Security/Deployment | Low / Medium | Document same-site deployment assumption; revisit cookie policy at deployment phase |
| R19 | 15-minute access-token residual validity after logout/ban | Security | Low / Medium | Accepted for MVP; denylist/token-version option documented |
| R20 | Duplicate-email disclosure on registration | Privacy | Low / Low | D22 trade-off; revisit with email verification |

---

## 6. Missing Requirements Summary

1. Exact business validation limits (lengths/ranges) are proposed here and need final confirmation (currently derived from design/plans).
2. Serving-size scaling rounding/display rules and maximum servings.
3. Recipe image storage strategy beyond URL-only.
4. Home featured/popular curation process for beyond MVP.
5. Admin workflows, report reasons/statuses, moderation actions (deferred).
6. Notification channels/templates/provider (deferred).
7. Premium/subscription/payment plans and business rules (deferred).
8. Account deletion/export behavior and legal pages (not designed).
9. Email verification and password reset requirements/provider (deferred).
10. Real footer contact details and social links.
11. Visual designs for loading/empty/error states, Profile/Saved/Edit Profile, admin, confirmations.
12. Localization/accessibility targets beyond the proposed WCAG 2.1 AA and English-only.
13. Concrete rate-limiting thresholds and account lockout policy.
14. Deployment topology and cross-site cookie implications (later phase).

---

## 7. Approvals Needed Before Implementation

**To start the foundation phase:**
- D1 Nginx gateway (approved; Spring Cloud Gateway excluded).
- D2 version pinning plan (Spring Boot 4.2.1 approved; remaining versions verified at start of foundation).
- D13 fonts hosting.
- D18 local PostgreSQL testing approach (+ later tool approvals as needed).
- D19 Git initialization (Git is already initialized).
- D12 derived design-state patterns (approved).

**Before authentication implementation:**
- P1/P2/P10/P12 (auth package), D10, D11, D17 (confirm deferral), D21, D22.

**Before recipe implementation:**
- D3 internal API auth, D4 image handling, D5 units/scaling, D6 categories, D9 deletion, D12 state designs, D15 form/share.

**Before discovery/favorites:**
- D7 home curation, D8 filter semantics, D3 internal API auth, D18 contract-testing tool if adopted.

**Before later phases:**
- D16 optional feature scope/admin, D14 footer, D20 legacy folder, D23 ownership status (non-blocking).

None of these decisions has been silently treated as confirmed beyond its stated status.
