# Device Service

Owns the energy-meter inventory, hourly consumption thresholds, and account assignments. Administrators manage all devices and ownership. Clients read and edit devices currently assigned to them.

## API

| Method and path | Behavior |
| --- | --- |
| `GET /api/devices` | Search, sort, and paginate visible devices |
| `POST /api/devices` | Create a device as an administrator |
| `GET /api/devices/{id}` | Read a visible device |
| `PUT /api/devices/{id}` | Update a visible device |
| `DELETE /api/devices/{id}` | Delete a device as an administrator |
| `PUT /api/devices/{id}/user`, `DELETE /api/devices/{id}/user` | Assign or detach a user as an administrator |

A device has a UUID, name, optional description and address, and a positive `maxConsumption` threshold in kWh per hour. Auth-service can detach all devices as part of account deletion. The service consumes `user.changed` and publishes `device.changed` from its PostgreSQL outbox. Monitoring and simulator consume full device snapshots and use event order to protect against stale updates.

## Structure

`api`, `controller`, `dto`, and `mapper` expose the device contract. `service.impl`, `service`, and `security` implement CRUD, ownership, and authorization. `domain` and `repository` manage devices and owners in PostgreSQL. `client` integrates with user-service. `messaging` handles user synchronization and device snapshots.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env`. Configure PostgreSQL, the shared JWT issuer and secret, `USER_SERVICE_URL`, and the synchronization broker credentials. Include `messaging` in the active Spring profiles for the integrated stack.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows. Tests cover ownership, authorization, controller behavior, and service operations. PostgreSQL integration tests use Testcontainers. The running service exposes [health](http://localhost:8082/actuator/health) and [OpenAPI](http://localhost:8082/swagger-ui/index.html). See the [gateway setup](../reverse-proxy/README.md) and [Azure configuration](deploy/azure/README.md).
