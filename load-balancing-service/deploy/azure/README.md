# Load-balancing service Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Runs one Swarm task for the central readings queue. Configure the number of monitoring queues to match the monitoring task count.

Copy [`env.example`](env.example) to `~/.local/share/sd/load-balancing-service/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`stack.yaml`](stack.yaml).

Inspect `docker stack services sd-load-balancing-service` and confirm ingress and partition queue activity on the data broker.
