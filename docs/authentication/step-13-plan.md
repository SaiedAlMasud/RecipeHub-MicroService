# Authentication Step 13 Plan — Login and Registration Pages

**Scope:** Final Login and Register pages and frontend tests.

- Build a shared accessible `FormField` component (label, input, inline error, hint, 56px control) matching the design system.
- Implement Login per the design: email/password fields, submit button, register link; omit the Google button and divider.
- Implement Register per the design: name, email, optional profile image URL, password, confirm password (client-only confirmation), submit button, login link; omit the Google button and divider.
- Add client validation with field-level errors, accessible descriptions, and focus movement to the first invalid field or form alert.
- Map API errors: `400 VALIDATION_FAILED` field details, `401 INVALID_CREDENTIALS` generic message, `409 EMAIL_ALREADY_EXISTS` email field error, `429 RATE_LIMITED` throttling message, and network/server fallbacks.
- Prevent duplicate submits, disable inputs/buttons while submitting, and never log credentials.
- Integrate with `useAuth`, preserve only validated internal return paths after login, and wire `GuestOnly` around auth routes.
- Add component tests covering validation/submission, error mapping, duplicate-submit prevention, accessible errors, successful navigation, and no credential logging.
- Run `scripts/verify.sh`; commit locally only after it passes.
