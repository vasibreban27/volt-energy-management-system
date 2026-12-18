# Energy Management System

A distributed application for managing energy meters, tracking hourly consumption, and delivering overconsumption alerts. The Romanian-language web interface provides separate client and administrator workflows, including device management, consumption history, and live customer support.

The repository contains the complete application, Docker Compose configuration, database migrations, test suites, and the GitLab CI/CD configuration used for its Azure deployment.

## Components

| Component | Responsibility |
| --- | --- |
| [Auth service](auth-service/README.md) | Local and Google sign-in, session cookies, JWTs, and account lifecycle |
| [User service](user-service/README.md) | User profiles, roles, search, and profile synchronization |
| [Device service](device-service/README.md) | Device inventory, ownership, consumption thresholds, and device synchronization |
| [Monitoring service](monitoring-service/README.md) | Measurement ingestion, hourly aggregation, and threshold alerts |
| [Load-balancing service](load-balancing-service/README.md) | Routes measurements to monitoring queues by device ID |
| [Simulator](simulator/README.md) | Generates synthetic measurements for discovered devices |
| [WebSocket service](websocket-service/README.md) | Delivers alerts and asynchronous support replies to authenticated browsers |
| [Customer support service](customer-support-service/README.md) | Rule-based and Gemini-assisted answers, plus live client–admin chat |
| [Frontend](frontend/README.md) | React, TypeScript, and Vite application served by Nginx in Docker |
| [Reverse proxy](reverse-proxy/README.md) | Traefik routes and local Docker Compose entry point |
| [Messaging](messaging/README.md) | Separate RabbitMQ brokers for synchronization and runtime data |

## Architecture

Traefik serves the frontend and routes HTTP and WebSocket requests. Auth, user, device, monitoring, and customer support each own a PostgreSQL database. The three monitoring replicas share the monitoring database. User and device changes are written to transactional outboxes and distributed through the synchronization broker.

Three simulator instances partition devices by ID and publish readings to the data broker. The load-balancing service assigns each device to a stable monitoring queue. Monitoring stores readings, aggregates hourly consumption, and publishes alerts. WebSocket service pushes alerts and asynchronous support replies to browsers. Live chat connects directly to customer support through Traefik.

![Local deployment topology](deployment-diagram.drawio.png)

The local topology runs 21 containers. The [editable diagram](deployment-diagram.drawio) includes service connections, Docker networks, and host ports.

## Run locally

Use Docker Engine or Docker Desktop with Linux containers, Docker Compose with support for `include`, and PowerShell. All application sources are available after a single clone.

From the repository root, initialize the local environment files:

```powershell
Get-ChildItem -Path '*/.env.example' -File -Force | ForEach-Object {
    $target = Join-Path $_.DirectoryName '.env'
    if (-not (Test-Path -LiteralPath $target)) {
        Copy-Item -LiteralPath $_.FullName -Destination $target
    }
}
```

- Set the PostgreSQL credentials in each database-backed service. Match the database and application passwords wherever the template defines both.
- Set one Base64-encoded JWT signing secret of at least 32 decoded bytes in all six HTTP and WebSocket backends. Keep `JWT_ISSUER` consistent.
- Set the RabbitMQ credentials in `messaging/.env` and use the same credentials in the services that connect to either broker. The broker template names its username `RABBITMQ_USER`. The clients use `RABBITMQ_USERNAME`.
- Google sign-in and Gemini are optional. Configure them in [auth-service](auth-service/README.md) and [customer-support-service](customer-support-service/README.md), respectively.

```powershell
cd reverse-proxy
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\start.ps1
docker compose ps
```

Open [the application](http://localhost:8000). To create the first administrator, register a local account, run the following command from `reverse-proxy`, then sign out and back in.

```powershell
.\scripts\promote-admin.ps1 -Username your.username
```

The [gateway guide](reverse-proxy/README.md) covers local ports, persistent Docker volumes, startup validation, and troubleshooting.

## Azure deployment with GitLab CI/CD

The system was successfully deployed to an Ubuntu VM on Microsoft Azure using GitLab CI/CD. The Azure resources were deleted after the deployment to preserve student subscription credits. The original deployment configuration is included here for reference and reproduction.

- **Build and delivery** — Application pipelines ran Maven tests or the frontend build, published commit-SHA-tagged images to GitLab Container Registry on `main`, and deployed them over SSH. RabbitMQ and Traefik used public images.
- **Access and configuration** — The pipelines used protected GitLab variables for the SSH host and user, plus file variables for the private key and verified host key. Runtime secrets lived in per-service `.env.production` files on the VM. The frontend build received the public origin for Google sign-in.
- **Runtime** — Docker Compose ran the foundational services, frontend, gateway, and brokers. A single-node Docker Swarm used the attachable `sd-proxy` overlay for shared service discovery. Swarm task slots assigned the three monitoring consumers and three simulator partitions. Monitoring replicas shared PostgreSQL.
- **Public gateway** — Azure DNS pointed to Traefik on ports 80 and 443. Traefik redirected HTTP to HTTPS and obtained a Let's Encrypt certificate. Databases, brokers, and the Traefik dashboard stayed off the public gateway.

The [Azure runbook](docs/azure-deployment.md) maps the historical settings to their files and explains how the component-level GitLab pipelines relate to this monorepo.

## Verification

- Use Java 21 and each backend's Maven wrapper to run its tests. The service guides identify any PostgreSQL, RabbitMQ, or Docker prerequisites.
- Run `npm ci`, `npm run lint`, and `npm run build` from `frontend`. Install Chromium with `npx playwright install chromium` and run `npm run test:e2e` to test desktop and mobile layouts.
- From the root, run `python reverse-proxy/tests/docker-smoke.py` against isolated Docker resources. See the [gateway guide](reverse-proxy/README.md#verification) for the browser and alert scenarios.
- See the [project review](docs/project-review.md) for known issues and follow-up improvements.