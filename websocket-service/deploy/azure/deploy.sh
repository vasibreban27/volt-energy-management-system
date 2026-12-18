#!/bin/sh
# Deploys this repository to the Azure VM. Runs in GitLab CI.
#   DEPLOY_MODE=compose (default): deploy/azure/compose.yaml with `docker compose up`.
#   DEPLOY_MODE=stack: deploy/azure/stack.yaml as a Docker Swarm stack with replicas.
# Secrets stay in ~/.local/share/sd/<service>/.env.production on the VM; they are
# never copied from CI or committed to Git.
set -eu

: "${DEPLOY_HOST:?Set DEPLOY_HOST in GitLab CI/CD variables}"
: "${DEPLOY_USER:?Set DEPLOY_USER in GitLab CI/CD variables}"
: "${DEPLOY_SSH_PRIVATE_KEY:?Set DEPLOY_SSH_PRIVATE_KEY as a GitLab file variable}"
: "${DEPLOY_SSH_KNOWN_HOSTS:?Set DEPLOY_SSH_KNOWN_HOSTS as a GitLab file variable}"
: "${DEPLOY_SERVICE:?Set DEPLOY_SERVICE in .gitlab-ci.yml}"
DEPLOY_USES_REGISTRY="${DEPLOY_USES_REGISTRY:-true}"
DEPLOY_MODE="${DEPLOY_MODE:-compose}"
case "$DEPLOY_MODE" in
  compose) deploy_file=compose.yaml ;;
  stack) deploy_file=stack.yaml ;;
  *) echo "DEPLOY_MODE must be compose or stack" >&2; exit 1 ;;
esac

install -d -m 700 "$HOME/.ssh"
cp "$DEPLOY_SSH_KNOWN_HOSTS" "$HOME/.ssh/known_hosts"
chmod 600 "$HOME/.ssh/known_hosts" "$DEPLOY_SSH_PRIVATE_KEY"

ssh_opts="-i $DEPLOY_SSH_PRIVATE_KEY -o StrictHostKeyChecking=yes -o UserKnownHostsFile=$HOME/.ssh/known_hosts -o IdentitiesOnly=yes"
remote="${DEPLOY_USER}@${DEPLOY_HOST}"
dir=".local/share/sd/${DEPLOY_SERVICE}"

# shellcheck disable=SC2086
run() { ssh $ssh_opts "$remote" "$@"; }

run "mkdir -p \"\$HOME/$dir\" && test -s \"\$HOME/$dir/.env.production\" && ! grep -q =REPLACE_ \"\$HOME/$dir/.env.production\"" || {
  echo "Missing or incomplete $dir/.env.production on the VM. Create it with sd-init-env (see deploy/azure/README.md)." >&2
  exit 1
}
# All services share the attachable overlay network sd-proxy: Swarm services and
# Compose containers resolve each other by service name through it.
run "test \"\$(docker info --format '{{.Swarm.LocalNodeState}}')\" = active && (docker network inspect sd-proxy >/dev/null 2>&1 || docker network create --driver overlay --attachable sd-proxy)" || {
  echo "Docker Swarm is not active on the VM. Run: docker swarm init --advertise-addr <private IP> (see deploy/azure/README.md)." >&2
  exit 1
}
# shellcheck disable=SC2086
scp $ssh_opts "${DEPLOY_DIR:-deploy/azure}/$deploy_file" "$remote:$dir/$deploy_file"
for extra in ${DEPLOY_EXTRA_FILES:-}; do
  # shellcheck disable=SC2086
  scp $ssh_opts "${DEPLOY_DIR:-deploy/azure}/$extra" "$remote:$dir/$extra"
done

# Each service logs in with its own Docker config directory. Deploy jobs of
# different repositories run at the same time on the VM; a shared
# ~/.docker/config.json would let one job overwrite or log out another job's
# registry token.
docker_config="\$HOME/.docker-ci/${DEPLOY_SERVICE}"
image=""
if [ "$DEPLOY_USES_REGISTRY" = true ]; then
  : "${CI_JOB_TOKEN:?Missing GitLab job token}"
  : "${CI_REGISTRY_IMAGE:?Missing GitLab registry image}"
  : "${CI_COMMIT_SHA:?Missing GitLab commit SHA}"
  image="${CI_REGISTRY_IMAGE}:${CI_COMMIT_SHA}"
  # The job token works only while this job runs; no long-lived credential stays on the VM.
  printf '%s' "$CI_JOB_TOKEN" | run "mkdir -p -m 700 \"$docker_config\" && DOCKER_CONFIG=\"$docker_config\" docker login registry.gitlab.com -u gitlab-ci-token --password-stdin"
fi

if [ "$DEPLOY_MODE" = stack ]; then
  # `docker stack deploy` reads no --env-file: export the values the stack file
  # interpolates (for example DB_PASSWORD) from .env.production, one line each, so
  # values with spaces stay intact. A Compose project of the same service (from
  # before the move to Swarm) is removed first; named volumes are kept.
  run "cd \"\$HOME/$dir\" && export DOCKER_CONFIG=\"$docker_config\" IMAGE='$image' && while IFS= read -r line || [ -n \"\$line\" ]; do case \"\$line\" in [A-Za-z_]*=*) export \"\$line\" ;; esac; done < .env.production && { docker compose -p 'sd-${DEPLOY_SERVICE}' down --remove-orphans >/dev/null 2>&1 || true; } && timeout 600 docker stack deploy --with-registry-auth --prune --detach=false -c stack.yaml 'sd-${DEPLOY_SERVICE}'; status=\$?; docker logout registry.gitlab.com >/dev/null 2>&1; docker stack ps --filter desired-state=running --format 'table {{.Name}}\t{{.CurrentState}}\t{{.Error}}' 'sd-${DEPLOY_SERVICE}'; exit \$status"
else
  run "cd \"\$HOME/$dir\" && export DOCKER_CONFIG=\"$docker_config\" IMAGE='$image' && docker compose -p 'sd-${DEPLOY_SERVICE}' --env-file .env.production -f compose.yaml up -d --wait --wait-timeout 420 --no-build --remove-orphans; status=\$?; docker logout registry.gitlab.com >/dev/null 2>&1; docker compose -p 'sd-${DEPLOY_SERVICE}' --env-file .env.production -f compose.yaml ps; exit \$status"
fi
