# Recipe Step 5 Plan — Frontend Recipe and Favorites Experience

**Scope:** Replace the recipe feature placeholders with the approved UI, wired to the recipe and interaction APIs, using existing design tokens/components and no new dependencies.

- Add typed recipe/favorites API modules and shared domain types for home, categories, recipe discovery, recipe details, recipe writes, and favorites.
- Implement design-source pages: Home (hero search, category chips with “Quick & easy” shortcut, featured, popular, how it works, CTA), Browse (URL-synced search/filters/sort/pagination), Recipe detail (owner controls, save/share, serving scaling, ingredient checklist, method, cook’s tip, related recipes), and Recipe form (create/edit with strict validation and draft/publish actions).
- Implement dashboard recipe management and saved recipes: My recipes table with status badges, confirm-delete, counts, and derived Saved recipes route; reuse kitchen header/tabs and pagination.
- Add derived states from the existing design system (loading, error, empty, not-found, forbidden, confirm dialog, form alerts) and preserve responsive layout, tokens, typography, focus, and accessible names.
- Add frontend tests for utilities, pages, API interactions, URL synchronization, scaling, favorite toggling, upload-free image behavior, validation/errors, and dashboard flows; update route tests.
- Run `scripts/verify.sh` and commit once on pass.
