# User Service

Owns user profiles, usernames, email addresses, and roles. It provides self-service profile updates and administrative search and editing. [Auth service](../auth-service/README.md) coordinates credential creation and account deletion.

## How Volt uses user profiles

- The **My profile** page reads the current user's details and can update their name, username, and email. The UUID remains the stable identifier for authentication and device assignment.
- The **Users** administrator page searches and paginates profiles and allows editing of the `ADMIN` and `CLIENT` roles. Account creation from the administration UI also goes through auth-service so it creates sign-in credentials.
- The **device assignment** workflow depends on user UUIDs. [Device service](../device-service/README.md) uses its synchronized view of user identities when checking the selected owner.

## API

| Method and path | Access and behavior |
| --- | --- |
| `GET /api/users` | Administrators list, search, sort, and paginate profiles |
| `GET /api/users/me`, `PUT /api/users/me` | Authenticated users read or edit their profile |
| `GET /api/users/{id}` | Administrators, the profile owner, or a service identity |
| `PUT /api/users/{id}` | Administrators update personal fields and roles |
| `POST /api/users` | Administrators or an authorized service create profiles. Use auth-service for a complete sign-in account |
| `GET /api/users/by-username`, `GET /api/users/by-email` | Internal exact lookup for auth-service |
| `DELETE /api/users/{id}` | Idempotent cleanup for an authorized service identity |

## Data and synchronization

The `users` table stores the profile's role and enforces unique usernames and email addresses regardless of letter case (`Ana@x.ro` and `ana@x.ro` are the same address). Emails are stored in lower case. Flyway manages the schema in `db/migration`. The sample profiles live in `db/seed` and load only with the `dev` profile, so production databases never receive demo data.

1. A PostgreSQL trigger records profile inserts, updates, and deletions in `user_sync_outbox` as part of the database transaction.
2. The publisher sends each pending entry to `sync.events` with the routing key `user.changed`. The message carries the event ID, event type, and profile UUID.
3. Device-service applies the event to its local user projection. It can publish `user.snapshot.request` to request the current profile IDs during startup.

The REST API serves profile data. The synchronization payload is limited to the identifiers and event information required by device-service.

## Structure

`api`, `controller`, `dto`, and `mapper` implement the REST contract. `service.impl` and `validation` apply profile and search rules. `domain` and `repository` hold JPA entities, repositories, and specifications. `messaging` contains the outbox publisher and snapshot handling.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env`. Set PostgreSQL credentials, set `JWT_ISSUER` and `JWT_JWKS_URI`, and configure `SYNC_RABBITMQ_HOST`, `SYNC_RABBITMQ_PORT`, and broker credentials. Include `messaging` in the active profile for the integrated stack. The internal Compose names are `user-db` and `sync-rabbitmq`.

Match `DB_USERNAME` and `DB_PASSWORD` to the PostgreSQL credentials configured with `POSTGRES_USER` and `POSTGRES_PASSWORD`. The local PostgreSQL port is `5434`, while the service listens on `8081`.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows. API integration tests use Testcontainers PostgreSQL and exercise profile access, updates, search, and administrator permissions. Local endpoints include [health](http://localhost:8081/actuator/health) and [OpenAPI](http://localhost:8081/swagger-ui/index.html). See the [gateway setup](../reverse-proxy/README.md) and [Azure configuration](deploy/azure/README.md).
