# Auth Service

Owns account credentials, issues JWTs, and manages browser sessions. It supports username/password and optional Google OAuth2 sign-in. PostgreSQL stores accounts, hashed refresh tokens, and durable account-deletion jobs. [User service](../user-service/README.md) maintains profiles and roles.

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

Traefik calls the internal `/api/auth/authorize` endpoint before forwarding protected routes. The browser receives HttpOnly access and refresh cookies. Send the `XSRF-TOKEN` value as `X-XSRF-TOKEN` for cookie-authenticated changes. The deletion worker disables access, revokes refresh sessions, detaches devices, and removes the profile and credentials. Retry state survives restarts.

## Structure

`api`, `controller`, and `dto` define HTTP contracts. `service` and `service.impl` manage account and session workflows. `security` and `config` cover gateway authorization, JWT validation, CSRF, and Google OAuth2. `client` calls user-service and device-service. `domain` and `repository` own database state.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env` and follow the [root startup guide](../README.md#run-locally). Configure the database, shared `JWT_SECRET` and `JWT_ISSUER`, internal user/device URLs, and `FRONTEND_BASE_URL`. Set `COOKIE_SECURE=true` when serving the application over HTTPS.

For development with Google login, add `google` to `SPRING_PROFILES_ACTIVE`, set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`, and register `http://localhost:8083/login/oauth2/code/google` as the local redirect URI.

Run `./mvnw clean test` or `.\mvnw.cmd clean test` on Windows. The PostgreSQL integration tests use Testcontainers. The running service exposes [health](http://localhost:8083/actuator/health) and [OpenAPI](http://localhost:8083/swagger-ui/index.html). See the [Azure configuration](deploy/azure/README.md).
