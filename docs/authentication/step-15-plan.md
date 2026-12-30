# Authentication Step 15 Plan — Contract and Verification Pass

**Scope:** Reconcile the implemented authentication surface with the approved contracts and verification requirements.

- Strengthen auth-service OpenAPI tests to assert every implemented public/authenticated endpoint, request/response models, absence of private response fields, and absence of internal routes from the generated document.
- Add a contract test proving a supplied invalid Bearer token on public auth endpoints is still rejected with the canonical 401 envelope and no state change.
- Record the authentication security matrix with requirement-to-test evidence across auth, recipe, interaction, frontend, and gateway checks.
- Record implementation notes covering endpoints, models, canonical error codes, refresh-cookie rules, Origin/CSRF ownership, Nginx CORS-only/edge-JWT statements, key handling, documented Phase 1 supersessions, and known MVP limitations.
- Adjust `scripts/verify.sh` to fail if `.env`/secret key material is tracked or if private-key markers appear in tracked files.
- Run fresh backend/frontend suites, gateway smoke tests, and `scripts/verify.sh`; then stop for authentication phase review.
