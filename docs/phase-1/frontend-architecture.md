# RecipeHub — Phase 1: Frontend Technical Design

> **Historical snapshot:** This Phase 1 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Status:** Phase 1 design deliverable — awaiting approval
**Date:** 2026-12-26
**Scope:** Architecture/design only. No React project, components, dependencies, or code were created.

Related: `api-contracts.md`, `authentication-design.md`, `system-architecture.md`, `technical-decisions.md`.

---

## 1. Confirmed Frontend Stack

- React + TypeScript (strict mode), built with Vite.
- React Router for client-side routing.
- Tailwind CSS configured with the design tokens (colors, typography, radii, spacing).
- React Hook Form + Zod for forms and client validation.
- Axios (selected over native Fetch; it is an approved option in `plan.md`) for the central API client.
- Tests: Vitest + React Testing Library + `@testing-library/user-event` + jsdom.
- Design source of truth: `design/RecipeHub redesign.html` (decoded as 9 design documents: 7 page routes + `SiteHeader` + `SiteFooter` previews).

No Redux, UI component kit, CSS-in-JS library, icon library, or server-state library is introduced in MVP. State = React Context + hooks.

---

## 2. Source Analysis Summary

The design export contains:

| # | Design title | Role |
|---|---|---|
| 0 | RecipeHub home | `/` |
| 1 | RecipeHub browse recipes | `/recipes` |
| 2 | RecipeHub recipe details | `/recipes/:id` |
| 3 | RecipeHub login | `/login` |
| 4 | RecipeHub register | `/register` |
| 5 | RecipeHub my kitchen | `/dashboard` |
| 6 | RecipeHub add a recipe | `/recipes/new` (and used as the base for edit) |
| 7 | RecipeHub header | Shared `SiteHeader` preview |
| 8 | RecipeHub footer | Shared `SiteFooter` preview |

The header has `user: boolean` and `active: 'home' | 'recipes' | 'kitchen' | 'none'` props; footer is static. The design uses abstract CSS illustrations as image placeholders, inline SVG icons, and embedded Fraunces/Inter fonts (Google Fonts, OFL).

**Approved deviation:** The Login and Register designs show "Or continue with / Continue with Google". Confirmed decisions exclude Google login, so the React implementation **omits the Google button and its divider**.

---

## 3. Design Tokens

These tokens are implemented once in Tailwind/CSS variables (not hardcoded in components):

**Colors**

| Token | Value | Usage |
|---|---|---|
| `ink` | `#1B1A17` | Primary text, dark buttons |
| `muted` | `#6B6760` | Secondary text/meta |
| `line` | `#E7E3DB` | Borders |
| `page` | `#FBFAF7` | Page background |
| `accent` | `#C73E1D` | Primary accent, links, focus |
| `accent-hover` | `#A93216` | Accent hover |
| `surface` | `#FFFFFF` | Cards/inputs |
| `input-border` | `#D9D4C9` | Input border |
| `accent-tint` | `#FBEAE5` | Tips/callouts, category badge |
| `accent-tint-text` | `#A93216` | Text on accent tint |
| `published-bg` / `published-text` | `#E9EEE2` / `#3F5A2A` | Published badge |
| `draft-bg` / `draft-text` | `#F4ECCB` / `#6B5200` | Draft badge |
| Illustration palette | `#F2E8D8`, `#E9EEE2`, `#F6E1D6`, `#F4ECCB`, `#EFE4EA`, `#E6EAEE`, food fills `#D9A441`, `#E0A33A`, `#E8D9BD`, `#D8B947`, `#8A3B1F`, `#E9B93A`, `#EADFC9`, `#7C9A5B`, `#B5532B`, `#C9A55B` | Placeholder illustration component only |

**Typography**

- Headings: **Fraunces** (serif), weights 500/600, tracking `-0.02em` to `-0.035em`, display sizes `clamp(40px, …, 92px)`.
- Body/UI: **Inter**, weights 400/500/600.
- Uppercase eyebrow labels: 13px, letter-spacing `0.1–0.14em`.

**Layout/radii/motion**

- Max content width 1280px; horizontal padding `clamp(20px, 4vw, 48px)`.
- Header min-height 76px; section vertical padding 96–112px; card grid gaps 28px/40–44px.
- Pills/buttons `999px`; inputs `14px`; cards/images `20–24px`; hero/CTA panels `28–32px`; avatars `50%`.
- Buttons/inputs min-height 44–56px; focus-visible outline `2px solid #C73E1D` offset 3px.
- Transitions 0.2–0.25s; honor `prefers-reduced-motion`.
- Minimal elevation: borders and surface shifts, not shadows.

**Fonts (open decision):** proposed self-hosting of Fraunces/Inter woff2 (OFL) to avoid runtime third-party calls; requires approval. Until decided, implementation must not silently depend on a CDN.

---

## 4. Route Definitions

### 4.1 Design routes (7) and mapping

| Route | Page component | Design document | Access | Notes |
|---|---|---|---|---|
| `/` | `HomePage` | RecipeHub home | Public | Hero/search, category chips, featured, popular, how-it-works, CTA |
| `/recipes` | `BrowsePage` | RecipeHub browse recipes | Public | Filters/sort/search/pagination synced to URL query |
| `/recipes/:id` | `RecipeDetailPage` | RecipeHub recipe details | Public (owner sees own draft) | Save/favorite, share, serving scaling, related recipes |
| `/login` | `LoginPage` | RecipeHub login | Guest-only | No header/footer (auth layout); Google omitted |
| `/register` | `RegisterPage` | RecipeHub register | Guest-only | No header/footer; Google omitted |
| `/dashboard` | `MyKitchenPage` | RecipeHub my kitchen | Protected | Tabs: My recipes (default), Saved recipes, Profile |
| `/recipes/new` | `RecipeFormPage` (create mode) | RecipeHub add a recipe | Protected | Save as draft / Publish recipe |

### 4.2 Derived/supporting routes (use existing design system; screens pending approval)

| Route | Component | Status |
|---|---|---|
| `/recipes/:id/edit` | `RecipeFormPage` (edit mode) | Reuses Add Recipe design; edit-mode prefill is a design assumption |
| `/dashboard/saved` | `SavedRecipesPage` (or Dashboard tab) | Saved full view not designed; pattern must be approved |
| `/dashboard/profile` | `ProfilePage` (or Dashboard tab) | Profile tab not designed; pattern must be approved |
| `/dashboard/profile/edit` | `EditProfilePage` | Not designed; approval needed |
| `*` | `NotFoundPage` | Error/404 state not designed; derive from design system with approval |

Auth routes `/forgot-password`, `/reset-password` are **not** created (deferred; no email provider).

### 4.3 Route guards

- `RequireAuth`: if auth status loading → show full-page loading state; if guest → redirect to `/login?redirect=<path>`; if authenticated → render `<Outlet/>`.
- `GuestOnly`: if authenticated → redirect to `/dashboard`; else render page.
- `/dashboard*` and `/recipes/new`, `/recipes/:id/edit` use `RequireAuth`.
- Unknown route → `NotFoundPage`.

---

## 5. Page Structure

### 5.1 Layout components

| Layout | Used by | Contents |
|---|---|---|
| `MainLayout` | Home, Browse, Detail, Dashboard, Recipe form, NotFound | `<SiteHeader/>` + `<main>` + `<SiteFooter/>` |
| `AuthLayout` | Login, Register | Split-screen two-panel layout; no header/footer; left/right panel order differs per design |
| `PageContainer` | All pages | Max-width 1280px, responsive horizontal padding |

### 5.2 Pages and data needs

| Page | Data/API calls | Local UI state |
|---|---|---|
| `HomePage` | `GET /home` (featured, popular, categories); search navigates to `/recipes?q=...` | Search input |
| `BrowsePage` | `GET /recipes` with URL-synced query params; `GET /categories` (or cached from home) | Filter/sort form bound to URL query; pagination |
| `RecipeDetailPage` | `GET /recipes/{id}`; if authenticated `GET /favorites/status?recipeIds={id}`; related recipes via `GET /recipes?category=...` or included in detail | Selected servings stepper; checked ingredient rows; saved state; share state |
| `LoginPage` | `POST /auth/login` | RHF form state |
| `RegisterPage` | `POST /auth/register` | RHF form state |
| `MyKitchenPage` | `GET /users/me`; `GET /recipes/mine`; `GET /favorites?size=...` for recent saved; counts for tabs if available | Active tab; delete confirmation dialog |
| `RecipeFormPage` | `GET /categories`; create: `POST /recipes`; edit: `GET /recipes/{id}` + `PUT /recipes/{id}` | Dynamic ingredients/steps (`useFieldArray`), submit target status |
| `SavedRecipesPage` | `GET /favorites` paginated | Pagination |
| `ProfilePage` / `EditProfilePage` | `GET/PATCH /users/me` | RHF form state |

> Note: Dashboard tab counts ("My recipes 4", "Saved recipes 3") in the design are illustrative. The API exposes totals via pagination metadata; counts can be derived from `totalElements` of each list call (with size=1) or displayed without hardcoded numbers.

---

## 6. Component Inventory

### 6.1 Layout components (`components/layout/`)

- `SiteHeader` — logo, nav (`Home`, `Recipes`, `My kitchen`), guest actions (`Log in`, `Register`) vs user actions (`New recipe`, avatar). Active-link underline in accent. Responsive wrap behavior matching the design preview. Props derived from auth state + current route.
- `SiteFooter` — brand blurb, Explore links, Contact block, copyright, social links. **Contact values/footer content: placeholder in design — confirm real values or mark non-functional** (open decision).
- `AuthLayout` — split-panel shell for login/register.
- `PageContainer`.

### 6.2 Shared UI components (`components/ui/`)

| Component | Origin in design | Notes |
|---|---|---|
| `Button` | `.bd` dark pill, `.ba` accent pill, `.ob` outline pill, `.ib` icon button, `.nl`/`.tl` text link | Variants + sizes; disabled/loading states; min 44px touch target |
| `Logo` | Header/footer/auth | CSS/SVG accent circle + wordmark |
| `RecipeCard` | Home/Browse/Detail/Dashboard/Saved | Aspect ratio variants (4:3, 5:4, 16:10), category pill, title, meta, optional status badge; uses `RecipeImagePlaceholder` when `imageUrl` is null |
| `RecipeImagePlaceholder` | CSS illustrations | Deterministic palette from recipe ID/seed; alt/aria handling; optional real image when URL exists |
| `CategoryChip` | Home "Browse by" | Pill link to `/recipes?category=slug` |
| `PopularRecipeRow` | Home popular list | Rank, thumbnail, title, meta, arrow |
| `SectionHeading` | Home/Dashboard | Title + optional "View all" link |
| `StatBlock` | Detail | Label + value (Prep/Cook/Serves/Difficulty) |
| `FormField` | Login/Register/Recipe form | Label + input/textarea/select + error message + hint; 52–56px controls |
| `CheckboxFilterRow` | Browse sidebar, recipe ingredients | Accent checkbox; used for filters and ingredient checklist |
| `SegmentedRadio` | Add recipe difficulty | Radio pill group |
| `StatusBadge` | Dashboard table | Published/Draft |
| `Pagination` | Browse | Numbered circular buttons, prev/next; works with API page/size |
| `Tabs` | Dashboard | Accessible tab navigation tied to routes/query |
| `Callout` | Cook's tip / Add recipe Tips | Accent tinted panel, uppercase label |
| `Avatar` | Detail author, dashboard, header | Image or initials fallback |
| `IngredientRow` | Add recipe / Detail | Amount (+ unit, pending UI decision), item; remove control in edit |
| `StepRow` | Add recipe / Detail | Position, instruction/textarea; remove control |
| `EmptyState` | Not designed — derived | Message + primary action |
| `ErrorState` | Not designed — derived | Inline/panel error with retry |
| `LoadingState` / `Skeleton` | Not designed — derived | Card/list/page loading |
| `ConfirmDialog` | Not designed — derived | Delete confirmation, unsaved changes |
| `Toast`/`Alert` | Not designed — derived | Form/API feedback |
| `ErrorBoundary` | Infrastructure | Route/component render errors |

Shared components must not contain feature-specific API calls.

---

## 7. Feature-Based Folder Organization (Target)

```text
frontend/
├── index.html
├── package.json
├── tsconfig.json
├── vite.config.ts
├── eslint.config.js
├── public/
└── src/
    ├── main.tsx
    ├── app/
    │   ├── App.tsx
    │   ├── router.tsx
    │   └── providers.tsx            # AuthProvider, ErrorBoundary
    ├── components/
    │   ├── layout/                  # SiteHeader, SiteFooter, AuthLayout, PageContainer
    │   └── ui/                      # shared design-system components
    ├── features/
    │   ├── auth/
    │   │   ├── api/authApi.ts
    │   │   ├── hooks/useAuth.ts
    │   │   ├── schemas/loginSchema.ts, registerSchema.ts
    │   │   ├── pages/LoginPage.tsx, RegisterPage.tsx
    │   │   └── components/
    │   ├── recipes/
    │   │   ├── api/recipeApi.ts
    │   │   ├── hooks/useRecipes.ts, useRecipe.ts, useCategories.ts
    │   │   ├── schemas/recipeSchema.ts
    │   │   ├── pages/HomePage.tsx, BrowsePage.tsx, RecipeDetailPage.tsx,
    │   │   │        RecipeFormPage.tsx
    │   │   ├── components/RecipeCard.tsx, RecipeFilters.tsx, IngredientList.tsx, ...
    │   │   └── utils/scaling.ts
    │   ├── dashboard/
    │   │   ├── pages/MyKitchenPage.tsx, SavedRecipesPage.tsx
    │   │   └── components/MyRecipesTable.tsx, RecentlySaved.tsx
    │   ├── favorites/
    │   │   ├── api/favoriteApi.ts
    │   │   └── hooks/useFavorites.ts, useFavoriteStatus.ts
    │   └── profile/
    │       ├── api/profileApi.ts
    │       ├── schemas/profileSchema.ts
    │       └── pages/ProfilePage.tsx, EditProfilePage.tsx
    ├── lib/
    │   ├── apiClient.ts             # Axios instance, interceptors, refresh single-flight
    │   ├── apiError.ts              # ApiError normalization
    │   ├── config.ts                # env-derived config (VITE_API_BASE_URL)
    │   └── format.ts                # time, date, quantity/rounding helpers
    ├── types/                       # shared API/domain types (or colocated per feature)
    ├── styles/                      # Tailwind entry + design tokens/fonts
    └── assets/                      # fonts, illustrations, static assets
```

Guidelines:

- Feature folders own their pages, API functions, hooks, schemas, and feature-specific components.
- Shared cross-feature UI/design components live in `components/`.
- API calls live in `*.ts` API modules; components never construct URLs or raw Axios requests.
- Types mirror API contract DTOs; no `any` in public APIs.

---

## 8. API Client Structure

- Single Axios instance created in `lib/apiClient.ts`.
- `baseURL` from `import.meta.env.VITE_API_BASE_URL` (default `/api/v1`); no hardcoded URLs in components.
- `withCredentials: true` only for auth cookie endpoints (implemented via per-request config or separate auth client; normal requests use Bearer only).
- **Request interceptor:** attaches `Authorization: Bearer <accessToken>` from the in-memory token holder if present; adds `X-CSRF-Header: 1` on `/auth/refresh` and `/auth/logout`; adds `X-Request-Id` if generated client-side (optional).
- **Response interceptor:**
  - Success → unwrap `response.data`.
  - Error → normalize into `ApiError { status, code, message, details?, requestId? }` from the error envelope; network failures → `status: 0`, code `NETWORK_ERROR`.
  - On `401` for non-auth endpoints: trigger **single-flight refresh** (`POST /auth/refresh`), retry original request once with new token; if refresh fails, clear auth state, redirect from protected route to `/login`, reject original with normalized error.
  - Never retry `login`, `register`, `refresh`, or `logout` automatically; do not create refresh loops.
- Token holder: module-level in-memory variable + callbacks into AuthContext; **never localStorage/sessionStorage**.
- Auth API functions: `register`, `login`, `refresh`, `logout`, `logoutAll`, `getMe`, `updateMe`, `changePassword`.
- Recipe/favorites/profile API modules use the shared client and typed request/response models.

---

## 9. Authentication State Handling

`AuthProvider` (React Context) exposes:

```ts
type AuthStatus = 'loading' | 'authenticated' | 'guest';
interface AuthContextValue {
  status: AuthStatus;
  user: UserProfile | null;
  login(email, password): Promise<void>;
  register(input): Promise<void>;
  logout(): Promise<void>;
  refresh(): Promise<boolean>;
}
```

- On mount (app start): `status = 'loading'`; attempt one silent `POST /auth/refresh` (cookie); on success store access token in memory + set user; on failure set guest. No error UI for silent failure.
- `login`/`register`: API returns access token + user; store token in memory, set authenticated; navigate to `redirect` target or `/dashboard`.
- `logout`: call `POST /auth/logout` (ignore failure), clear in-memory token/user, set guest, navigate to `/`.
- Header consumes auth state for user/guest nav.
- Protected routes use `RequireAuth`.
- `useAuth` throws if used outside provider.
- No tokens in URL, localStorage, or sessionStorage.

---

## 10. Forms, Validation, Error Handling, Loading

### 10.1 Forms

- React Hook Form with Zod resolver.
- Login: `email`, `password`.
- Register: `displayName`, `email`, `avatarUrl` (optional), `password`, `confirmPassword` (client-only refine equal to password).
- Recipe form: `title`, `description`, `categoryId`, `difficulty`, `prepMinutes`, `cookMinutes`, `servings`, `cookTip` (proposed field to add — see design gap), `imageUrl`, dynamic `ingredients[]`, dynamic `steps[]`; submit buttons `Save as draft` (`status: DRAFT`) and `Publish recipe` (`status: PUBLISHED`).
- Profile: `displayName`, `avatarUrl`. Change password: `currentPassword`, `newPassword`, `confirmPassword`.
- Zod schemas mirror `api-contracts.md` §7 (lengths, ranges, enums, URL validation).
- Backend validation remains authoritative; map `details[].field` to RHF `setError`.

### 10.2 UI states

- **Loading:** button disabled + spinner/label; page skeletons for lists/detail; route-level loading.
- **Submitting:** disable submit, prevent double submit.
- **Error:** inline field errors from validation; form-level error alert for auth/network/server errors; retry action for page load failures; 403/404 handled with dedicated state/redirect.
- **Empty:** empty state for search no-results, no favorites, no recipes, dashboard table.
- **Success:** navigation or toast/confirmation; delete uses confirmation dialog then refreshes list.
- **Unsaved changes:** warn on leaving dirty recipe form (proposed; design gap).

---

## 11. Responsive Behavior

Design references desktop layouts with some `clamp`/`flex-wrap` behavior; exact breakpoints are not specified in the export. Proposed breakpoints (Tailwind defaults: `sm 640`, `md 768`, `lg 1024`, `xl 1280`):

- Content max-width 1280px with fluid padding `clamp(20px, 4vw, 48px)`.
- Header: wrap/gap behavior like design; ensure usable nav at 320px+ (may wrap; a mobile menu is not designed — pending approval).
- Home hero: two columns ≥1024px, single column below.
- Recipe/card grids: 3 columns ≥1024px, 2 columns ≥640px, 1 column mobile.
- Browse: sidebar 220px + results ≥900–1024px; below, filters stack above results (filter drawer not designed; simple stacking proposed pending approval).
- Recipe detail: two-column body (ingredients + method) ≥900px; single column mobile; stats band wraps.
- Dashboard table: horizontal scroll container (`min-width: 760px`) as designed; tabs scroll/wrap.
- Auth split-screen: decorative panel hidden or stacked on small screens (design shows responsive intent; verify visually during implementation).
- All interactive targets ≥44px; focus-visible ring preserved.

---

## 12. Design Gaps / Assumptions to Approve

1. Google login button omitted (confirmed).
2. Missing loading/empty/error/404/403 states — derive from design system (approve pattern).
3. "Saved recipes" and "Profile" tab views and Edit Profile screen are not designed — need designs or approval to derive.
4. Edit recipe reuses Add Recipe layout (approved pattern assumption).
5. Recipe form has no Cook's tip field although detail displays it — proposed: add Cook's tip field (design-system consistent).
6. Ingredient row has no Unit field although serving scaling needs quantity/unit separation — proposed: add Unit field to each ingredient row.
7. Image handling: display `imageUrl` when present; CSS placeholder illustration otherwise. Upload UI ("Drop a recipe photo") is not functional under URL-only proposal; label/field for image URL remains. Upload depends on storage decision.
8. "Quick & easy" chip: proposed shortcut to quick recipes filter, not a category.
9. Share button behavior: proposed Web Share API with clipboard-link fallback (approval).
10. Footer contact details are placeholders.
11. Fonts hosting (self-host vs CDN).
12. Delete confirmation, unsaved-change guard, and toasts are derived patterns pending approval.
13. Recipe detail edit/delete controls for owners are not in the design — proposed: show Edit/Delete for owner (pending approval).
14. Auth "forgot password" is absent/deferred.
