# RecipeHub — Phase 0: Requirements and Architecture Review

> **Historical snapshot:** This Phase 0 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Document status:** Draft for approval (Phase 0 deliverable)
**Date:** 2026-12-26
**Scope:** Read-only review of `AGENTS.md`, `plan.md`, `design/RecipeHub redesign.html`, and the current repository state.
**No implementation, schema, migration, dependency, configuration, Docker, CI/CD, or deployment changes were made.**

> **Reading note:** This single report intentionally covers all Phase 0 deliverables listed in `plan.md` §14 (requirements, architecture, service boundaries, authentication design, database ownership, API strategy, roadmap). Detailed sub-documents under `docs/requirements/`, `docs/architecture/`, etc. can be split out after this report is approved, if desired.

---

## 1. Project Understanding

RecipeHub is a greenfield, web-based recipe management and sharing platform. Users discover, create, manage, save, and interact with recipes. The approved shape is:

| Area | Approved decision |
|---|---|
| Frontend | React + TypeScript + Vite, React Router, Tailwind CSS, React Hook Form, Zod, Axios or Fetch |
| Backend | Java 21+ (or newer approved LTS), Spring Boot, Spring Web, Spring Security, Spring Data JPA / Hibernate, Bean Validation, Actuator, Maven, Flyway |
| Database | PostgreSQL only (no MongoDB/MySQL/SQLite) |
| Architecture | Microservices with an API Gateway, REST communication |
| API docs | OpenAPI / Swagger UI |
| Auth | Spring Security (no external auth provider without approval) |
| Version control | Git + GitHub |
| Later phases only | Docker, Docker Compose, GitHub Actions/CI-CD, deployment |
| Design source of truth | `design/RecipeHub redesign.html` |

**Development discipline (from `AGENTS.md` + `plan.md`):**
- Phase-by-phase only; each phase needs explicit approval before the next begins.
- No unapproved features, no unapproved microservices, no unapproved libraries/brokers/cloud services.
- Backend enforces all authorization, ownership, and validation; frontend validation is additive.
- Design files are authoritative; do not redesign, remove elements, or invent visuals.
- Never hardcode or commit secrets.

**Phase 0 objective:** resolve ambiguities in scope, service boundaries, authentication, data ownership, and design coverage **before** any code is written. This report is that decision package.

---

## 2. Current Repository Status

```text
/home/ankon/RecipeHub
├── AGENTS.md                     (1,241 bytes — present)
├── plan.md                       (36,690 bytes — present)
├── README.md                     (empty)
├── .gitignore                    (empty)
├── design/
│   ├── README.md                 (empty)
│   └── RecipeHub redesign.html   (6.4 MB — design source of truth)
├── docs/
│   ├── api/                      (empty)
│   ├── architecture/             (empty)
│   ├── database/                 (empty)
│   └── requirements/             (empty)
├── backend/                      (empty)
├── frontend/                     (empty)
├── database/
│   ├── documentation/            (empty)
│   └── migrations/               (empty)
├── infrastructure/
│   ├── docker/                   (empty)
│   └── scripts/                  (empty)
└── .github/
    └── workflows/                (empty)
```

Findings:
- **No application code, configuration, migrations, tests, or dependencies exist.** Only `AGENTS.md`, `plan.md`, and the design HTML have content.
- **The directory is a Git repository** (`.git` is present) and Git is already initialized. Repository hygiene (`.gitignore`) and baseline commits remain Foundation tasks.
- `.gitignore` and `README.md` are placeholders with zero bytes.
- `docs/` already exists with the structure suggested in `plan.md` §18, so writing `docs/phase-0-review.md` does not require creating `docs/`.
- `database/migrations/` exists as an empty placeholder. Actual Flyway migrations will live with each owning service (recommended), so this shared folder is likely to become obsolete or documentation-only — confirm in Phase 1.
- The design HTML is a **design-tool export wrapped in two layers of a custom bundler** (base64/gzip manifest, dynamic-component syntax `<dc-import>`, `<sc-for>`, `<sc-if>`, `<sc-raw-*>`, inline React UMD from CDN). It was decoded and inspected read-only for this review; it is **not** directly runnable/copyable application code and should be treated strictly as a visual reference.

---

## 3. Frontend Design Analysis

### 3.1 What the design file contains

Decoding the export reveals **9 page/component documents**:

| # | Title | Role |
|---|---|---|
| 0 | RecipeHub home | Route `/` |
| 1 | RecipeHub browse recipes | Route `/recipes` |
| 2 | RecipeHub recipe details | Route `/recipes/:id` |
| 3 | RecipeHub login | Route `/login` |
| 4 | RecipeHub register | Route `/register` |
| 5 | RecipeHub my kitchen | Route `/dashboard` (authenticated) |
| 6 | RecipeHub add a recipe | Route `/recipes/new` (design also used for edit) |
| 7 | RecipeHub header | Shared `SiteHeader` component preview |
| 8 | RecipeHub footer | Shared `SiteFooter` component preview |

Routes are implied by the file names linked inside the design: `Main.dc.html`, `Recipes.dc.html`, `Recipe.dc.html`, `Login.dc.html`, `Register.dc.html`, `Dashboard.dc.html`, `NewRecipe.dc.html`.

The header and footer each define state/props:
- `SiteHeader`: `user` (boolean, default false), `active` (`home | recipes | kitchen | none`). Guest vs. user navigation is conditional.
- `SiteFooter`: static.

### 3.2 Design system (tokens)

**Colors**

| Token / use | Value |
|---|---|
| Ink / primary text / dark button bg | `#1B1A17` |
| Muted text | `#6B6760` |
| Line / borders | `#E7E3DB` |
| Page background | `#FBFAF7` |
| Accent (primary action, links on hover, numbers) | `#C73E1D` |
| Accent hover (darker) | `#A93216` |
| Card / input surface | `#FFFFFF` |
| Input border | `#D9D4C9` |
| Accent tint (tips, category badge on detail) | `#FBEAE5` with text `#A93216` |
| Published badge | `#E9EEE2` bg / `#3F5A2A` text |
| Draft badge | `#F4ECCB` bg / `#6B5200` text |
| Illustration backgrounds | `#F2E8D8`, `#E9EEE2`, `#F6E1D6`, `#F4ECCB`, `#EFE4EA`, `#E6EAEE` |
| Illustration "food" fills | `#D9A441`, `#E0A33A`, `#E8D9BD`, `#D8B947`, `#8A3B1F`, `#E9B93A`, `#EADFC9`, `#7C9A5B`, `#B5532B`, `#C9A55B` |

**Typography**
- Headings: **Fraunces** (serif), weights 500/600, negative tracking `-0.02em` to `-0.035em`; display sizes `clamp(40px…92px)`.
- Body/UI: **Inter**, weights 400/500/600; labels 14–16px; meta 13–15px muted.
- Uppercase eyebrow/section labels: 13px, letter-spacing 0.1–0.14em.
- Fonts are Google Fonts (OFL licensed; font files are embedded in the export). Production should self-host or use Google Fonts consistently.

**Layout / spacing**
- Max content width **1280px**, centered, horizontal padding `clamp(20px, 4vw, 48px)`.
- Header min-height 76px; footer top border, 64px top padding, two-tier layout.
- Section vertical rhythm: 96px / 112px padding between major sections.
- Card grid gaps: 40–44px row / 28px column.
- Radii: pills and buttons `999px`; badges/pills `999px`; inputs `14px`; cards/images `20–24px`; hero panels/CTA `28–32px`; avatars `50%`.
- Buttons/inputs min-height: 44–56px (primary CTAs 56px, header buttons 44px).
- Elevation is minimal: borders (`1px solid #E7E3DB`) and surface color shifts, almost no shadows.

**Motion & accessibility**
- Focus-visible outline: `2px solid #C73E1D`, offset 3px.
- Transitions: color/background 0.2–0.25s; image "plate" scale on card hover 0.5s; arrow shift on popular rows; hero entrance `rise` animation (staggered 0–0.24s).
- `prefers-reduced-motion` disables animations/transitions.
- Labels exist for most inputs; some icon-only buttons have `aria-label`s.
- Headings use `text-wrap: balance/pretty` where supported.
- No color-contrast testing performed; accent on white / muted on cream appears acceptable but should be verified during implementation.

**Illustrations instead of photos**
- Every recipe/profile image in the design is an **abstract CSS composition** (soft background + translucent white circle + colored inner circle), not real photography. The recipe detail, login, register, and add-recipe pages use `data-picture-slot` placeholders ("Recipe photo", "Drop a recipe photo", "Your photo", "Photo").
- This means real food photography and image assets must be sourced/provided separately; the design does not include them.

**Icons** are inline SVGs with 1.6–2px strokes, 16–24px, round caps/joins. No icon library is required; a small local icon component set is sufficient.

### 3.3 Shared components

| Component | Used on | Notes |
|---|---|---|
| `SiteHeader` | Home, Browse, Recipe details, Dashboard, Add recipe | Logo + Home / Recipes / (My kitchen) nav; guest: Log in + Register; user: "New recipe" + avatar; active link underline in accent; `user` and `active` props. |
| `SiteFooter` | Same pages as header | Brand blurb, Explore links, Contact block (support email/phone/Dhaka), copyright, social links. Not shown on Login/Register. |
| `Logo` | Header, footer, Login, Register | Accent circle with inner background dot + "RecipeHub" Fraunces wordmark; CSS-only, no asset file. |
| `Button` | All pages | Variants: dark pill (`.bd` → hover accent), accent pill (`.ba` → hover darker), outline pill (`.ob` → hover invert), icon-button circle (`.ib`), text link (`.nl`/`.tl`). |
| `RecipeCard` | Home (featured), Browse grid, Recipe detail related, Dashboard saved | Image plate area, category pill overlay, Fraunces title, meta line. Variations: 4:3 vs 5:4 vs 16:10 aspect; sizes 22–26px title; optional badge. |
| `CategoryChip` | Home | Pill filter link with hover invert. |
| `PopularRecipeRow` | Home | Rank number, 72px thumbnail, title/meta, arrow icon; hover row background/padding. |
| `SectionHeading` | Home, Dashboard | Fraunces title + optional "View all"/"See all" underlined link. |
| `StatBlock` | Recipe details | Uppercase label + Fraunces value (Prep / Cook / Serves / Difficulty). |
| `FormField` | Login, Register, Add recipe | Label + `.fld` input/textarea/select; 52–56px height; focus ring/border. |
| `CheckboxFilterRow` | Browse sidebar, recipe ingredients | `.fl` / `.ing` patterns with accent-colored checkbox. |
| `SegmentedRadio` | Add recipe difficulty | Radio pills (`.seg`). |
| `StatusBadge` | Dashboard table | Published / Draft pills. |
| `Pagination` | Browse | Circular page buttons, active dark, prev/next chevrons. |
| `Tabs` | Dashboard | My recipes / Saved recipes / Profile with active underline. |
| `Callout` | Recipe details Cook's tip, Add recipe Tips | Tinted rounded panel (`#FBEAE5`) with uppercase accent label. |
| `Avatar` | Recipe detail author, dashboard profile, header button | Initials circle or photo slot. |

### 3.4 Page-by-page breakdown

#### Home (`Main`)
- **Layout:** Header → hero (two columns: text/search on left, decorative plate composition + floating "Shorshe Ilish · 40 min · Medium" card on right) → "Browse by" category chip row → Featured recipes (3-column responsive grid) → Popular right now (two columns: intro text left, ranked list right) → "How it works" 3-step band → dark CTA panel ("Got a recipe worth sharing?" + "Create a free account") → Footer.
- **Copy:** "Share · Discover · Cook", headline "Recipes from home cooks, for home cooks.", subcopy, search input "Search recipes or ingredients" + "Browse recipes" button.
- **Categories shown:** Breakfast, Lunch, Dinner, Dessert, Vegetarian, Quick & easy.
- **Implied behavior:** search submits to Browse; category chips navigate to Browse (ideally pre-filtered); featured/popular are backend-driven lists with links to details; CTA → Register.
- **Gaps:** No loading/empty/error design for featured/popular sections; no "pagination" for these; links all go to the same static pages.

#### Browse Recipes (`Recipes`)
- **Layout:** Header → title "Browse recipes" + subtitle + search/sort row → two-column content: left filter sidebar (Category, Difficulty, Cooking time) and right results (count "Showing 9 recipes", 3-column card grid, centered pagination) → Footer.
- **Controls:** Search by name/ingredient; sort select (Newest first, Most popular, Quickest); checkboxes for category and difficulty; radio for cooking time (Under 30 / 30–60 / Over 60 min); "Clear filters" link; previous/numbered/next pagination.
- **Implied behavior:** backend paginated/filtered/sorted results; URL query state desirable; sidebar filters can be applied together; clear resets.
- **Gaps/ambiguities:**
  - Plan mentions filtering by **ingredients** and **prep/cooking time**, while design exposes **difficulty** and coarse cooking-time buckets; confirm exact filter set and whether ingredient filtering is a text match or structured.
  - No empty-results state, loading skeleton, or error state.
  - Mobile layout: sidebar is `flex: 0 0 220px`; below ~220px content width it may wrap but no mobile filter drawer/filter button is specified.
  - Page size is not defined; design shows 9 cards on page 1.

#### Recipe Details (`Recipe`)
- **Layout:** Header (user-mode in preview) → back link → title block (category pill, huge Fraunces title, description, author avatar/name/"Home cook", Save and Share buttons) → full-width recipe photo placeholder (2.2:1) → stats band (Prep / Cook / Serves / Difficulty) → two-column body: sticky-looking Ingredients card with serving stepper (− 4 +) and checkbox ingredient list; Method section with numbered accent steps and Cook's tip callout → "More to cook" related cards → Footer.
- **Implied behavior:** Save toggles favorite; Share uses Web Share API/clipboard (unspecified); serving stepper re-scales ingredient quantities; ingredient checkboxes are local UI state; related recipes backend-driven.
- **Gaps:**
  - Ingredient scaling requires **structured amount + unit + ingredient** data. The Add Recipe design separates amount/ingredient fields; confirm model and rounding rules.
  - Design includes **difficulty** and **Cook's tip**, neither explicitly listed in `plan.md` §5.2 — must be confirmed.
  - No edit/delete controls for owner, no like button, no comments/ratings/report button in the design (plan lists likes/comments/ratings/reports as possible/required features).
  - No private/draft indicator or handling for unpublished recipes.
  - No 404/loading/error state designs.

#### Login (`Login`)
- **Layout:** Full-height split: left form column (logo, "Welcome back", subtitle, Email, Password, Login button, "Or continue with" divider, **Continue with Google** button, Register link) and right decorative tinted panel ("Share. Discover. Cook."). No header/footer.
- **Implied behavior:** email/password login; Google OAuth button exists visually.
- **Gaps/conflicts:**
  - **"Continue with Google" conflicts with `plan.md` §6.1** (no external auth platforms without explicit approval) and §5.1 (social login to be evaluated). Must be approved/removed/hidden.
  - No "Forgot password?" link, no email verification state, no error messaging, no loading state, no CSRF/session UI consideration.
  - The preview's form action is a static `Dashboard.dc.html`; real behavior is to be defined.

#### Register (`Register`)
- **Layout:** Mirror image of login: left decorative tinted panel, right form with Name, Email, **Profile image URL** (with circular preview "Photo"), Password, Confirm password, Create account button, Google button, Login link. No header/footer.
- **Implied behavior:** account creation with optional avatar URL; Google sign-up (same conflict).
- **Gaps:** Password rules not shown; terms/privacy consent absent; email verification flow absent; profile image URL field suggests URL-based avatars rather than upload in this phase; no Google config approval.

#### My Kitchen (`Dashboard`)
- **Layout:** Header (user) → profile row (avatar "Your photo", "Your kitchen" title, subtitle, Edit profile + New recipe buttons) → tabs (My recipes `4`, Saved recipes `3`, Profile) → My recipes table (columns: Recipe, Category, Status, Updated, actions Edit/Delete; rows show thumbnail, title, category, Published/Draft badge, relative date, edit/delete icon buttons; table min-width 760px in horizontal scroll container) → "Recently saved" 3-card grid → Footer.
- **Implied behavior:** lists the user's recipes with statuses and edit/delete; saved/favorites section; profile edit and a profile tab.
- **Gaps:**
  - Only the "My recipes" tab view is designed; **Saved recipes** and **Profile** views, plus **Edit profile** destination, have no design. Sidebar/tab navigation is link-only.
  - **Draft/Publish lifecycle** appears (Save as draft, Draft badge, Published badge) but is not explicitly defined in `plan.md` ("Set recipe visibility where required").
  - Delete confirmation UX not designed.
  - Pagination/empty state for the table and saved list not designed.
  - Account settings (change password, logout, delete account) are absent from the design.

#### Add a Recipe (`NewRecipe`)
- **Layout:** Header (user) → back link "My kitchen", "Add a recipe" title/subtitle → two-column form: left main column with section cards (Basics: title, short description, category select, difficulty segmented radios; Time and servings: prep min, cook min, serves; Ingredients: repeating amount + ingredient rows with remove buttons and "Add ingredient"; Method: repeating numbered textarea steps with "Add step"; footer actions "Save as draft" and "Publish recipe") and right sidebar (Photo drop area, "Or paste an image URL", Tips callout) → Footer.
- **Implied behavior:** create/edit recipe with dynamic ingredient and step rows; draft vs publish; image via drop/upload or URL.
- **Gaps/conflicts:**
  - No field for **Cook's tip**, which appears on the detail page.
  - No nutrition, tags, visibility (public/private), or servings unit — confirm not required.
  - Image upload backend/storage is undefined; design shows both drop zone and URL. Plan Phase 3 defers to "approved storage approach".
  - Client-side validation messages, error states, unsaved-changes handling, and edit-mode prefill are not shown.
  - Category select lists the same 5 categories as home (Quick & easy is not in the select) — confirm whether categories are fixed or admin-managed.

#### Header component preview (`SiteHeader`)
- Documents guest vs. authenticated states and active-link styling. Logged-in state removes "My kitchen" from the primary nav? (In preview the nav keeps "My kitchen" while `user` is true; the user state adds "New recipe" and avatar.) On narrow widths the header uses `flex-wrap`, so links wrap to additional rows rather than a hamburger menu.

#### Footer component preview (`SiteFooter`)
- Static; contact details are placeholders (support@recipehub.com, +880 1234-567890, Dhaka, Bangladesh) — confirm real/placeholder values.

### 3.5 Design-implied functionality not fully covered by `plan.md`

1. Google sign-in/up (both auth pages) — currently not allowed by plan.
2. Difficulty field and filter.
3. Draft vs. published recipe status and "Save as draft".
4. Cook's tip field.
5. Serving-size scaling of ingredient quantities.
6. Profile image URL at registration; "Your photo" on dashboard.
7. Dedicated Profile tab / Edit profile.
8. Share action on recipe detail.
9. "Quick & easy" chip distinct from the five categories.
10. Contact/footer content.

### 3.6 Pages/screens with no design reference (must be designed from the existing design system or approved separately)

- Forgot/reset password, email verification, change password, logout confirmation, account deletion.
- Saved recipes full view, Profile view, Edit profile.
- Recipe edit mode (reuse New Recipe layout), delete confirmation.
- Search empty results, loading skeletons, error pages (404/403/500), offline/network errors.
- Admin: reports queue, moderation actions, user management, category management, admin dashboard.
- Notifications center/preferences.
- Premium/subscription/payment pages (if approved).
- Legal pages (terms, privacy).
- Any mobile navigation drawer/filter sheet.

---

## 4. Functional Requirements Analysis

### 4.1 Feature inventory and classification

| Feature | Plan reference | Design coverage | Classification |
|---|---|---|---|
| Register / Login / Logout | §5.1 | Login, Register, header | **Core MVP** |
| Profile view/edit + avatar | §5.1 | Partial (design exists for profile image at register/dashboard; profile tab undesigned) | **Core MVP** |
| Change password | §5.1 | None | Core-ish (decide) |
| Password reset / email verification | §5.1, §6.2 | None | **Decision required** |
| Recipe CRUD (own) | §5.2 | New Recipe form, detail, dashboard table | **Core MVP** |
| Recipe fields: title, description, prep/cook, servings, category, ingredients, steps, image | §5.2 | All present; difficulty & tip extra | **Core MVP** (confirm difficulty/tip) |
| Draft / publish / visibility | §5.2 "where required" | Draft & Publish shown | **Decision required** |
| Image URL vs upload | §5.2 | Both shown | **Decision required** |
| Browse / search / filter / sort / pagination | §5.3 | Browse page | **Core MVP** (confirm filter set) |
| Recipe detail | §5.3 | Fully designed | **Core MVP** |
| Favorites ("Save") | §5.4 | Save button, recent saved | **Core MVP** |
| Likes | §5.5 | **Not in design** | Optional / defer |
| Comments & ratings | §5.5 "if included" | **Not in design** | Optional / defer |
| Reporting inappropriate content | §5.6 | **Not in design** | Phase 5 / defer unless required |
| Admin moderation (reports, recipes, categories, users, config, dashboards) | §4.4, §5.6 | **Not in design** | Phase 5 (requires design + approval) |
| Notifications | §5.7 | **Not in design** | Defer until channels/delivery confirmed |
| Premium / payment / subscriptions | §4.3, §5.8 | **Not in design** | Defer / not approved yet |
| Home featured/popular lists | Implicit in design | Home page | **Core MVP** (define curation rule) |

### 4.2 Roles and permissions

| Capability | Guest | Registered user | Premium | Admin |
|---|---|---|---|---|
| View home, browse/search public recipes, view recipe detail | ✔ | ✔ | ✔ | ✔ |
| Register/login | ✔ | — | — | — |
| Create/edit/delete own recipes | ✘ | ✔ (ownership enforced server-side) | ✔ | ✔ (own; or moderation actions per policy) |
| Save favorites / view own favorites | ✘ | ✔ (own only) | ✔ | ✔ |
| Like/unlike, comment/rate (if approved) | ✘ | ✔ (own interactions) | ✔ | ✔ |
| Report content | ✘ | ✔ (if approved) | ✔ | ✔ |
| Edit profile / change password | ✘ | ✔ (own) | ✔ | ✔ |
| View private/draft recipes | ✘ | Owner only | Owner only | Per moderation policy |
| View premium content | ✘ | ✘ | ✔ (if approved) | ✔ |
| Manage users / reports / categories / moderation / platform config | ✘ | ✘ | ✘ | ✔ |

Open role questions:
- Is "Premium" a role, an entitlement table, or a future phase? Recommendation: do not add premium roles/columns until requirements are approved; leave a documented extension point.
- How is the first admin bootstrapped? (Seeded via environment-specific migration/CLI, never hardcoded; no self-service admin registration.)
- Can a user be both admin and author? Assume yes.
- Should banned/suspended users be supported? Not specified.

### 4.3 Missing business rules / ambiguities

1. **Recipe lifecycle:** allowed statuses (`DRAFT`, `PUBLISHED`, possibly `HIDDEN`/`REMOVED` by moderation), who can transition, whether drafts are visible only to owner, what happens to favorites when a recipe is unpublished/deleted.
2. **Recipe deletion semantics:** hard delete vs soft delete/archive; effect on favorites/likes/comments/reports.
3. **Validation rules:** title length, description length, ingredient/step count limits, prep/cook/serves ranges (e.g., 0–1440 min, 1–100 servings), image URL constraints, allowed formats/size if uploading.
4. **Search/filter semantics:** AND vs OR across filters; case/diacritic insensitivity; whether "search by ingredient" matches ingredient names only; sort definitions for Newest/Popular/Quickest; default sort; page size.
5. **Favorites/likes idempotency:** duplicate prevention (DB unique constraint) required; unlike/unsave behavior.
6. **Featured/Popular/home curation:** admin-curated vs computed (e.g., most favorited this week); "Popular right now" source and refresh cadence.
7. **Serving scaling rounding:** how fractional amounts round/display (e.g., 0.5 → ½), whether scaling applies to non-numeric quantities ("to taste"), minimum/maximum servings.
8. **Categories:** static seeded list vs admin-managed; ordering; cannot-delete-if-in-use rule.
9. **Account rules:** email uniqueness (case-insensitive), password policy, lockout/rate limiting, session/token lifetimes, multi-device sessions, account deletion.
10. **Profile fields:** display name, bio?, avatar URL, email visibility.
11. **Reporting/moderation workflow:** report reasons, statuses, resolution actions, audit trail (only if feature approved).
12. **API conventions:** error contract, pagination metadata, API versioning (see §8/§10).

### 4.4 Dependencies between features

- Auth/User foundation is required by Recipe (ownership), Interaction (favorites/likes), Reporting, Notifications, Admin.
- Categories must exist (seeded or admin-managed) before recipe creation and discovery filtering.
- Recipe lifecycle/visibility must exist before public listing; discovery queries filter to published/public recipes.
- Recipe entities (with structured ingredients) must exist before serving scaling; favorites reference recipe IDs.
- Image storage decision must precede recipe image upload/flows.
- Admin UI/design and notification delivery infrastructure are prerequisites for Phase 5 features.
- Email provider configuration is a prerequisite for password reset/email verification/notifications.

---

## 5. Proposed Microservices Architecture

### 5.1 Evaluation of the proposed components

| Proposed component | Verdict | Reasoning |
|---|---|---|
| **API Gateway** | **Keep** (thin) | Single external entry, routing, CORS, edge JWT validation, rate limiting later, request IDs, consistent error shaping. No business logic. |
| **Authentication and User Service** | **Keep** | Owns credentials, tokens, roles, profile. Clear, cohesive boundary. Name: `auth-service` (users + auth). |
| **Recipe Service** | **Keep** | Owns recipes, ingredients, steps, categories, images metadata, recipe lifecycle. Core domain. |
| **Interaction Service** | **Keep** (trim scope) | Owns user↔recipe interactions: favorites, likes (if approved), later comments/ratings. Small but genuinely separate ownership from recipe content. |
| **Notification Service** | **Defer / do not create yet** | No approved channels, templates, or async infrastructure. Do not create an empty service. When approved, add as its own service (or module in Auth/Interaction initially — decide then). |
| **Reporting and Moderation Service** | **Defer; likely a module first** | No design, no moderation workflow defined. For MVP-1, put reports in Interaction Service and moderation actions in Recipe Service/Admin module, or create a dedicated service in Phase 5 once requirements/design exist. Do not create now. |
| **Payment and Subscription Service** | **Do not create** | Explicitly conditional on premium requirements. No design. Defer entirely until approved. |

**Recommended initial service set (core):**

```text
React SPA
   │ REST /api/v1 (HTTPS, JSON)
   ▼
API Gateway (Nginx)
   ├── /api/v1/auth/**, /api/v1/users/**  → Auth/User Service
   ├── /api/v1/recipes/**, /api/v1/categories/**, /api/v1/home/** → Recipe Service
   └── /api/v1/favorites/**, /api/v1/likes/** → Interaction Service
```

That is **3 business services + 1 gateway** — the minimum that preserves the approved microservices architecture without creating speculative services. Reporting, notifications, and payments are added as new services only when their requirements are approved.

Alternatively, if the team wants fewer moving parts at the start, Interaction could be absorbed into Recipe Service; however, keeping it separate cleanly isolates per-user data (favorites/likes) from recipe content and matches the plan's intent. Recommendation: keep 3 business services; it is still small enough to run locally.

### 5.2 Service responsibilities

**API Gateway**
- Route external requests by path prefix to services.
- Terminate/verify access tokens (resource-server JWT validation) and forward authenticated principal claims (or token) to downstream services; reject unauthenticated access to protected routes as defense in depth alongside service-level checks.
- CORS configuration for the frontend origin only.
- Request correlation ID, basic rate limiting (later if not Phase 1), no business rules, no direct DB access.
- Do **not** expose service-internal endpoints (`/internal/**`); block them at the edge.
- Avoid injecting business aggregation logic; frontend can call composed endpoints owned by a service (see below).

**Auth/User Service**
- Registration, login, logout, token issuance/refresh/revocation, password hashing, password policy.
- User records, roles (`ROLE_USER`, `ROLE_ADMIN`), profile (display name, avatar URL), profile edits, change password.
- Password reset / email verification tokens (if approved) and email dispatch (or a later Notification service).
- Admin user management endpoints (if approved).
- JWKS endpoint (public keys) for token validation if RSA signing is chosen.
- No recipe/interaction data.

**Recipe Service**
- Recipe CRUD with ownership checks; lifecycle/status transitions (draft/publish, moderation status if approved).
- Categories (read public; admin management if approved).
- Home page lists (featured/popular) and browse/search/filter/sort/pagination.
- Structured ingredients, ordered steps, cook's tip, image reference/URL or storage reference.
- Enrich recipe cards/details with author display name + avatar by calling Auth/User Service (see §5.4).
- Moderation actions affecting recipe visibility (Phase 5, if approved).
- No user credentials/favorites tables.

**Interaction Service**
- Favorites (add/remove/list own), likes (if approved), comments/ratings (if approved).
- Uniqueness per (user, recipe); ownership enforced from token subject.
- Validate target recipe existence/visibility by calling Recipe Service (never reading Recipe DB directly).
- Reports (if reporting folds here) with statuses for moderation.
- No recipe content stored beyond IDs; no user credentials.

**Future services (only on approval)**
- Notification Service: consumes interaction/moderation/account events (requires broker decision) or is called synchronously; channels/templates TBD.
- Payment/Subscription Service: provider webhooks, subscription state, entitlements; PCI scope minimized.
- Moderation/Reporting Service if split out.

### 5.3 Service-to-service communication

- **Synchronous REST over internal network** for immediate needs (e.g., Recipe Service resolving author names, Interaction validating a recipe, Gateway routing). No message broker in early phases (plan §3.4 forbids Kafka/RabbitMQ without approval).
- Internal API contracts must be documented (OpenAPI per service) and authenticated. Options:
  - Forward the user's JWT and validate it in each service (simple, consistent with stateless auth).
  - For service-to-service calls without a user context, use a separate internal credential/scope (mTLS or signed service token) — needed for background tasks; defer until such tasks exist.
- Define **timeouts** and bounded retries for synchronous calls; avoid retry storms on non-idempotent POSTs.
- **Author data enrichment:** Recipe cards need author display name/avatar. Options:
  1. Recipe Service calls Auth/User Service `GET /internal/users?ids=...` batch endpoint and caches results (recommended; one batch call per page).
  2. Client fetches user details separately (N+1 calls; avoid).
  3. Denormalize author snapshot into Recipe DB (requires event propagation to stay fresh; not preferred without a broker).
  - Recommendation: option 1 with short-lived cache (e.g., 60s) and graceful fallback (hide author name / show "Unknown cook") if Auth/User is unavailable. Document that profile name changes may take up to cache TTL to reflect.
- **Failure behavior:** gateway returns 502/503 with standard error envelope if a service is down; services must fail gracefully (e.g., recipe list still loads without author enrichment rather than failing entire page, if feasible).
- **Distributed transactions:** avoided by design. Favorites/likes are single-service writes. Deleting a recipe can leave orphaned favorites in Interaction Service unless cleaned up; define policy (either Interaction lazily validates/hides missing recipes, or Recipe publishes an event later — for now, validate visibility on favorite list retrieval and accept lazy cleanup; document).
- **Data consistency rules to document:** eventual consistency of author display names, favorite list filtering of removed recipes, category deletion restrictions.

### 5.4 Database ownership

- Each service owns its own PostgreSQL database (or schema) and Flyway migration history. **No service reads or writes another service's tables.**
- Cross-service references (e.g., `recipe_id`, `user_id`) are stored as opaque IDs **without cross-database foreign keys**.
- Recommended for development and early production: one PostgreSQL cluster with a **separate database per service** (`recipehub_auth`, `recipehub_recipe`, `recipehub_interaction`), separate DB roles/credentials per service. Separate physical clusters/instances can come later in deployment phase. This is simpler than schemas in one DB (avoids accidental cross-schema access) while using one container/instance.
- Verify ownership in code review and architecture tests where practical.

---

## 6. Authentication Recommendations

### 6.1 JWT vs. session-based

| Consideration | Session cookie (opaque) | JWT access + refresh |
|---|---|---|
| Cross-service validation | Every service needs shared session store (e.g., Redis) or introspection call to Auth service | Services validate signature locally (no shared store) |
| Revocation | Immediate | Access token valid until expiry unless denylist |
| CSRF | Required (cookie sent automatically) | Not for Authorization header access token |
| XSS sensitivity | HttpOnly cookie reduces token theft | Access token in JS is stealable if held in localStorage; keep in memory |
| Complexity | Shared session storage infrastructure | Key management, refresh rotation, token lifecycle |
| Microservices fit | Weak without shared store (Redis not currently approved) | Strong with short-lived tokens |
| Simplicity for single SPA + gateway | Good | Moderate |

**Recommendation: stateless JWT access token + server-side rotating refresh token.**

Rationale: the approved microservices architecture requires each service to authenticate requests without a shared session store (no Redis approved). Short-lived access JWTs allow local verification via a shared public key; refresh tokens in an HttpOnly cookie with server-side storage in the Auth service give revocable sessions and logout. Avoid localStorage for tokens.

### 6.2 Proposed token design

- **Signing:** RSA key pair (`RS256`) preferred over shared HMAC secret, so verifiers only need the public key (JWKS endpoint `/.well-known/jwks.json` on Auth service, or public key configured in each service for Phase 1). Key rotation support via `kid` header. Store private key outside source (env/secret later); dev key generated/documented via `.env.example` placeholders only.
- **Access token:** JWT, lifetime **15 minutes** (configurable), claims: `sub` (user ID), `roles` (e.g., `ROLE_USER`, `ROLE_ADMIN`), `iss`, `aud`, `iat`, `exp`, `jti`. Stateless validation in Gateway and each service (Spring Security OAuth2 Resource Server / Nimbus JOSE). No PII beyond ID/roles.
- **Refresh token:** opaque random 256-bit value (not JWT), stored **hashed (SHA-256) with expiry, user ID, device/session metadata** in Auth DB. Sent via `HttpOnly; Secure; SameSite=Lax` (or `Strict`) cookie scoped to the auth refresh path. Lifetime **7–14 days** (recommend 7 days for this app, configurable). **Rotation on every refresh**; reuse of a rotated token revokes the token family (reuse detection).
- **Logout:** Auth service deletes/revokes the refresh token (and all tokens for "logout everywhere" if offered); clears cookie. Access token naturally expires within 15 minutes. Optional denylist by `jti` only if immediate access revocation is required (e.g., admin ban); document as a later enhancement to avoid a shared store now.
- **CSRF:** access-token APIs using `Authorization: Bearer` are not CSRF-prone. The refresh endpoint uses a cookie, so it needs CSRF protection: SameSite cookie + custom header requirement and/or CSRF token on the refresh/logout endpoint. Document explicitly.
- **Frontend storage:** access token in memory (React context) or briefly in memory only; refresh happens via cookie on app load; no tokens in localStorage/sessionStorage. Handle concurrent refresh with a single-flight promise.
- **Cross-service validation:** all services act as resource servers validating issuer/audience/expiry/signature and reading roles from the access token. Method/resource-level authorization (`@PreAuthorize` + ownership checks) in each service.
- **Password hashing:** Spring Security `PasswordEncoder`. Recommendation: **BCrypt (strength 12)** for simplicity, or **Argon2id** (via Spring Security Crypto + BouncyCastle) if deemed worth the extra dependency; never custom hashing, never plaintext; password encoder upgrade path supported.
- **Password policy:** length 8–12+ minimum (recommend minimum 12 or 8+ with check), max 72 bytes for BCrypt, no truncation surprises; enforce on backend; no password in logs/responses. Do not impose arbitrary composition rules unless required.
- **Password reset & email verification:** design as optional Phase 2 extension: single-use random tokens, stored hashed with short expiry (e.g., 30–60 min), invalidated on use/password change, generic responses to avoid account enumeration. Requires an **email provider decision** (SMTP/SES/etc.) — not currently specified. Recommendation: defer email verification/reset to a clearly scoped sub-phase after an email provider is approved, but include token tables/design so it is not blocked. If deferred, document the MVP limitation.
- **Google sign-in:** not included without explicit approval; recommended to hide the button in MVP or obtain approval and define Google OAuth client/secret handling.

### 6.3 Authorization model

- Roles as authorities in JWT: `ROLE_USER`, `ROLE_ADMIN` (no `ROLE_PREMIUM` until approved).
- Backend checks on every request; ownership checks load resource and compare owner ID to authenticated subject (never trust owner ID from request body).
- Admin endpoints under `/api/v1/admin/**`, restricted in Gateway and each service.
- Service internal endpoints under `/internal/**`, not routed by Gateway; secured by network/internal auth later.
- Hide UI actions for unauthorized users as UX only, not security.

---

## 7. Database Architecture Recommendations

### 7.1 Ownership

| Database | Owner service | Contents |
|---|---|---|
| `recipehub_auth` | Auth/User Service | users, roles/authorities, refresh tokens, (reset/verification tokens) |
| `recipehub_recipe` | Recipe Service | categories, recipes, recipe_ingredients, recipe_steps, recipe_images (if separate), featured/curation if needed |
| `recipehub_interaction` | Interaction Service | favorites, likes (if approved), comments/ratings (if approved), reports (if approved) |

Future services get their own database. No shared tables. Cross-service IDs are plain columns (e.g., `recipe_id UUID`) indexed, no cross-DB FK.

### 7.2 Proposed entities (conceptual; not migrations)

**Auth service**
- `users`: `id` (UUID PK), `email` (citext or lowercased varchar, unique, not null), `password_hash` (not null), `display_name` (not null), `avatar_url` (nullable), `enabled` (bool default true), `created_at`, `updated_at`, `last_login_at` (nullable).
- `user_roles` (or `role` column): `user_id` FK → users, `role` (varchar, e.g., `ROLE_USER`/`ROLE_ADMIN`), PK (`user_id`,`role`). Prefer join table over a single enum column for extensibility; or a simple `role` column if one role per user is guaranteed. Recommendation: join table.
- `refresh_tokens`: `id` (UUID PK), `user_id` FK, `token_hash` (unique, not null), `family_id` (UUID, for rotation/reuse detection), `expires_at`, `revoked_at` (nullable), `created_at`, `replaced_by_id` (nullable), `user_agent`/`ip_hash` (optional metadata, privacy-aware). FK ON DELETE CASCADE from users.
- `password_reset_tokens` / `email_verification_tokens` (only if approved): `id`, `user_id`, `token_hash` unique, `expires_at`, `used_at`, `created_at`.

**Recipe service**
- `categories`: `id` (UUID PK or short code), `name` (unique, not null), `slug` (unique, not null), `sort_order` (int), `created_at`. Seed the five categories (Breakfast, Lunch, Dinner, Dessert, Vegetarian) in a Flyway seed migration if approved.
- `recipes`: `id` (UUID PK), `author_id` (UUID, not null, indexed; no FK to other DB), `title` (varchar(200), not null), `description` (text, not null), `category_id` (FK → categories, restrict delete), `difficulty` (varchar check in EASY/MEDIUM/HARD, not null if confirmed), `prep_minutes` (int ≥ 0), `cook_minutes` (int ≥ 0), `servings` (int > 0), `cook_tip` (text, nullable, if confirmed), `status` (varchar check DRAFT/PUBLISHED/...), `image_url` or `image_storage_key` (varchar/text, nullable), `created_at`, `updated_at` (timestamptz), `published_at` (nullable), optional `deleted_at` for soft delete if chosen. Ownership authorization by `author_id`.
- `recipe_ingredients`: `id` (UUID PK), `recipe_id` FK ON DELETE CASCADE, `position` (int), `amount` (numeric or varchar — see below), `unit` (varchar nullable), `item`/`name` (varchar not null). Unique (`recipe_id`, `position`). Structured amount/unit is needed for serving scaling.
- `recipe_steps`: `id` (UUID PK), `recipe_id` FK ON DELETE CASCADE, `position` (int), `instruction` (text not null). Unique (`recipe_id`, `position`), check position ≥ 1.
- `recipe_images` (optional; if multiple images/gallery approved): `id`, `recipe_id`, `storage_key`/`url`, `position`, `created_at`. For MVP a single `image_url`/key column on `recipes` is sufficient unless gallery is approved.
- Curated lists (featured/popular): if admin-curated, a small `featured_recipes` table (`recipe_id`, `position`, `starts_at`, `ends_at`) or a flag. If computed, use SQL aggregates over Interaction data — impossible across DBs, so either Recipe maintains counters/cached popularity (requires event/async) or the frontend/backend composes lists via API calls. Recommendation for MVP: curation via admin/seed flag or a deterministic simple rule (e.g., newest published / most favorited fetched via Interaction batch API for the top N). Decide under open questions.

**Interaction service**
- `favorites`: `user_id` (UUID), `recipe_id` (UUID), `created_at`, PK (`user_id`, `recipe_id`) — enforces no duplicates. Index on (`user_id`, `created_at` desc) and (`recipe_id`). No cross-DB FK.
- `likes` (if approved): same shape with PK (`user_id`, `recipe_id`), unique.
- `comments` / `ratings` (if approved): `id`, `user_id`, `recipe_id`, `body`/`rating`, `created_at`, `updated_at`, constraints (rating 1–5), indexes. Decide whether one rating per user per recipe and whether comments are separate.
- `reports` (if approved): `id`, `reporter_id`, `target_type` (RECIPE/COMMENT/USER), `target_id`, `reason`, `details`, `status` (OPEN/REVIEWING/RESOLVED/DISMISSED), `resolved_by`, `resolved_at`, `created_at`. Unique constraint to avoid duplicate open reports by same reporter/target if desired.

### 7.3 Data types / constraints / indexes guidance

- UUID primary keys (Java `UUID`) for externally exposed entities; PostgreSQL `uuid` type.
- Timestamps: `timestamptz`, UTC; `created_at`/`updated_at` maintained in application or DB; no naive timestamps.
- Ingredient amounts: store `amount` as `numeric(10,2)` (nullable for "to taste") + `unit` varchar + `item` varchar. If quantities like "½ cup" or ranges are required, decide structured representation; **plain text amount prevents reliable serving scaling**. Recommendation: structured amount + optional unit + item + optional note.
- Enums: use `varchar` with CHECK constraints (or PostgreSQL enum, but check constraints migrate more easily).
- Status/visibility: enforce with CHECK and application state machine.
- Delete behavior: recipes → ingredients/steps CASCADE; categories → recipes RESTRICT; users → tokens CASCADE; favorites/likes are independent and resolved lazily.
- **Indexes to plan:**
  - `users(email)` unique (lowercased/`citext`).
  - `refresh_tokens(token_hash)` unique, `(user_id)`, `(family_id)`.
  - `recipes(status, published_at desc)` for public listings; `(author_id, updated_at desc)` for dashboard; `(category_id)`.
  - Search: `pg_trgm` extension + GIN index on `recipes.title` (and ingredient item) for `ILIKE`/trigram search, or a `tsvector` generated column with GIN if full-text is preferred. Ingredient search joins `recipe_ingredients`; index `lower(item)` or trigram.
  - `recipes(prep_minutes + cook_minutes)` time filters may need expression index or acceptable scan for small data; evaluate with real query plan.
  - `recipe_ingredients(recipe_id)`, `recipe_steps(recipe_id)` for FK joins.
  - `favorites(user_id, created_at desc)`, PK covers `(user_id, recipe_id)`.
- Migrations never edit applied files; use Flyway versioned migrations per service; tests run migrations against real PostgreSQL.

### 7.4 Flyway strategy

- Each service has `src/main/resources/db/migration/V1__init.sql`, `V2__...`, Flyway Maven/embedded runner, `flyway.validate-on-migrate=true`, `ddl-auto=validate` (never `update`/`create` in production-oriented config).
- Seed data (categories, optional dev data) in versioned migrations (reference data) or dev-only profile scripts; never mix test/real credentials.
- Naming: `V<version>__<description>.sql`; no destructive changes without approval and backup plan; document data migrations.
- The repo-level `database/migrations/` directory becomes unnecessary with per-service migrations (recommend removing or documenting as obsolete in Phase 1; do not modify now).
- **Testing PostgreSQL:** migrations and repositories should be tested against PostgreSQL (not H2). Testcontainers requires Docker, which is scheduled for Phase 8; alternatives: a locally installed PostgreSQL for development/tests in early phases, then Testcontainers once Docker is allowed, or move Docker earlier only if approved. Flag as a Phase 1 decision.

---

## 8. Technology Stack Review

### 8.1 Compatibility

| Technology | Assessment |
|---|---|
| Java 21 LTS + Spring Boot | Compatible. Spring Boot 4.2.1 is approved; Java 21 is supported. Pin exact versions in Maven. |
| Nginx API Gateway | Approved gateway (D1). Nginx Open Source does not provide built-in JWT validation; edge validation approach must be documented and validated before authentication implementation. Spring Cloud Gateway is not used. |
| Spring Security | Supports resource-server JWT validation (`spring-boot-starter-oauth2-resource-server`, Nimbus), BCrypt/Argon2, method security. |
| Spring Data JPA / Hibernate | Compatible; use `ddl-auto=validate`; avoid lazy-loading leaks in DTO mapping. |
| Flyway | Compatible; note Flyway version bundled with Boot supports the PostgreSQL version used. Pin PostgreSQL version consistently. |
| Bean Validation | Standard starter; validate request DTOs; map violations to the error contract. |
| Actuator | Health/info endpoints; expose only allowed endpoints; gateway and services. |
| OpenAPI/Swagger UI | `springdoc-openapi-starter-webmvc-ui` (and webflux variant compatibility for gateway if documented); pin version compatible with Boot. |
| React + TypeScript + Vite | Compatible. Use current stable React (18/19) with TypeScript strict mode. The design export references React 18.3.1 only as an artifact. |
| React Router | v6/v7 — pin one; data routers optional. |
| Tailwind CSS | Pin v3 or v4 and configure design tokens (colors, fonts, radii) in Tailwind theme; v4 config differs from v3 — decide once at Phase 1. |
| React Hook Form + Zod | Compatible; use `@hookform/resolvers`; share validation schemas where practical. |
| Axios or Fetch | Pick one; recommend a thin typed fetch/axios client with interceptors for auth refresh and error normalization. Do not mix both. |
| Testing | Backend: JUnit 5, Spring Boot Test, Mockito, Spring Security Test, Testcontainers (when Docker allowed) or local PostgreSQL. Frontend: Vitest + React Testing Library + user-event; optionally MSW for API mocking, Playwright for E2E later. |
| PostgreSQL | Only approved DB; select a pinned major version (e.g., 16/17) and keep dev/test aligned. |

### 8.2 Libraries to consider (require approval where not already listed)

- `spring-boot-starter-oauth2-resource-server` (JWT validation) — effectively part of Spring Security; low risk.
- `springdoc-openapi` — needed to satisfy OpenAPI/Swagger requirement.
- Nginx — approved API Gateway/reverse proxy (D1); no Spring Cloud Gateway dependency.
- `spring-boot-starter-validation` — Bean Validation.
- `flyway-core` + `flyway-database-postgresql` — Flyway for PostgreSQL.
- `bucket4j` or gateway rate limiter — only when rate limiting is implemented (later); not now.
- Frontend: `react-hook-form`, `zod`, `@hookform/resolvers`, `axios` (or none if using fetch), `tailwindcss`, `postcss`, `autoprefixer` (v3) / `@tailwindcss/vite` (v4), `vitest`, `@testing-library/react`, `@testing-library/jest-dom`, `@testing-library/user-event`.
- No Redux, no UI kit (MUI/Chakra), no icon library needed, no CSS-in-JS library, no state library beyond React Context + hooks (add TanStack Query only if server-state complexity warrants it — not in approved stack; ask first).
- No message broker, no Redis, no external auth SDK, no ORM other than JPA, no Lombok requirement (avoid unless team standard).

### 8.3 Version and dependency risks

- Spring Boot / Springdoc version alignment is a common breakage point; pin and verify at Phase 1, not by guessing.
- Tailwind v3 vs v4 API/config differences; design tokens must be defined once.
- Flyway + PostgreSQL major version support matrix.
- BCrypt 72-byte limit; Argon2 needs BouncyCastle.
- Vite/React/TypeScript plugin version alignment; Node version pin (e.g., current LTS) in Phase 1.
- Embedded 6.4 MB design export is not a runtime dependency; do not import it.
- Google Fonts external network dependency at runtime; consider self-hosting fonts (OFL permits) to avoid third-party runtime calls, but self-hosted font files would need to be extracted from the export or obtained from Google Fonts — confirm approval.

---

## 9. Identified Risks

| # | Risk | Likelihood/Impact | Mitigation |
|---|---|---|---|
| 1 | Scope creep from 7 proposed services and optional features (payments, notifications, moderation) before requirements exist | High / High | Approve core 3-service + gateway scope; gate optional phases explicitly |
| 2 | Google sign-in shown in design but prohibited by plan | Certain / Medium | Decide now: hide Google button in MVP or approve OAuth integration with secrets/config |
| 3 | Microservice operational overhead for a small team (3+ JVMs, gateway, multiple DBs) | Medium / Medium | Keep service count minimal; share common parent POM/conventions; defer Docker to approved phase |
| 4 | Token security mistakes (localStorage JWT, missing refresh rotation, weak key management, CSRF on refresh cookie) | Medium / High | Follow §6 recommendation; security tests; code review checklist |
| 5 | Cross-service data coupling / N+1 calls for author data | Medium / Medium | Batch internal API + cache; document eventual consistency; no shared DB |
| 6 | Orphaned favorites/likes when recipes deleted without events | Medium / Low | Lazy validation/filtering in Interaction; document; revisit with events |
| 7 | Search/filter performance with ingredient matching | Medium / Medium | Proper indexes (trigram/full-text), pagination enforced at backend, query-plan review |
| 8 | Missing design states (loading/empty/error) and screens (profile, admin, reset password) | High / Medium | Define pattern library for states; request designs or approve design-system-based derivation |
| 9 | Serving scaling impossible with free-text ingredients | Medium / Medium | Structured ingredient model (amount/unit/name) and rounding rules approved before Phase 3 |
| 10 | Image upload storage decision delayed blocks recipe images | Medium / Medium | Decide URL-only vs upload in Phase 0/1; isolate storage behind abstraction |
| 11 | No real food photographs provided; CSS abstractions are placeholders | High / Low | Confirm placeholder-illustration vs real-photo approach and asset sourcing |
| 12 | Repository already under Git; `.gitignore` and baseline commit needed | Low / Low | Complete `.gitignore` and make baseline commits in Foundation |
| 13 | Docker deferred to Phase 8 while tests need PostgreSQL/Testcontainers | Medium / Medium | Use local PostgreSQL in early phases or approve a minimal dev DB container earlier |
| 14 | Email-dependent features (reset/verification/notifications) have no provider or templates | High / Medium | Defer until provider/requirements approved; document MVP limitation |
| 15 | Plan vs. design mismatches (difficulty, tip, drafts, profile image, share, contact footer) | High / Medium | Resolve via open questions before Phase 2/3 |
| 16 | Password reset/user enumeration security | Medium / Medium | Generic responses, hashed single-use tokens, rate limiting |
| 17 | Secrets / JWT keys accidentally committed | Medium / High | `.env.example` placeholders only, `.gitignore`, env injection, review |
| 18 | Java/Spring/React versions chosen blindly | Medium / Medium | Verify compatibility matrix at Phase 1 and pin |
| 19 | Admin has no design or workflow; building it ad hoc violates design rules | High / Medium | Require admin designs/requirements before Phase 5 |
| 20 | `plan.md` Phase 0 asks for multiple documents; this review consolidates them | Low / Low | Approve this report as the Phase 0 record; split into docs later if desired |

---

## 10. Missing Requirements and Open Questions

### 10.1 Essential decisions (needed before relevant implementation)

| # | Decision required | Options | Recommendation | Why it matters |
|---|---|---|---|---|
| E1 | **Google sign-in** shown on Login/Register | (a) Remove/hide for MVP, (b) Approve Google OAuth implementation | **(a) Hide for MVP**; reconsider later | Plan §6.1 forbids external auth without approval; (b) adds OAuth client secrets, account linking, and testing scope |
| E2 | **Authentication mechanism** | (a) JWT access + rotating refresh cookie, (b) opaque session cookie, (c) JWT in localStorage | **(a)** | Fits stateless microservice verification without shared store; secure storage and revocation |
| E3 | **Core service boundaries** | (a) 3 services + gateway (Auth/User, Recipe, Interaction), (b) fewer, (c) more/split moderation | **(a)**; defer Notifications/Payments/Reporting service | Avoids speculative services while preserving plan's microservice requirement |
| E4 | **MVP feature scope** | Which of favorites, likes, comments, ratings, reports, moderation, notifications, premium are in MVP? | **MVP: auth + profile, recipe CRUD/draft-publish, discovery, favorites. Defer likes/comments/ratings/reports/notifications/premium** unless explicitly approved | Design only covers favorites; other features lack design and rules |
| E5 | **Recipe image handling** | (a) Image URL only, (b) file upload to local/server storage, (c) object storage/CDN (later), (d) both URL + upload | **(a) URL only for Phase 3** unless upload is required; keep storage abstraction for later upload | Design shows both; upload adds storage, validation, security, deployment work |
| E6 | **Difficulty field** | Include `EASY/MEDIUM/HARD` or drop | **Include** | Present in design on form, filters, detail stats |
| E7 | **Cook's tip field** | Include or remove | **Include** (nullable) | Present on recipe detail |
| E8 | **Draft/publish lifecycle** | (a) DRAFT + PUBLISHED only, (b) add ARCHIVED/HIDDEN, (c) no drafts | **(a) two statuses in MVP**, owner-only drafts; add moderation status when moderation approved | Design has Save as draft, Draft/Published badges |
| E9 | **Recipe visibility** | Public / private flag, or status only | **Status only** (DRAFT hidden, PUBLISHED public) unless private published recipes are required | Avoids extra product complexity; plan says "where required" |
| E10 | **Structured ingredients & servings scaling** | (a) structured amount + unit + item, (b) free-text lines | **(a)** with amount nullable for "to taste"; define rounding rules (e.g., 2 decimals / common fractions) | Required for design's servings stepper; Add Recipe form already separates amount |
| E11 | **Categories model** | (a) Fixed seeded list of 5, (b) admin-managed from start | **(a) seeded in MVP**, admin management when Admin phase approved; clarify whether "Quick & easy" is a category (recommend it is not — remove chip link or treat as a shortcut) | Affects schema, admin scope, navigation |
| E12 | **Discovery filter semantics** | Confirm: category multi-select, difficulty multi-select, cooking-time buckets, search by title/ingredient, sort options, page size | **Adopt design's set**: category, difficulty, cooking time buckets; search title+ingredient; sorts Newest/Popular/Quickest; page size 9; AND across groups, OR within group; ingredient filter via search or separate? | Prevents mismatch between Browse UI and API/query |
| E13 | **Home "Featured"/"Popular" source** | (a) seeded/curated, (b) computed by favorites, (c) admin-managed | **(a) curated/seed data in MVP**, document; later admin curation | Cross-service favorite counts are not directly queryable from Recipe DB |
| E14 | **API Gateway technology + stack approval** | Nginx vs Spring Cloud Gateway | **Nginx (approved D1)**; Spring Cloud Gateway excluded | Approved by project owner |
| E15 | **Database topology** | (a) one PostgreSQL cluster with DB-per-service, (b) schema-per-service, (c) separate clusters | **(a)** for dev/initial; separate clusters later if needed | Enforces ownership with least operational overhead |
| E16 | **Email-dependent features** | Include password reset/email verification now? Which email provider? | **Defer** until provider approved; design token tables now, implement in a later sub-phase | Needs external email service/secrets and template decisions |
| E17 | **Admin bootstrap & admin scope** | Who becomes admin, how; what admin UI/workflow | Seed/config-based bootstrap; require admin requirements + designs before Phase 5 | Plan demands server-side admin auth; design has no admin pages |
| E18 | **Git initialization** | Initialize repo and first commit in Phase 1? | **Yes — already initialized** | Git repository exists; complete `.gitignore` and baseline commit |
| E19 | **Testing database in early phases** | (a) local PostgreSQL, (b) Testcontainers (needs Docker now), (c) H2 (rejected) | **(a) local PostgreSQL** until Docker is approved, then Testcontainers | Docker is Phase 8; H2 is not approved/compatible with PostgreSQL specifics |
| E20 | **API conventions** | Base path/versioning (`/api/v1`), error format (custom envelope vs RFC 7807), pagination shape | **`/api/v1`**, consistent error envelope with status/code/message/field errors/request ID (as plan §10.2), pagination metadata (`page`, `size`, `totalElements`, `totalPages`) | Contracts must be stable before frontend/backend work |
| E21 | **Token lifetime policy** | Access 15m; refresh 7 vs 14/30 days; multi-device sessions | **Access 15m, refresh 7 days, rotation, multiple devices allowed, logout current/all** | Security/UX tradeoff; affects schema and tests |
| E22 | **Profile fields & avatar** | Name, avatar URL only (design), or also bio/etc. | **Name + email + avatar URL**; profile edit screen to be designed from existing system | Registration design includes avatar URL; profile tab undesigned |
| E23 | **Design sourcing for missing screens** | Provide designs, or approve deriving from the design system | **Provide/approve designs for state screens, Profile, Saved, Forgot/Reset password, Admin** (or explicitly approve derivation) | Design rules forbid inventing visuals |
| E24 | **Fonts hosting** | Google Fonts CDN vs self-hosted woff2 | **Self-host** (OFL) or CDN if approved; decide in Phase 1 | External runtime dependency / privacy / offline dev |
| E25 | **Footer content** | Keep placeholder email/phone/address/social links or replace | Provide real values or mark as non-functional placeholders | Avoid publishing fake contact details |

### 10.2 Optional improvements / later decisions (not blocking MVP)

| # | Decision | Options | Recommendation | Why |
|---|---|---|---|---|
| O1 | Likes | Include/exclude | Exclude unless approved; needs design (button/state) and rules | Not in design; plan lists as "may" |
| O2 | Comments and ratings | Include/exclude; moderation rules | Defer | No design or business rules; moderation burden |
| O3 | Reporting/moderation | Separate service vs module; workflow | Defer to Phase 5; likely module first | No design/requirements |
| O4 | Notifications | Channels, sync vs async, broker | Defer; broker requires explicit approval | Plan forbids brokers without documented need |
| O5 | Premium/payments | Plans, provider, webhooks | Defer entirely | Conditional requirement |
| O6 | Account deletion/export | Include later | Plan in later phase | Privacy/compliance needs defined behavior |
| O7 | Server-state library | Hooks/fetch vs TanStack Query | Start without extra library; revisit if needed | Plan discourages unnecessary libraries |
| O8 | Self-hosted vs local/object image storage | Later option | Design abstraction now; choose object storage at deployment phase | Deployment phase decision |
| O9 | Rate limiting, lockout thresholds | Specific values | Basic login throttling in Phase 2; broader rate limiting later | Security hardening |
| O10 | Accessibility target | WCAG 2.1 AA | Target AA | Design already has focus/reduced-motion support |
| O11 | Localization | English only now | English-only MVP; design copy is English (Bangladeshi dish names are content, not UI language) | Avoid i18n scope creep |
| O12 | E2E testing framework | Playwright vs Cypress | Playwright when frontend workflows are stable | Approved only when introduced |
| O13 | `database/migrations/` folder | Remove or repurpose | Deprecate once per-service Flyway migrations are approved | Avoid duplicate/confusing locations |
| O14 | Self-hosted API docs visibility | Public Swagger UI vs dev-only | Dev/staging only for full docs; production decision later | Security surface |

---

## 11. Recommended Implementation Roadmap

Phases follow `plan.md` §14 with architecture decisions made concrete. Every phase ends with a review and explicit approval before the next starts. Docker/CI/CD stay in later phases.

### Phase 0 — Requirements and Architecture (this document)
- **Objective:** Finalize scope, architecture, auth, data ownership, roadmap.
- **Deliverable:** `docs/phase-0-review.md` + your decisions on §10 questions.
- **Acceptance:** All essential decisions (E1–E25) resolved or explicitly deferred; approval to start Phase 1.

### Phase 1 — Project Foundation
- **Objective:** Establish a working, testable multi-module baseline.
- **Scope:** Repository structure under a Maven multi-module backend and `frontend/` app; common parent POM; gateway/auth/recipe/interaction skeleton services; Vite React TS app with Tailwind + router + design tokens + base layout; dev PostgreSQL databases (local); environment configuration pattern; OpenAPI skeleton; error envelope convention; test scaffolding.
- **Tasks:**
  1. Git is already initialized; complete `.gitignore` (Java/Maven/Node/IDE/env), README; baseline commit after approval.
  2. Backend multi-module Maven build (`backend/pom.xml`, modules `auth-service`, `recipe-service`, `interaction-service`; Nginx gateway under `infrastructure/nginx/`; avoid shared module over-sharing).
  3. Pin Java/Spring Boot 4.2.1/Nginx/springdoc/Flyway/PostgreSQL versions and verify build.
  4. Per-service Spring Boot apps: minimal Boot entrypoints, Actuator health/info, common error handler, request ID filter, validation starter, JPA + Flyway configured, `ddl-auto=validate`.
  5. Gateway: routes for planned prefixes, CORS for Vite dev origin, global error handling; no business logic.
  6. PostgreSQL local setup instructions; one database per service + app roles; baseline Flyway migration (empty or minimal schema marker per service).
  7. Frontend: Vite + React + TS strict + React Router + Tailwind configured with design tokens (colors, fonts, radii, max-width, spacing conventions); base providers (error boundary, API client); a design-token test page (not production UI) or minimal shell to validate tokens.
  8. Linting/formatting (backend: Checkstyle/Spotless optional — decide; frontend: ESLint + Prettier).
  9. Env pattern: `.env.example` placeholders only; `.gitignore` excludes `.env*` except example.
  10. Testing setup: backend JUnit 5 + Spring Boot Test + Mockito + Security Test; frontend Vitest + RTL + jsdom.
  11. `docs/` setup notes and README.
- **Dependencies:** Phase 0 approval; stack decisions (E2, E3, E14, E15, E18, E19, E20, E24).
- **Deliverables:** Buildable backend + frontend, health endpoints, verified DB connectivity, baseline tests, setup/run documentation.
- **Tests:** `mvn verify` (or `mvn test`) passes; frontend `npm test` + `npm run build` passes; gateway route smoke test; each service health endpoint returns UP; Flyway baseline applies on fresh local PostgreSQL; error envelope unit test.
- **Acceptance:** Clean checkout can build/test both apps with documented steps; no secrets committed; services start locally; frontend dev server renders token-check shell; all versions pinned; no business features implemented.

### Phase 2 — Authentication and User Management
- **Objective:** Secure identity foundation end-to-end.
- **Scope:** Auth/User Service implementation; gateway + resource-server JWT validation; React login/register/profile screens per design (Google hidden per decision); auth state; protected routes; admin bootstrap.
- **Tasks:**
  1. Schema/migrations: users, user_roles, refresh_tokens (+ optional reset/verification tables).
  2. Registration (validation, email uniqueness case-insensitive, BCrypt/Argon2id), login, refresh rotation, logout, logout-all.
  3. JWT issuance (RS256, claims, JWKS/public key), Spring Security resource-server config in gateway and services, authorities mapping, `/internal/users` batch endpoint (for later author enrichment) secured.
  4. Profile GET/update (name, avatar URL), change password (if in scope).
  5. Role-based authorization; admin bootstrap mechanism (documented, no hardcoded credentials); admin-only test endpoint.
  6. Frontend: API client with in-memory access token + refresh flow + error normalization; login/register pages faithfully implementing design; auth context; protected route guard; logout; profile display in header; loading/error states for forms.
  7. OpenAPI docs for auth/user endpoints.
  8. Seed/dev data strategy (synthetic only) for admin/user if needed.
- **Dependencies:** Phase 1; E1, E2, E16, E21, E22, E23 (state handling may need approved design for errors).
- **Deliverables:** Working auth service, documented APIs, login/register/profile integration, security tests.
- **Tests:** Unit (password encoding, validation), slice/controller tests (401/403/400), integration with PostgreSQL, refresh rotation/reuse detection, logout revocation, JWT validation failures (expired/tampered/wrong issuer), ownership of profile, CSRF behavior on refresh, frontend form validation and auth flow tests (mocked API) + route guard tests.
- **Acceptance:** Register → login → access protected endpoint → refresh → logout works; protected endpoints reject missing/invalid/expired tokens; roles enforced server-side; no tokens in localStorage; no secrets committed; design pages match reference; tests pass.

### Phase 3 — Core Recipe Management
- **Objective:** Users can create, edit, delete, draft/publish, and view their own recipes.
- **Scope:** Recipe Service schema/CRUD; categories seed; ownership/status; image URL (per E5); Recipe detail (including stats, ingredients, steps, tip, scaling) and Add/Edit Recipe + My Kitchen pages integrated for real data.
- **Tasks:**
  1. Migrations: categories (+ seed), recipes, recipe_ingredients, recipe_steps; constraints/indexes.
  2. CRUD APIs with DTOs, Bean Validation, ownership checks, state transitions (DRAFT↔PUBLISHED), pagination for "my recipes"; author enrichment via Auth batch API; category endpoint.
  3. Public detail endpoint restricted to PUBLISHED (owner may view own draft via authorized endpoint/flag).
  4. Frontend: Add Recipe form (RHF + Zod), dynamic ingredients/steps, save draft/publish, edit mode prefill, delete confirmation (approved pattern), Dashboard "My recipes" table with real data/statuses/actions, Recipe Detail page with real data, ingredient scaling UI (per rules), share action decision, error/loading/empty states.
  5. OpenAPI docs.
- **Dependencies:** Phase 2 (auth/ownership, user batch API); E5–E11, E22; design-state approval for confirmations/errors.
- **Deliverables:** Working recipe management, migrations, API docs, frontend pages integrated.
- **Tests:** Backend unit/validation/ownership (403/404 cases), repository/migration tests, controller/API tests, state-transition tests, author enrichment fallback; frontend form validation, dynamic rows, API integration mocks, route tests; manual responsive check against design.
- **Acceptance:** Authenticated user can create draft, publish, edit, delete own recipe; cannot modify others' recipes; unpublished recipes hidden from public endpoints; ingredient scaling works per approved rules; pages match design reference; tests pass.

### Phase 4 — Recipe Discovery and Interactions
- **Objective:** Browse/search/filter and save recipes.
- **Scope:** Recipe Service browse/search/filter/sort/pagination + home lists (featured/popular per E13); Interaction Service favorites (and likes only if approved); frontend Home, Browse, Saved recipes, detail Save integration.
- **Tasks:**
  1. Discovery queries with PostgreSQL indexes (trigram/full-text as decided); filter/sort/pagination API; validation of filter params; total counts.
  2. Seed/curated featured/popular data or endpoints; add seed recipes for dev (synthetic data).
  3. Interaction schema: favorites (PK user+recipe); add/remove/list own favorites; validate recipe existence/visibility via Recipe Service; idempotent behavior.
  4. Frontend: Home page wired to API (featured, popular, category chips); Browse page with URL-synced filters/sort/search/pagination; empty/loading/error states; dashboard "Saved recipes"/recently saved; Save button state on detail; (likes only if approved).
  5. OpenAPI docs.
- **Dependencies:** Phases 2–3; E12, E13, O1; designs for empty/loading/error states.
- **Deliverables:** Discovery + favorites working end-to-end; seeded dev data; docs.
- **Tests:** Query/filter/sort/pagination correctness tests with multiple recipes, ingredient search, case-insensitivity; favorite uniqueness/idempotency/ownership tests; visibility filtering; cross-service failure handling tests; frontend filter/search/pagination/favorites tests; performance sanity check on seed data.
- **Acceptance:** Public can browse/search/filter published recipes without loading all data; authenticated user can favorite/unfavorite and see saved list; duplicate favorites prevented at DB and API; deleted/unpublished recipes handled gracefully; home lists load; tests pass.

### Phase 5 — Additional Platform Features (only approved items)
- **Objective:** Implement only explicitly approved optional features, one at a time, each with finalized requirements/design.
- **Candidate scope (gated):** reporting/moderation (requirements + admin design first), likes/comments/ratings (design + rules first), notifications (channel/provider/broker approval), premium/subscription (business rules/provider approval), admin dashboards.
- **Dependencies:** Feature-specific approvals and designs; may require new service; broker only with approval.
- **Deliverables/tests/acceptance:** Defined per approved feature before starting. **Not authorized yet.**

### Phase 6 — Frontend Completion and Integration
- **Objective:** Complete all approved pages, missing states, responsive polish, and design fidelity.
- **Scope:** Any remaining approved screens (Saved full view, Profile/Edit profile, Forgot/Reset if approved, confirmation dialogs, 404/403/500, empty/loading/error patterns); responsive QA; accessibility (keyboard/focus, labels, contrast); visual consistency against the design.
- **Tasks:** Implement/derive screens only from approved designs or approved design-system patterns; standardize loading skeletons, empty states, error banners/toasts; cross-browser/responsive checks (desktop/tablet/mobile, 320px+); accessibility sweep; frontend component/story documentation.
- **Dependencies:** Phases 2–5 approved scope; E23.
- **Deliverables:** Complete integrated frontend, responsive UI, frontend tests.
- **Tests:** Component/form/routing tests; workflow tests for key journeys; manual design comparison checklist at common breakpoints; accessibility checks (keyboard navigation, labels, reduced motion).
- **Acceptance:** Every approved page implemented and matches design; all states present; responsive; no console errors; tests pass; no unapproved visual changes.

### Phase 7 — System Testing and Stabilization
- **Objective:** Verify integrated quality and fix defects.
- **Scope:** Full backend/frontend test runs, cross-service integration/security/workflow tests, performance/log review, documentation update.
- **Tasks:** End-to-end workflow verification (register → recipe → publish → discover → favorite → dashboard); security review (authz matrix, token handling, input validation, CORS, CSRF, error leakage); DB migration from scratch; query performance review; log review (no secrets/PII); fix defects.
- **Dependencies:** Phase 6; all approved feature phases.
- **Deliverables:** Stable application, test reports, defect fixes, updated documentation, readiness assessment.
- **Tests:** Complete unit/API/integration/security suites; E2E workflow tests (tool approved when introduced); migration/reset test; manual exploratory pass.
- **Acceptance:** All critical/high defects resolved or documented; tests pass; security checklist complete; documentation current; readiness sign-off.

### Phase 8 — Docker and CI/CD (requires explicit approval)
- **Objective:** Containerize and automate build/test.
- **Scope:** Dockerfiles for frontend and each service; Docker Compose for local stack + PostgreSQL; GitHub Actions pipeline (checkout, install, lint/quality, frontend build, backend build, tests, Docker image build, security/dependency scans); no deployment.
- **Dependencies:** Phase 7 approval; Docker/CI approval.
- **Deliverables:** Dockerfiles, Compose configuration, CI workflow, infrastructure docs.
- **Tests:** `docker compose up` smoke test; container health checks; CI pipeline green on PR; migration in container.
- **Acceptance:** Reproducible local stack via Compose; CI enforces build + tests; no secrets in images/config.

### Phase 9 — Deployment Preparation and Deployment (separate approval)
- **Objective:** Prepare and (only after explicit approval) deploy.
- **Scope:** Target infrastructure, production config, secret management, monitoring/logging, backup/recovery, security review, deployment runbook.
- **Deliverables:** Deployment plan/configuration and only then deployment.
- **Acceptance:** Separate sign-off; no paid infrastructure/deployment without explicit approval.

---

## 12. Final Recommendations

1. **Approve a lean architecture:** API Gateway (Nginx) + Auth/User Service + Recipe Service + Interaction Service. Do **not** create Notification, Payment, or dedicated Reporting/Moderation services until requirements and designs exist.
2. **Approve JWT access tokens (RS256, 15 min) + rotating refresh tokens in HttpOnly cookies (7 days),** with server-side refresh storage, reuse detection, BCrypt/Argon2id hashing, and role/ownership checks in every service. Keep tokens out of localStorage. Defer Google sign-in and email-dependent flows.
3. **Adopt a DB-per-service on one PostgreSQL cluster for now**, with Flyway migrations owned per service, no cross-service DB access, and opaque IDs. Use local PostgreSQL for early-phase tests until Docker is approved.
4. **Resolve the design/plan conflicts before UI work:** remove or approve Google buttons; confirm difficulty, cook's tip, drafts, image URL-only for MVP, structured ingredients with scaling, fixed categories, and the "Quick & easy" chip.
5. **Treat missing screens/states explicitly:** provide or approve designs for loading/empty/error states, Profile/Saved views, password flows, admin screens, and confirmation dialogs rather than inventing them.
6. **Start with Phase 1 only after you answer the essential questions (E1–E25).** Recommended immediate answers are summarized in §10.1; any unanswered essential items should be marked "deferred" with a documented MVP limitation.
7. **Do not proceed to Phase 1 automatically.** This review stops at the Phase 0 approval gate.

**Next step:** Review this report, resolve the essential decisions in §10.1, and explicitly approve Phase 1 (or request revisions to this Phase 0 report).
