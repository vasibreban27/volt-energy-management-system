# Monitoring service Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Runs three Swarm tasks with a shared PostgreSQL database. `{{.Task.Slot}}` selects the matching `ingest.monitoring.<slot>` queue. Match the replica count with the measurement router.

Copy [`env.example`](env.example) to `~/.local/share/sd/monitoring-service/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`stack.yaml`](stack.yaml).

Inspect `docker stack services sd-monitoring-service` and check `X-Monitoring-Replica` on responses through the gateway.
