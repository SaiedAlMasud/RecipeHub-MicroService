# Recipe Step 4 Plan — Real HTTP End-to-End Script

**Scope:** Add `scripts/e2e.sh` that exercises the running system through the Nginx gateway using real PostgreSQL, Flyway, JWT keys, and service-to-service internal calls.

- Build the three service jars and start auth-service, recipe-service, interaction-service, and a temporary Nginx gateway; fail early if required ports are occupied.
- Supply a shared internal API key to the child processes when the local environment does not define one (without editing `.env`).
- Verify the full flow: register, login, refresh, create draft recipe, publish/update it, browse/search it with enriched author, favorite/list/status it, logout, then verify 401 on post-logout refresh and unauthenticated protected access.
- Add strict status/JSON assertions, print service/gateway logs on failure, return non-zero on any failure, and always stop started services/gateway and remove temporary files on exit.
- Run the script and `scripts/verify.sh`; commit once on pass.
