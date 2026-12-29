# RecipeHub Nginx API Gateway (local foundation)

Runs as a normal user from the repository prefix; no `sudo` and no changes under `/etc/nginx`.

```bash
cd infrastructure/nginx
nginx -t -p "$PWD/" -c nginx.conf
nginx -p "$PWD/" -c nginx.conf
# stop later with:
nginx -p "$PWD/" -c nginx.conf -s quit
```

Gateway listens on `127.0.0.1:8080` and proxies:

| Path prefix | Upstream |
|---|---|
| `/api/v1/auth/`, `/api/v1/users/`, `/.well-known/` | `auth-service` `127.0.0.1:8081` |
| `/api/v1/home`, `/api/v1/categories`, `/api/v1/recipes/**` | `recipe-service` `127.0.0.1:8082` |
| `/api/v1/favorites/**` | `interaction-service` `127.0.0.1:8083` |

`/healthz` is served by Nginx. `/internal/**`, `/actuator/**`, `/v3/api-docs/**`,
`/swagger-ui/**`, unknown paths, and deferred feature routes are not proxied. Gateway-level
JWT validation is not implemented.

CORS allows only the configured local frontend origin `http://localhost:5173` with
credentials and the headers `Authorization`, `Content-Type`, `X-CSRF-Header`, and
`X-Request-Id`. Disallowed origins receive no CORS allow headers. Update the
`$cors_allow_origin` map in `nginx.conf` for other environments.

Nginx forwards `Origin`, `X-CSRF-Header`, and `Authorization` unchanged and
does not enforce Origin, CSRF-header, or JSON content-type checks; `auth-service`
enforces those rules. The gateway overwrites client-supplied forwarding headers
with the address observed by Nginx, validates or replaces request IDs, emits
safe JSON error envelopes, adds baseline security headers, disables caching for
auth responses, and suppresses duplicate gateway-owned headers.

Run the smoke tests (requires `python3` and `curl`; ports 8080-8083 must be free):

```bash
./tests/smoke.sh
```
