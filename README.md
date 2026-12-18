# Volt Energy Management System

[![CI status](https://github.com/vasibreban27/volt-energy-management-system/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/vasibreban27/volt-energy-management-system/actions/workflows/ci.yml)

A distributed application for managing energy meters, tracking hourly consumption, and delivering overconsumption alerts. The Romanian-language web interface provides separate client and administrator workflows, including device management, consumption history, and live customer support.

The repository contains the complete application, Docker Compose configuration, database migrations, test suites, and the GitLab CI/CD configuration used for its Azure deployment.

![Volt consumption page with a daily summary and an hourly energy chart](docs/images/volt-consumption.png)

*The Romanian-language consumption page with demo readings.*

## What users can do

| Role | Workflow |
| --- | --- |
| Client | Register or sign in, manage a profile, inspect assigned meters, and review hourly consumption for a selected device and day. |
| Client | Receive threshold alerts in the browser, ask the support assistant a question, or start a conversation with an administrator. |
| Administrator | Create accounts, manage roles, register meters, and assign devices to clients. |
| Administrator | Review alerts, reply to client conversations, and trigger an overconsumption demonstration for a device. |

## Components

| Component | Role and practical use |
| --- | --- |
| [Auth service](auth-service/README.md) | Issues and renews browser sessions, supports local and Google sign-in, and coordinates account creation and deletion. Traefik consults it about access to protected routes. |
| [User service](user-service/README.md) | Stores profiles, usernames, email addresses, and roles. It drives profile management and user search and supplies user identities for device assignment. |
| [Device service](device-service/README.md) | Owns the meter inventory, owner assignments, and hourly energy thresholds. It publishes changes so telemetry services can track the latest device settings. |
| [Monitoring service](monitoring-service/README.md) | Converts individual readings to hourly kWh totals, detects threshold breaches, and serves the chart and alert history. |
| [Load-balancing service](load-balancing-service/README.md) | Routes measurements by device ID to dedicated queues. This gives each monitoring replica a defined share of devices and lets its queue buffer work during a restart. |
| [Simulator](simulator/README.md) | Generates synthetic readings for active devices. Developers can exercise telemetry, charts, and alerts using the local stack. |
| [WebSocket service](websocket-service/README.md) | Pushes consumption alerts and asynchronous support replies to eligible browsers as they arrive. |
| [Customer support service](customer-support-service/README.md) | Answers common questions with local rules, processes optional Gemini replies asynchronously, and stores client–administrator conversations. |
| [Frontend](frontend/README.md) | Provides the client and administrator interface. React and TypeScript implement the UI, which Nginx serves in Docker. |
| [Reverse proxy](reverse-proxy/README.md) | Provides a single entry point for the UI, HTTP APIs, and WebSockets. Its Compose configuration assembles the local stack. |
| [Messaging](messaging/README.md) | Provides separate RabbitMQ brokers for synchronization events and telemetry, alerts, and support replies. |

## Architecture

Traefik serves the frontend and routes HTTP and WebSocket requests. Auth, user, device, monitoring, and customer support each own a PostgreSQL database. The three monitoring replicas share the monitoring database. User and device changes are written to transactional outboxes and distributed through the synchronization broker.

The local stack runs three simulator instances for telemetry generation and three monitoring replicas for ingestion and queries. Browser traffic includes HTTP, a notification channel for alerts and assistant replies, and a live chat connection to customer support through Traefik.

### Follow a reading through the stack

1. An administrator registers a meter, sets its hourly kWh threshold, and assigns it to a client. Device service persists the change and makes it available on the synchronization broker.
2. A simulator instance discovers the device and publishes an interval reading. The load-balancing service selects one of three monitoring queues using the device UUID.
3. The monitoring replica records the reading and updates the total for its UTC hour in one database transaction. A repeated reading with the same device ID and timestamp contributes only once.
4. The consumption page requests the day's hourly values from monitoring. If an assigned device exceeds its threshold, monitoring records an alert and publishes it for WebSocket delivery. The browser can use the persisted alert history to recover messages after reconnecting.

The shared monitoring database gives the three replicas a common view of consumption and alerts. Traefik distributes HTTP queries across the replicas independently of how RabbitMQ partitions incoming measurements.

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
- Tokens are signed with RS256. Only auth-service holds the private key (`JWT_PRIVATE_KEY`). Leave it empty locally to use a temporary key, which ends sessions on every restart. The other five backends read the public key from `JWT_JWKS_URI` (already set in the templates) and cannot create tokens. Keep `JWT_ISSUER` consistent.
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

### Try the main workflows

1. Register a local client account. In an administrator session, create a meter, assign it to the client, and set its threshold.
2. Sign in as the client and open the device list. On the consumption page, select the device and UTC day. The simulator publishes readings at the configured interval. The local example uses ten minutes.
3. To exercise the alert path on demand, use the overconsumption demo from the device's administrator detail page. Use a demo device because the generated reading enters the live measurement pipeline and changes the recorded total.
4. Open support to ask a question or chat with an administrator. The local rules and live chat are available when the Gemini key is unset.

## Azure deployment with GitLab CI/CD

The system was successfully deployed to an Ubuntu VM on Microsoft Azure using GitLab CI/CD. The Azure resources were deleted after the deployment to preserve student subscription credits. The original deployment configuration is included here for reference and reproduction.

- **Build and delivery** — Application pipelines ran Maven tests or the frontend build, published commit-SHA-tagged images to GitLab Container Registry on `main`, and deployed them over SSH. RabbitMQ and Traefik used public images.
- **Access and configuration** — The pipelines used protected GitLab variables for the SSH host and user, plus file variables for the private key and verified host key. Runtime secrets lived in per-service `.env.production` files on the VM. The frontend build received the public origin for Google sign-in.
- **Runtime** — Docker Compose ran the foundational services, frontend, gateway, and brokers. A single-node Docker Swarm used the attachable `sd-proxy` overlay for shared service discovery. Swarm task slots assigned the three monitoring consumers and three simulator partitions. Monitoring replicas shared PostgreSQL.
- **Public gateway** — Azure DNS pointed to Traefik on ports 80 and 443. Traefik redirected HTTP to HTTPS and obtained a Let's Encrypt certificate. Databases, brokers, and the Traefik dashboard stayed off the public gateway.

The [Azure runbook](docs/azure-deployment.md) maps the historical settings to their files and explains how the component-level GitLab pipelines relate to this monorepo.

## Verification

The [GitHub Actions workflow](.github/workflows/ci.yml) runs on pushes and pull requests targeting `main`. It runs the Maven test suites for all eight Java applications and checks the frontend with `npm ci`, lint, and a production build. Disposable PostgreSQL instances enable the database-backed tests in monitoring and customer support.

- Use Java 21 and each backend's Maven wrapper to run its tests. The service guides identify any PostgreSQL, RabbitMQ, or Docker prerequisites.
- Run `npm ci`, `npm run lint`, and `npm run build` from `frontend`. Install Chromium with `npx playwright install chromium` and run `npm run test:e2e` to test desktop and mobile layouts.
- From the root, run `python reverse-proxy/tests/docker-smoke.py` against isolated Docker resources. See the [gateway guide](reverse-proxy/README.md#verification) for the browser and alert scenarios.
- See the [project review](docs/project-review.md) for known issues and follow-up improvements.

## Repository history

The application components began as independent GitLab repositories. Their histories are now under the corresponding directories in this monorepo. Use a directory path to inspect the evolution of one component.

```sh
git log --full-history -- auth-service/
git log --full-history -- monitoring-service/
```
