# Reverse Proxy and Local Infrastructure

Traefik routes the browser to the React app, HTTP APIs, and WebSocket services. The local [Compose file](compose.yaml) assembles the entire application with its PostgreSQL databases, RabbitMQ brokers, and simulator and monitoring replicas. Traefik reads a mounted [file-provider configuration](config/dynamic.yaml).

## What the gateway provides

- **One browser origin.** The app, HTTP APIs, and WebSockets are reachable from the same gateway. The frontend can use relative API paths and browser session cookies across workflows.
- **Central authorization.** Protected routes call auth-service with the relevant session, CSRF, and origin headers. The backend for each route then applies its own resource-access rules.
- **HTTP distribution.** Local monitoring requests go to one of three monitoring endpoints. All three read the shared monitoring database. Traefik can route requests independently of RabbitMQ's per-device measurement partitions.
- **A reproducible local environment.** Compose wires the application services to their databases and brokers. The startup script validates shared settings, prepares the networks and volumes, and brings up the 21 containers in stages.

## Startup

Prepare `.env` files using the [root startup guide](../README.md#run-locally). Run the following from this directory:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1 -ValidateOnly
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
docker compose ps
```

The script verifies the shared settings (one `JWT_ISSUER`, a `JWT_JWKS_URI` in every service except auth, no leftover `JWT_SECRET`), creates external Docker networks and named volumes as needed, and starts services in stages. It applies [low-memory settings](compose.low-memory.yaml) when Docker has less than 4 GiB available. Pass `-NoBuild` to reuse current local images. Use `docker compose stop` to stop the stack. Use the same volume names when restarting to retain data.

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

The [gateway configuration](config/dynamic.yaml) contains the routing rules, internal target URLs, and ForwardAuth middleware. `POST /api/auth/login` and `/api/auth/register` have their own router with a rate limit of 20 requests per minute per client IP (burst 10). Monitoring replicas are health-checked, so a stopped replica stops receiving requests. The [Azure proxy configuration](deploy/azure/dynamic.yaml) contains the deployment-specific version.

| Local endpoint | Address |
| --- | --- |
| Web app | [http://localhost:8000](http://localhost:8000) |
| Traefik dashboard | [http://localhost:8088/dashboard/](http://localhost:8088/dashboard/) |
| Users OpenAPI | [http://users.localhost:8000/swagger-ui/index.html](http://users.localhost:8000/swagger-ui/index.html) |
| Devices OpenAPI | [http://devices.localhost:8000/swagger-ui/index.html](http://devices.localhost:8000/swagger-ui/index.html) |
| RabbitMQ dashboards | [Data](http://localhost:15672), [Synchronization](http://localhost:15673) |

Local published ports bind to loopback. Backend and database ports are listed in the relevant component templates. The [Azure proxy configuration](deploy/azure/README.md) uses HTTPS on the public gateway.

## First administrator

Register a local account, run `.\scripts\promote-admin.ps1 -Username your.username`, then sign out and back in. With the `dev` profile, the Flyway seed data includes sample profiles and devices. Use the normal registration and administrator workflows to create sign-in accounts.

## Verification

From the repository root, use `python reverse-proxy/tests/docker-smoke.py` against current Docker images. The harness provisions temporary containers, networks, and volumes and verifies REST, SPA, and distributed account deletion. Add `--browser` for the integrated browser flow or use `--alerts-only` for the measurement and WebSocket path. Browser verification requires installed frontend dependencies and a Playwright-compatible Chromium browser. See the [manual test plan](docs/PLAN-TESTARE.md) for additional scenarios.

For a quick check on the running local stack, run the following from this directory.

```powershell
docker compose ps
curl.exe http://localhost:8000/api/auth/csrf
docker compose logs --tail=50 reverse-proxy auth-service
```

The status output shows the services and their health. A response from the CSRF endpoint confirms that the gateway can reach auth-service. Use the dashboard and router configuration to trace requests to other targets.

For a service reporting unhealthy, inspect `docker compose logs <service>`. After changing the front-end Google OAuth origin, rebuild the frontend image. For permission issues, verify the current user role (a changed role needs a new sign-in), the JWT issuer and JWKS URL, and CSRF header on cookie-authenticated changes.
