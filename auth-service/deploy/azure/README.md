# Auth service Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup. See the [VM bootstrap script](bootstrap-ubuntu.sh).

Auth and its PostgreSQL database run in Compose. The VM bootstrap script initializes the shared Swarm overlay. The app binds only its health port to VM loopback. The Compose image variable is `AUTH_IMAGE`.

Copy [`env.example`](env.example) to `~/.local/share/sd/auth-service/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`compose.yaml`](compose.yaml).

The pipeline starts the `sd-auth` Compose project. Check health on the VM with `curl -fsS http://127.0.0.1:8083/actuator/health`.
