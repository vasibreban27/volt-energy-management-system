# Simulator Azure deployment

This directory records the configuration used on the Azure VM. See the [deployment runbook](../../../docs/azure-deployment.md) for the network, GitLab variables, and VM setup.

Runs three Swarm tasks. `{{.Task.Slot}}` determines the partition owned by each simulator. Use the same instance count across the stack.

Copy [`env.example`](env.example) to `~/.local/share/sd/simulator/.env.production` on the VM, fill in the required values, and restrict file permissions to the deploy user. The [GitLab job](../../.gitlab-ci.yml) invokes [`deploy.sh`](deploy.sh) to apply [`stack.yaml`](stack.yaml).

Inspect `docker stack ps sd-simulator` and verify measurements arrive on the data broker.
