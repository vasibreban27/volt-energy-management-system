# Reverse Proxy and Local Infrastructure

Traefik routes the browser to the React app, HTTP APIs, and WebSocket services. The local [Compose file](compose.yaml) assembles the entire application with its PostgreSQL databases, RabbitMQ brokers, and simulator and monitoring replicas. Traefik reads a mounted [file-provider configuration](config/dynamic.yaml).

## Startup

Prepare `.env` files using the [root startup guide](../README.md#run-locally). Run the following from this directory:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1 -ValidateOnly
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
docker compose ps
```

The script verifies the shared settings, creates external Docker networks and named volumes as needed, and starts services in stages. It applies [low-memory settings](compose.low-memory.yaml) when Docker has less than 4 GiB available. Pass `-NoBuild` to reuse current local images. Use `docker compose stop` to stop the stack. Use the same volume names when restarting to retain data.

## Gateway routes

| Path | Service |
| --- | --- |
| SPA routes and static assets | Frontend |
| `/api/auth/*`, `/oauth2/*`, `/login/oauth2/*` | Auth service |
| `/api/users/*` | User service |
| `/api/devices/*` | Device service |
| `/api/consumption/*` | Monitoring replicas |
| `/api/support/*`, `/ws/chat` | Customer support |
| `/ws/alerts`, `/ws/support` | WebSocket service |

The gateway calls auth-service through ForwardAuth on protected routes. Services apply their own JWT and authorization rules. Traefik balances local monitoring HTTP traffic over the three service endpoints. RabbitMQ routes measurements independently by device ID.

| Local endpoint | Address |
| --- | --- |
| Web app | [http://localhost:8000](http://localhost:8000) |
| Traefik dashboard | [http://localhost:8088/dashboard/](http://localhost:8088/dashboard/) |
| Users OpenAPI | [http://users.localhost:8000/swagger-ui/index.html](http://users.localhost:8000/swagger-ui/index.html) |
| Devices OpenAPI | [http://devices.localhost:8000/swagger-ui/index.html](http://devices.localhost:8000/swagger-ui/index.html) |
| RabbitMQ dashboards | [Data](http://localhost:15672), [Synchronization](http://localhost:15673) |

Local published ports bind to loopback. Backend and database ports are listed in the relevant component templates. The [Azure proxy configuration](deploy/azure/README.md) uses HTTPS on the public gateway.

## First administrator

Register a local account, run `.\scripts\promote-admin.ps1 -Username your.username`, then sign out and back in. The Flyway seed data includes sample profiles and devices. Use the normal registration and administrator workflows to create sign-in accounts.

## Verification

From the repository root, use `python reverse-proxy/tests/docker-smoke.py` against current Docker images. The harness provisions temporary containers, networks, and volumes and verifies REST, SPA, and distributed account deletion. Add `--browser` for the integrated browser flow or use `--alerts-only` for the measurement and WebSocket path. Browser verification requires installed frontend dependencies and a Playwright-compatible Chromium browser. See the [manual test plan](docs/PLAN-TESTARE.md) for additional scenarios.

For a service reporting unhealthy, inspect `docker compose logs <service>`. After changing the front-end Google OAuth origin, rebuild the frontend image. For permission issues, verify the current user role, shared JWT settings, and CSRF header on cookie-authenticated changes.
