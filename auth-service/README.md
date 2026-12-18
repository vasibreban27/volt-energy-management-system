# Auth Service

Owns account credentials, issues JWTs, and manages browser sessions. It supports username/password and optional Google OAuth2 sign-in. PostgreSQL stores accounts, hashed refresh tokens, and durable account-deletion jobs. [User service](../user-service/README.md) maintains profiles and roles.

## Account and session workflows

- **Registration.** Auth creates the client profile through user-service and links the local credentials to the profile UUID. Administrators can use a separate endpoint to create a complete account with a selected role.
- **Sign-in.** Local credentials or the Google OAuth2 flow establish a browser session. The response sets HttpOnly access and refresh cookies. The access token identifies the user and role for protected API requests.
- **Session renewal.** The refresh endpoint rotates the refresh token and replaces both cookies. The PostgreSQL session store tracks token families so logout can revoke the current family and logout-all can revoke the account's refresh sessions.
- **Gateway authorization.** Traefik calls the internal `/api/auth/authorize` endpoint before forwarding protected routes. The gateway applies route-level access rules, and each backend enforces its own role and ownership requirements.

## API

Routes below use the `/api/auth` prefix.

| Method and path | Purpose |
| --- | --- |
| `GET /csrf` | Issue the CSRF cookie and return the token and header name |
| `POST /register`, `POST /login` | Register a client account or start a local session |
| `POST /refresh` | Rotate the refresh token and issue a new access token |
| `POST /logout`, `POST /logout-all` | Revoke the current refresh family or all refresh families |
| `GET /me` | Return the authenticated user's current profile |
| `POST /admin/users` | Create credentials and a profile with an administrator-selected role |
| `DELETE /admin/users/{id}` | Start or resume distributed account deletion as an administrator |
| `GET /admin/users/{id}/deletion`, `GET /admin/user-deletions` | Inspect an account-deletion job or list pending deletions |

Send the `XSRF-TOKEN` value as `X-XSRF-TOKEN` for cookie-authenticated changes. A browser can obtain it from `GET /api/auth/csrf`.

## Distributed account deletion

1. Auth disables access, revokes refresh sessions, and stores the deletion job in PostgreSQL.
2. The worker asks [device service](../device-service/README.md) to detach devices from the user. The devices remain in the inventory.
3. [User service](../user-service/README.md) removes the profile. Auth then removes the credentials and marks the job complete.

The worker persists progress between steps. If a dependency is offline, it retries the failed step after a delay and can resume after an auth-service restart.

## Structure

`api`, `controller`, and `dto` define HTTP contracts. `service` and `service.impl` manage account and session workflows. `security` and `config` cover gateway authorization, JWT validation, CSRF, and Google OAuth2. `client` calls user-service and device-service. `domain` and `repository` own database state.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env` and follow the [root startup guide](../README.md#run-locally). Configure the database, shared `JWT_SECRET` and `JWT_ISSUER`, internal user/device URLs, and `FRONTEND_BASE_URL`. Set `COOKIE_SECURE=true` when serving the application over HTTPS.

| Setting | Purpose |
| --- | --- |
| `JWT_ACCESS_TOKEN_TTL`, `JWT_REFRESH_TOKEN_TTL` | Lifetime of the access and refresh tokens. The local template uses 15 minutes and 7 days. |
| `USER_SERVICE_BASE_URL`, `DEVICE_SERVICE_BASE_URL` | Internal URLs for profile operations and device detachment. |
| `ACCOUNT_DELETION_POLL_INTERVAL`, `ACCOUNT_DELETION_RETRY_DELAY`, `ACCOUNT_DELETION_MAX_RETRY_DELAY` | Worker schedule and retry delays for distributed deletion. |
| `FRONTEND_BASE_URL`, `CORS_ALLOWED_ORIGINS`, `COOKIE_SECURE` | Frontend origin, allowed browser origins, and secure-cookie behavior. |

For development with Google login, add `google` to `SPRING_PROFILES_ACTIVE`, set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`, and register `http://localhost:8083/login/oauth2/code/google` as the local redirect URI.

Run `./mvnw clean test` or `.\mvnw.cmd clean test` on Windows. Tests cover token handling, gateway authorization, Google integration, administrator account creation, and deletion. The PostgreSQL integration tests use Testcontainers. The running service exposes [health](http://localhost:8083/actuator/health) and [OpenAPI](http://localhost:8083/swagger-ui/index.html). The [gateway smoke harness](../reverse-proxy/README.md#verification) exercises deletion with unavailable dependencies. See the [Azure configuration](deploy/azure/README.md) for the deployed settings.
