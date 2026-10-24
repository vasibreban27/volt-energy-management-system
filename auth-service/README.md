# Authentication service

Local authentication uses the existing username/profile model and `ADMIN` / `CLIENT`
roles. `CLIENT` is the application's equivalent of the roadmap's default `MEMBER`.
Profiles stay in user-service; BCrypt credentials and refresh-token hashes stay in
auth-service. No password is sent to user-service.

## Configuration

Use Java 21. Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` for each service's
own PostgreSQL database. Flyway uses the existing migrations; Hibernate validates
the schema.

Set **the same `JWT_SECRET` and `JWT_ISSUER` in auth-service and user-service**.
`JWT_SECRET` must be a Base64-encoded random key containing at least 32 bytes.
It has no hardcoded fallback. HS256 is used for this local microservice setup;
every service holding the shared secret can sign tokens and must be trusted.

| Variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | `8083` in auth-service | HTTP port; user-service already requires its own port |
| `USER_SERVICE_BASE_URL` | `http://localhost:8081` | Direct address of user-service |
| `JWT_ISSUER` | `auth-service` | Required JWT issuer |
| `JWT_ACCESS_TOKEN_TTL` | `15m` | Access-token lifetime |
| `JWT_REFRESH_TOKEN_TTL` | `7d` | Lifetime of each newly issued refresh token |
| `COOKIE_SECURE` | `false` | Use `true` when serving over HTTPS |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Comma-separated explicit frontend origins |

For local use, access both services through `localhost` with their respective
ports. Cookies are host-only: `users.localhost` and `localhost` do not share them.
With a proxy, serve `/api/auth` and `/api/users` under one host and route them to
their respective services. No cookie Domain is configured.

## HTTP contract

First call `GET /api/auth/csrf` with cookies enabled. It sets `XSRF-TOKEN` and
returns `{ token, headerName, parameterName }`. Send the returned token in
`X-XSRF-TOKEN` on every POST, PUT and DELETE using cookies, including register,
login, refresh and logout. Browser requests must use `credentials: 'include'`.
Fetch a fresh CSRF token if cookies were cleared. This uses Spring Security's
[cookie CSRF support](https://docs.spring.io/spring-security/reference/7.0/servlet/exploits/csrf.html).

| Method | Path | Body | Result |
| --- | --- | --- | --- |
| GET | `/api/auth/csrf` | — | CSRF token and cookie |
| POST | `/api/auth/register` | `{ username, firstName, lastName, email, password }` | `201` profile; always `CLIENT` |
| POST | `/api/auth/login` | `{ username, password }` | `200` `{ user, expiresIn }` and session cookies |
| POST | `/api/auth/refresh` | — | `200` `{ user, expiresIn }` and replacement cookies |
| POST | `/api/auth/logout` | — | `204`, revokes the session and clears cookies |
| POST | `/api/auth/logout-all` | — | Requires access token; `204`, revokes all refresh tokens and clears cookies |
| GET | `/api/auth/me` | — | Requires access token; returns the current profile |

`access_token` is HttpOnly, SameSite=Lax, Path=/; `refresh_token` is HttpOnly,
SameSite=Lax, Path=/api/auth. Tokens are never returned in JSON. Refresh/logout
read the refresh cookie; an expired access cookie does not prevent them from
working. Bearer access tokens are also accepted for protected endpoints.
Cookie writes require CSRF; missing/invalid CSRF returns `403`. With valid CSRF,
invalid credentials or session tokens return `401`. Role violations return `403`.

Refresh tokens contain 32 random bytes and are stored as SHA-256 hashes. Refresh
rotates the token within the same family. Reusing a revoked token returns `401`
and revokes that family's remaining tokens. Account locks serialize refresh,
session issuance and logout-all. Logout is idempotent and revokes its family;
logout-all revokes every family for the account. Already issued access JWTs remain
valid until their short expiry, including after logout or role changes.

## User-service integration

The existing API/service/repository now supports
`GET /api/users/by-username?username=...`, restricted to auth-service. Calls from
auth-service use an internally signed, 60-second service token. The internal
authority is not a user role and cannot be requested through public registration.

User-service validates JWTs from Bearer headers or the access cookie. Creating a
profile requires ADMIN or the internal service (which can only create CLIENT).
Listing and updating profiles require ADMIN. Reading a profile requires its owner,
ADMIN or the internal service. Deleting requires ADMIN or the internal service
(for registration compensation). Authentication protects all other endpoints by
default, except health and API documentation.

Registration tries to remove the newly created profile if persisting credentials
fails. This is a synchronous compensation, not a distributed transaction; if the
cleanup request also fails, its profile ID is logged for manual cleanup.

The existing device-service client forwards the caller's access token when
checking a user and preserves authentication/authorization failures. Other resource services need their own JWT validation to protect
their endpoints; auth-service cannot enforce security inside another process.

## Google login next

Google OAuth endpoints are intentionally deferred. The existing `googleSubject`
field and `AuthService.issueTokens(profile)` provide the extension points. A future
Google callback must verify the provider identity before using this method. No
automatic LOCAL/GOOGLE account linking is implemented; that policy must be chosen
explicitly when adding Google login.

There are no ticket/project controllers in this repository, so the roadmap's
ticket-specific roles and `@PreAuthorize` rules are not introduced here. Existing
roles and the user profile shape are preserved.

Compilation check: `./mvnw.cmd -DskipTests compile` in auth-service and user-service
with Java 21. Runtime and integration testing are left to the developer. Existing
user-service HTTP tests will need authentication/CSRF setup after this change.
