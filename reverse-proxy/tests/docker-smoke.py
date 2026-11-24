"""Verify the complete Compose model on temporary volumes and unused ports."""

import argparse
import base64
import json
import os
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import tempfile
import uuid
import urllib.request

from smoke import ROOT, command, free_port, verify_flow, bootstrap_admin
from account_deletion import verify_deletion


def cleanup(compose, compose_file, prefix, resources):
    assert prefix.startswith("sd-docker-test-")
    if compose_file.exists():
        subprocess.run([*compose, "down", "--timeout", "5"],
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    # A partial Compose shutdown must not leave test databases running.
    containers = command("docker", "ps", "-aq", "--filter", "label=com.docker.compose.project=" + prefix).split()
    if containers:
        for container in containers:
            name = command("docker", "inspect", "--format", "{{.Name}}", container).lstrip("/")
            assert name.startswith(prefix + "-")
        command("docker", "rm", "-f", *containers)
    for kind, name in reversed(resources):
        assert kind in ("network", "volume")
        assert name.startswith(prefix + "-")
        existing = command("docker", kind, "ls", "--format", "{{.Name}}")
        if name in existing.splitlines():
            command("docker", kind, "rm", name)
    compose_file.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--browser", action="store_true")
    parser.add_argument("--browser-only", action="store_true")
    options = parser.parse_args()
    model = json.loads(command("docker", "compose", "-f", str(ROOT / "reverse-proxy/compose.yaml"),
                               "config", "--format", "json"))
    prefix = "sd-docker-test-" + uuid.uuid4().hex[:10]
    temporary = Path(tempfile.mkdtemp(prefix=prefix + "-"))
    model["name"] = prefix
    resources = []
    compose_file = temporary / "compose.json"
    compose = ["docker", "compose", "-f", str(compose_file), "-p", prefix]
    gateway_port = free_port()
    origin = f"http://localhost:{gateway_port}"
    jwt_secret = base64.b64encode(secrets.token_bytes(32)).decode()
    db_password = secrets.token_urlsafe(24)
    try:
        for key, network in model["networks"].items():
            name = prefix + "-" + key
            args = ["docker", "network", "create", "--label", "sd.verification=docker-smoke"]
            if network.get("internal"):
                args.append("--internal")
            command(*args, name)
            resources.append(("network", name))
            model["networks"][key] = {"external": True, "name": name}
        for key in model["volumes"]:
            name = prefix + "-" + key
            command("docker", "volume", "create", "--label", "sd.verification=docker-smoke", name)
            resources.append(("volume", name))
            model["volumes"][key] = {"external": True, "name": name}
        for name, service in model["services"].items():
            service.pop("container_name", None)
            for port in service.get("ports", []):
                port["published"] = str(gateway_port if name == "reverse-proxy" and port["target"] == 80 else free_port())
            for volume in service.get("volumes", []):
                if volume["type"] == "bind" and volume["target"] == "/app/logs":
                    logs = temporary / name
                    logs.mkdir()
                    volume["source"] = str(logs)
            environment = service.get("environment", {})
            if name.endswith("-db"):
                environment.update(POSTGRES_USER="verification", POSTGRES_PASSWORD=db_password)
            if name.endswith("-service"):
                environment.update(JWT_SECRET=jwt_secret, COOKIE_SECURE="false", SPRING_PROFILES_ACTIVE="dev",
                                   DB_USERNAME="verification", DB_PASSWORD=db_password, POSTGRES_USER="verification",
                                   POSTGRES_PASSWORD=db_password, CORS_ALLOWED_ORIGINS=origin, FRONTEND_BASE_URL=origin)
                environment.pop("GOOGLE_CLIENT_ID", None)
                environment.pop("GOOGLE_CLIENT_SECRET", None)
                if name == "auth-service":
                    environment.update(ACCOUNT_DELETION_POLL_INTERVAL="500ms", ACCOUNT_DELETION_RETRY_DELAY="1s",
                                       ACCOUNT_DELETION_MAX_RETRY_DELAY="2s")
                if name in {"user-service", "device-service", "monitoring-service"}:
                    environment["SPRING_PROFILES_ACTIVE"] = "dev,messaging"
        compose_file.write_text(json.dumps(model), encoding="utf-8")
        with (temporary / "startup.log").open("w", encoding="utf-8") as log:
            subprocess.run([*compose, "up", "-d", "--no-build", "--wait", "--wait-timeout", "300"],
                           check=True, stdout=log, stderr=subprocess.STDOUT)
        print(f"All {len(model['services'])} containers are running on isolated networks and volumes.", flush=True)
        user_db = command(*compose, "ps", "-q", "user-db")
        device_port = next(p["published"] for p in model["services"]["device-service"]["ports"] if p["target"] == 8082)
        database_name = model["services"]["user-db"]["environment"]["POSTGRES_DB"]
        if options.browser_only:
            bootstrap_admin(origin, user_db, "verification", database_name)
        else:
            verify_flow(origin, user_db, "verification", database_name, f"http://localhost:{device_port}")
            verify_deletion(origin, compose, model)
        for path in ["/login", "/register", "/admin/users", "/devices"]:
            response = urllib.request.urlopen(origin + path, timeout=10)
            html = response.read().decode()
            assert response.status == 200 and '<div id="root">' in html, "SPA route failed: " + path
        for asset in re.findall(r'(?:src|href)="(/assets/[^"]+)"', html):
            assert urllib.request.urlopen(origin + asset, timeout=10).status == 200
        print("Built frontend, assets and SPA routes are served through Traefik.", flush=True)
        if options.browser or options.browser_only:
            environment = {**os.environ, "EMS_BASE_URL": origin,
                           "EMS_SCREENSHOT_PATH": str(temporary / "client-devices.png")}
            subprocess.run([shutil.which("node") or "node", str(ROOT / "reverse-proxy/tests/docker-browser.mjs")],
                           env=environment, check=True)
        print("Docker verification passed.", flush=True)
    except BaseException:
        with (temporary / "containers.log").open("w", encoding="utf-8") as log:
            subprocess.run([*compose, "logs", "--no-color", "--tail", "100"], stdout=log, stderr=subprocess.STDOUT)
        print("Verification logs:", temporary, flush=True)
        raise
    finally:
        cleanup(compose, compose_file, prefix, resources)


if __name__ == "__main__":
    main()
