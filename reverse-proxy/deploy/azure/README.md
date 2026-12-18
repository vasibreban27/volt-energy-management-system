# Reverse proxy Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Runs Traefik with the [production routing configuration](dynamic.yaml). It redirects HTTP to HTTPS, uses a Let's Encrypt HTTP challenge for `PUBLIC_HOST`, and persists certificate state. Monitoring HTTP uses the Swarm service's virtual IP.

Copy [`env.example`](env.example) to `~/.local/share/sd/reverse-proxy/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`compose.yaml`](compose.yaml).

Inspect `docker compose -p sd-reverse-proxy --env-file .env.production ps` from the VM service directory, then open the HTTPS application and verify the certificate and WebSocket upgrades.
