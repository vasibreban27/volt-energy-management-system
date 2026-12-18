# Messaging Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Deploys two public RabbitMQ images. The AMQP brokers are reachable from the shared overlay and neither management dashboard is published publicly.

Copy [`env.example`](env.example) to `~/.local/share/sd/messaging/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`compose.yaml`](compose.yaml).

Inspect `docker compose -p sd-messaging --env-file .env.production ps` from the service directory on the VM.
