# Device service Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Runs the device API and its PostgreSQL database. Set the internal user-service address, shared JWT settings, and synchronization broker credentials.

Copy [`env.example`](env.example) to `~/.local/share/sd/device-service/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`compose.yaml`](compose.yaml).

Inspect `docker compose -p sd-device-service --env-file .env.production ps` from the service directory on the VM.
