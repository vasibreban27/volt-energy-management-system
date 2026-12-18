# Device Service

Owns the energy-meter inventory, hourly consumption thresholds, and account assignments. Administrators manage all devices, thresholds and ownership. Clients read devices currently assigned to them and can edit their name, description and address. Only an administrator can change the threshold; a client request that changes it gets HTTP 403.

## From inventory to monitoring

1. An administrator registers the meter and sets a positive `maxConsumption` threshold in kWh for one hour.
2. Assigning the meter to a user makes it visible on that client's device page. Ownership checks also apply when the client reads or edits a specific device by UUID.
3. Inventory, threshold, and ownership changes propagate through `device.changed`. Monitoring uses the latest settings when processing readings and deciding who should receive an alert. Simulator uses device state to populate its active meter registry.
4. An administrator can detach a device and assign it to another client. During account deletion, auth-service invokes a service-only cleanup endpoint to release the user's assignments and preserve the device records.

## API

| Method and path | Behavior |
| --- | --- |
| `GET /api/devices` | Search, sort, and paginate visible devices |
| `POST /api/devices` | Create a device as an administrator |
| `GET /api/devices/{id}` | Read a visible device |
| `PUT /api/devices/{id}` | Update a visible device |
| `DELETE /api/devices/{id}` | Delete a device as an administrator |
| `PUT /api/devices/{id}/user`, `DELETE /api/devices/{id}/user` | Assign or detach a user as an administrator |

## State and messages

| State or contract | Use |
| --- | --- |
| Device record | Stores the UUID, name, optional description and address, threshold, and current owner when assigned. |
| `known_users` | Stores the local user projection used in assignment workflows. Updates come from user-service through `user.changed`. |
| `device_sync_outbox` | Records inventory changes in the same PostgreSQL transaction as the device update. A publisher forwards pending events to the synchronization broker. |
| `device.changed` | Carries an event ID, event type, device ID, name, threshold, and owner UUID. Monitoring and simulator use event ordering to handle stale updates. |
| `simulator.snapshot.request` | Lets a simulator instance request the current device state when building its registry. |

## Structure

`api`, `controller`, `dto`, and `mapper` expose the device contract. `service.impl`, `service`, and `security` implement CRUD, ownership, and authorization. `domain` and `repository` manage devices and owners in PostgreSQL. `client` integrates with user-service. `messaging` handles user synchronization and device snapshots.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env`. Configure PostgreSQL, `JWT_ISSUER`, `JWT_JWKS_URI` (auth-service's public key), `USER_SERVICE_URL`, and the synchronization broker credentials. Include `messaging` in the active Spring profiles for the integrated stack. Demo devices in `db/seed` load only with the `dev` profile.

The local API port is `8082` and the database host port is `5435`. For an end-to-end check, create a device as an administrator, assign it to a client, and confirm the client can see it after signing in. The synchronization broker and monitoring replica handle readings for that device once its state has propagated.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows. Tests cover ownership, authorization, controller behavior, and service operations. PostgreSQL integration tests use Testcontainers. The running service exposes [health](http://localhost:8082/actuator/health) and [OpenAPI](http://localhost:8082/swagger-ui/index.html). See the [gateway setup](../reverse-proxy/README.md) and [Azure configuration](deploy/azure/README.md).
