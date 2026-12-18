# Frontend Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Deploys the commit-tagged Nginx image. The build job passes `PUBLIC_ORIGIN` as `VITE_GOOGLE_AUTH_BASE_URL`. Set the new origin before publishing an image for a new hostname.

Copy [`env.example`](env.example) to `~/.local/share/sd/frontend/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`compose.yaml`](compose.yaml).

Inspect `docker compose -p sd-frontend --env-file .env.production ps` from the service directory on the VM and open the application through Traefik.
