# Azure deployment with GitLab CI/CD

The project was deployed to the Ubuntu VM `vm-sd-dev` in Azure Denmark East. Azure DNS supplied the public hostname. The deployment was performed while the applications were in separate GitLab repositories. The Azure resources were deleted after the deployment to preserve student subscription credits.

## What ran in Azure

| Layer | Configuration |
| --- | --- |
| VM bootstrap | [Ubuntu bootstrap script](../auth-service/deploy/azure/bootstrap-ubuntu.sh) installs Docker Engine, Buildx, and Compose, grants the deploy user Docker access, initializes a single-node Swarm, and creates the attachable `sd-proxy` overlay |
| Docker Compose projects | Auth, user, device, frontend, RabbitMQ, and Traefik |
| Docker Swarm stacks | Monitoring, simulator, measurement router, WebSocket, and customer support |
| Monitoring and simulator | Three monitoring replicas with `INGEST_QUEUE=ingest.monitoring.{{.Task.Slot}}` and one shared PostgreSQL database. Three simulator replicas with a partition derived from their Swarm task slot |
| Public routing | Traefik on ports 80 and 443 with HTTP-to-HTTPS redirection and a Let's Encrypt HTTP challenge. A named volume stores the certificate state |
| Service discovery | Compose containers and Swarm tasks join `sd-proxy`. Traefik points monitoring HTTP traffic at the Swarm service's virtual IP |
| Data and secrets | PostgreSQL, RabbitMQ, and certificate state use named volumes. Runtime credentials are in per-service `.env.production` files on the VM |

The initial auth deployment guide used Ubuntu 24.04 LTS on x86-64, SSH key authentication, and a Standard SSD. Choose host capacity for the full topology when reproducing the deployment. Allow inbound SSH for administration and CI, plus 80 and 443 for Traefik and certificate validation. Keep backend, database, broker, and dashboard ports private or bound to loopback as in the deployment manifests.

## GitLab pipeline

The Java repositories ran Maven tests on Java 21. The frontend pipeline built the SPA with Node.js. Application pipelines built and pushed Docker images tagged with `CI_COMMIT_SHA` to GitLab Container Registry on `main`. Traefik and RabbitMQ used public images and only needed a deploy job.

| Protected CI/CD variable | Type | Purpose |
| --- | --- | --- |
| `DEPLOY_HOST` | Variable | VM address |
| `DEPLOY_USER` | Variable | VM SSH user |
| `DEPLOY_SSH_PRIVATE_KEY` | File | Private key for the deploy user |
| `DEPLOY_SSH_KNOWN_HOSTS` | File | Verified SSH host key |
| `PUBLIC_ORIGIN` | Variable | HTTPS origin provided to the frontend build |

Protect `main` when using protected deploy variables. The deployment jobs use strict SSH host-key checking, copy Compose or Swarm manifests and required configuration files to the VM, and use `CI_JOB_TOKEN` to pull the job's immutable image tag. Per-service deploy scripts use isolated Docker client configuration for concurrent registry logins where documented. Compose jobs wait for service health, and Swarm jobs report rollout task state.

The root [GitLab pipeline](../.gitlab-ci.yml) is the original messaging deploy entry point. The nested `.gitlab-ci.yml` files retain the independent repository pipelines and use each component as their working directory. Running a single GitLab pipeline for the complete monorepo would require orchestrating those jobs and adapting their build contexts and image names. GitHub can host the monorepo with this deployment record intact.

## Recreate the runtime configuration

1. Provision the VM and DNS. Run the bootstrap script, reconnect over SSH, and check that Docker Swarm is active and `sd-proxy` is an attachable overlay.
2. For each component, create `~/.local/share/sd/<component>/.env.production` from its `deploy/azure/env.example`. Set the file mode to `600` and replace all `REPLACE_*` entries. The old guides used a VM-local `sd-init-env` helper. The checked-in templates support manual setup.
3. Use distinct database passwords and align JWT and broker credentials across cooperating services. For Swarm, use unquoted `KEY=value` lines because the deploy script exports them before loading the stack manifest.
4. Update `PUBLIC_HOST`, `PUBLIC_ORIGIN`, `FRONTEND_BASE_URL`, `CORS_ALLOWED_ORIGINS`, and `APP_ALLOWED_ORIGINS` to match the new HTTPS hostname wherever the component defines them. Keep `COOKIE_SECURE=true`. If enabling Google sign-in, register the new `https://<host>/login/oauth2/code/google` callback and rebuild the frontend with the new origin.
5. Create the external PostgreSQL volumes named in the Swarm manifests (`docker volume create sd-monitoring-db-data` and `docker volume create sd-support-db-data`). Bring up messaging and the data stores before components that depend on them. Bring up Traefik once DNS points to the VM.
6. Inspect Compose containers by their `com.docker.compose.project` label and inspect Swarm services with `docker stack services`. Verify browser login, device assignment, measurements, and WebSocket delivery through the public origin.

The deploy templates include the original hostname as historical configuration. Keep secrets in the VM environment files and protected CI variables when adapting the deployment.
