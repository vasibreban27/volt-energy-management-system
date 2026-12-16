#!/bin/sh
set -eu

if [ "$(id -u)" -ne 0 ]; then
  echo 'Run this script with sudo.' >&2
  exit 1
fi

deploy_user="${1:?Pass the VM SSH username, for example azureuser}"
id "$deploy_user" >/dev/null

apt-get update
DEBIAN_FRONTEND=noninteractive apt-get install -y ca-certificates curl openssl
install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc

. /etc/os-release
cat > /etc/apt/sources.list.d/docker.sources <<EOF
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: ${UBUNTU_CODENAME:-$VERSION_CODENAME}
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc
EOF

apt-get update
DEBIAN_FRONTEND=noninteractive apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
systemctl enable --now docker
usermod -aG docker "$deploy_user"

deploy_home="$(getent passwd "$deploy_user" | cut -d: -f6)"
install -d -m 755 -o "$deploy_user" -g "$deploy_user" "$deploy_home/.local" "$deploy_home/.local/share" "$deploy_home/.local/share/sd"
install -d -m 700 -o "$deploy_user" -g "$deploy_user" "$deploy_home/.local/share/sd/auth-service"

echo 'Docker is installed. Log out and reconnect before using docker without sudo.'
