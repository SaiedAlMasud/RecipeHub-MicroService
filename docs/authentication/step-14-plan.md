# Authentication Step 14 Plan — Profile, Password Change, and Session Controls

**Scope:** Frontend authenticated profile experience, password-change form, header account state, and logout controls.

- Add shared derived `Avatar` and accessible `ConfirmDialog` components using the existing design tokens.
- Add protected `/dashboard/profile` and `/dashboard/profile/edit` routes; protect `/dashboard` with `RequireAuth`.
- Build `ProfilePage` showing avatar/name/email (email read-only), edit-profile link, password-change section, and session controls for logout and logout-all with confirmation dialogs.
- Build `EditProfilePage` with display-name and avatar-URL fields, client validation, explicit avatar clearing via `avatarUrl: null`, save/cancel, API validation error mapping, loading state, duplicate-submit prevention, and no credential logging.
- Build `PasswordChangeForm` with current/new/confirm validation, API field errors (including wrong current password), duplicate-submit prevention, and successful change sign-out followed by navigation to login with a notice.
- Extend `AuthContext` with `updateProfile` so saved profile changes update the in-memory and header state.
- Wire `MainLayout`/`SiteHeader` to auth state: guest login/register actions versus authenticated navigation, New recipe, and account avatar link; show guest state while unauthenticated.
- Add component tests for guards, edit/cancel/save, explicit avatar clear, password validation/error/re-login, logout/logout-all, header state transitions, accessibility (dialog roles/focus) and responsive class presence.
- Run `scripts/verify.sh`; commit locally only after it passes.
