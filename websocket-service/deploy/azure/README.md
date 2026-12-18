# WebSocket service Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Runs one Swarm task for alerts and support reply delivery. Use the shared JWT settings and data broker credentials. Add the public gateway origin to `APP_ALLOWED_ORIGINS`.

Copy [`env.example`](env.example) to `~/.local/share/sd/websocket-service/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`stack.yaml`](stack.yaml).

Inspect `docker stack services sd-websocket-service` and verify the `/ws/alerts` and `/ws/support` upgrades through Traefik.
