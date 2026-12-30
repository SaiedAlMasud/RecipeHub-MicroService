# Authentication Step 11 Plan — Profile and Password Change

**Scope:** Backend profile read/update and password change only.

- Add authenticated `GET /api/v1/users/me`, `PATCH /api/v1/users/me`, and `PUT /api/v1/users/me/password` endpoints in auth-service.
- Resolve the target user only from the JWT `sub` claim; never accept a target user ID.
- Use a presence-aware PATCH body so omitted fields stay unchanged, explicit `avatarUrl: null` clears the avatar URL, and empty patches are rejected.
- Reject unknown fields (email, id, roles, password) through the existing strict JSON deserialization path.
- Validate display name (trimmed 2–100), avatar URL (absolute http/https, max 2048), and password policy (8–72 UTF-8 bytes, not blank).
- Password change verifies the current password, rejects an unchanged password, updates the BCrypt hash, revokes every refresh-token family for the caller, and returns `204`.
- Wrong current password returns `400 VALIDATION_FAILED` with a `currentPassword` field error and revokes nothing.
- Add HTTP integration tests covering ownership, presence semantics, immutable fields, validation, revocation, Origin rules, and no secret leakage.
- Stabilize the existing recipe JWT clock-skew boundary test (use a not-before time well beyond the 60-second skew).
- Run `scripts/verify.sh`; commit locally only after it passes.
