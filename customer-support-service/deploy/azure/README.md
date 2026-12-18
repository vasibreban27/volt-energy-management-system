# Customer support service Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Runs customer support and its PostgreSQL database as a Swarm stack. Use the public gateway origin, shared JWT settings, and data broker credentials. Gemini is optional.

Copy [`env.example`](env.example) to `~/.local/share/sd/customer-support-service/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`stack.yaml`](stack.yaml).

Inspect `docker stack services sd-customer-support-service` and verify the rule and live chat flows through Traefik.
