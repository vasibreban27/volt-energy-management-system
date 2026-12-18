#!/bin/sh
set -eu

: "${DEPLOY_HOST:?Set DEPLOY_HOST in GitLab CI/CD variables}"
: "${DEPLOY_USER:?Set DEPLOY_USER in GitLab CI/CD variables}"
: "${DEPLOY_SSH_PRIVATE_KEY:?Set DEPLOY_SSH_PRIVATE_KEY as a GitLab file variable}"
: "${DEPLOY_SSH_KNOWN_HOSTS:?Set DEPLOY_SSH_KNOWN_HOSTS as a GitLab file variable}"
: "${CI_JOB_TOKEN:?Missing GitLab job token}"
: "${CI_REGISTRY_IMAGE:?Missing GitLab registry image}"
: "${CI_COMMIT_SHA:?Missing GitLab commit SHA}"

install -d -m 700 "$HOME/.ssh"
cp "$DEPLOY_SSH_KNOWN_HOSTS" "$HOME/.ssh/known_hosts"
chmod 600 "$HOME/.ssh/known_hosts" "$DEPLOY_SSH_PRIVATE_KEY"

remote="${DEPLOY_USER}@${DEPLOY_HOST}"

# The VM user must have Docker access. The environment file is created once on
# the VM and is never copied from CI or committed to Git.
ssh -i "$DEPLOY_SSH_PRIVATE_KEY" -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$HOME/.ssh/known_hosts" -o IdentitiesOnly=yes "$remote" 'mkdir -p "$HOME/.local/share/sd/auth-service" && test -s "$HOME/.local/share/sd/auth-service/.env.production" && ! grep -q REPLACE_ "$HOME/.local/share/sd/auth-service/.env.production" && (docker network inspect sd-proxy >/dev/null 2>&1 || docker network create sd-proxy)'
scp -i "$DEPLOY_SSH_PRIVATE_KEY" -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$HOME/.ssh/known_hosts" -o IdentitiesOnly=yes deploy/azure/compose.yaml "$remote:.local/share/sd/auth-service/compose.yaml"

# GitLab's job token can pull only while this job is active. Each deploy logs
# in again; no long-lived registry credential is required on the VM.
printf '%s' "$CI_JOB_TOKEN" | ssh -i "$DEPLOY_SSH_PRIVATE_KEY" -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$HOME/.ssh/known_hosts" -o IdentitiesOnly=yes "$remote" 'docker login registry.gitlab.com -u gitlab-ci-token --password-stdin'

image="${CI_REGISTRY_IMAGE}:${CI_COMMIT_SHA}"
ssh -i "$DEPLOY_SSH_PRIVATE_KEY" -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$HOME/.ssh/known_hosts" -o IdentitiesOnly=yes "$remote" "cd \"\$HOME/.local/share/sd/auth-service\" && AUTH_IMAGE='$image' docker compose --env-file .env.production -f compose.yaml up -d --wait --no-build"
