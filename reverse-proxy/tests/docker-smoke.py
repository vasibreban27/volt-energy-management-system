"""Verify the complete Compose model on temporary volumes and unused ports."""

import argparse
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

from smoke import ROOT, command, free_port, verify_flow, bootstrap_admin, wait_until
from account_deletion import verify_deletion


def generate_rsa_key():
    """Returns a Base64 PKCS#8 RSA key generated with Node.js, or None (auth-service then uses a temporary key)."""
    node = shutil.which("node")
    if not node:
        return None
    script = ("const {generateKeyPairSync}=require('crypto');"
              "process.stdout.write(generateKeyPairSync('rsa',{modulusLength:2048})"
              ".privateKey.export({type:'pkcs8',format:'der'}).toString('base64'))")
    return subprocess.run([node, "-e", script], check=True, capture_output=True, text=True).stdout.strip()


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
    parser.add_argument("--alerts-only", action="store_true",
                        help="Exercise the real monitoring -> RabbitMQ -> WebSocket -> browser alert path")
    parser.add_argument("--keep-on-failure", action="store_true",
                        help="Keep the isolated environment for debugging a failed verification")
    options = parser.parse_args()
    model = json.loads(command("docker", "compose", "-f", str(ROOT / "reverse-proxy/compose.yaml"),
                               "config", "--format", "json"))
    if options.alerts_only:
        needed = {"monitoring-db", "data-rabbitmq", "sync-rabbitmq", "load-balancing-service",
                  "monitoring-service", "monitoring-2", "monitoring-3", "websocket-service",
                  "frontend", "reverse-proxy"}
        model["services"] = {name: service for name, service in model["services"].items() if name in needed}
        model["services"]["reverse-proxy"]["depends_on"] = {
            name: dependency for name, dependency in model["services"]["reverse-proxy"]["depends_on"].items()
            if name in needed
        }
    prefix = "sd-docker-test-" + uuid.uuid4().hex[:10]
    temporary = Path(tempfile.mkdtemp(prefix=prefix + "-"))
    model["name"] = prefix
    resources = []
    success = False
    compose_file = temporary / "compose.json"
    compose = ["docker", "compose", "-f", str(compose_file), "-p", prefix]
    gateway_port = free_port()
    origin = f"http://localhost:{gateway_port}"
    # auth-service signs with this RSA key; the other services read its public key from the JWKS endpoint.
    jwt_private_key = generate_rsa_key()
    db_password = secrets.token_urlsafe(24)
    try:
        if options.alerts_only:
            proxy_config = temporary / "dynamic.yaml"
            proxy_config.write_text((ROOT / "reverse-proxy/config/dynamic.yaml").read_text(encoding="utf-8")
                                    .replace("      middlewares: [authorize]\n", ""), encoding="utf-8")
            for mount in model["services"]["reverse-proxy"]["volumes"]:
                if mount["type"] == "bind" and mount["target"] == "/etc/traefik/dynamic.yaml":
                    mount["source"] = str(proxy_config)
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
            if name.endswith("-service") or name in {"monitoring-2", "monitoring-3"}:
                environment.pop("JWT_SECRET", None)
                environment.update(JWT_JWKS_URI="http://auth-service:8083/.well-known/jwks.json",
                                   COOKIE_SECURE="false", SPRING_PROFILES_ACTIVE="dev",
                                   DB_USERNAME="verification", DB_PASSWORD=db_password, POSTGRES_USER="verification",
                                   POSTGRES_PASSWORD=db_password, CORS_ALLOWED_ORIGINS=origin, FRONTEND_BASE_URL=origin)
                environment.pop("GOOGLE_CLIENT_ID", None)
                environment.pop("GOOGLE_CLIENT_SECRET", None)
                if name == "auth-service":
                    environment.pop("JWT_JWKS_URI", None)
                    environment.update(JWT_PRIVATE_KEY=jwt_private_key or "")
                    environment.update(ACCOUNT_DELETION_POLL_INTERVAL="500ms", ACCOUNT_DELETION_RETRY_DELAY="1s",
                                       ACCOUNT_DELETION_MAX_RETRY_DELAY="2s")
                if name in {"user-service", "device-service", "monitoring-service", "monitoring-2", "monitoring-3"}:
                    environment["SPRING_PROFILES_ACTIVE"] = "dev,messaging"
                if name == "customer-support-service":
                    environment["SPRING_PROFILES_ACTIVE"] = "messaging"
                    environment["APP_ALLOWED_ORIGINS"] = origin
                if name == "websocket-service":
                    environment["APP_ALLOWED_ORIGINS"] = origin
        compose_file.write_text(json.dumps(model), encoding="utf-8")
        stages = ([
            ["monitoring-db", "data-rabbitmq", "sync-rabbitmq"],
            ["load-balancing-service"], ["monitoring-service", "monitoring-2", "monitoring-3"],
            ["websocket-service"], ["frontend"], ["reverse-proxy"],
        ] if options.alerts_only else [
            ["auth-db", "user-db", "device-db", "monitoring-db", "support-db", "data-rabbitmq", "sync-rabbitmq"],
            ["auth-service"], ["device-service"], ["user-service"],
            ["load-balancing-service"], ["monitoring-service", "monitoring-2", "monitoring-3"],
            ["websocket-service"], ["customer-support-service"],
            ["frontend"], ["simulator", "simulator-2", "simulator-3"], ["reverse-proxy"],
        ])
        with (temporary / "startup.log").open("w", encoding="utf-8") as log:
            for stage in stages:
                subprocess.run([*compose, "up", "-d", "--no-build", *stage],
                               check=True, stdout=log, stderr=subprocess.STDOUT)
                for service in stage:
                    container = command(*compose, "ps", "-q", service)
                    wait_until(lambda: command("docker", "inspect", "--format",
                                               "{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}",
                               container) in {"healthy", "running"}, service + " health", seconds=600)
        print(f"All {len(model['services'])} containers are running on isolated networks and volumes.", flush=True)
        wait_until(lambda: urllib.request.urlopen(origin + ("/" if options.alerts_only else "/api/auth/csrf"),
                                                  timeout=3).status == 200, "Traefik route", seconds=120)
        if options.alerts_only:
            user_id, device_id = str(uuid.uuid4()), str(uuid.uuid4())
            monitoring_db = command(*compose, "ps", "-q", "monitoring-db")
            monitoring_database = model["services"]["monitoring-db"]["environment"]["POSTGRES_DB"]
            command("docker", "exec", monitoring_db, "psql", "-U", "verification", "-d", monitoring_database,
                    "-v", "ON_ERROR_STOP=1", "-c", "INSERT INTO monitored_devices "
                    f"(id,name,max_consumption,user_id,active,last_event_id) VALUES "
                    f"('{device_id}','Alert test meter',0.5,'{user_id}',TRUE,1)")
        else:
            user_db = command(*compose, "ps", "-q", "user-db")
            device_port = next(p["published"] for p in model["services"]["device-service"]["ports"] if p["target"] == 8082)
            database_name = model["services"]["user-db"]["environment"]["POSTGRES_DB"]
        if options.browser_only:
            bootstrap_admin(origin, user_db, "verification", database_name)
        elif not options.alerts_only:
            verify_flow(origin, user_db, "verification", database_name, f"http://localhost:{device_port}")
            verify_deletion(origin, compose, model)
        for path in ["/login", "/register", "/admin/users", "/devices"]:
            response = urllib.request.urlopen(origin + path, timeout=10)
            html = response.read().decode()
            assert response.status == 200 and '<div id="root">' in html, "SPA route failed: " + path
        for asset in re.findall(r'(?:src|href)="(/assets/[^"]+)"', html):
            assert urllib.request.urlopen(origin + asset, timeout=10).status == 200
        print("Built frontend, assets and SPA routes are served through Traefik.", flush=True)
        if options.alerts_only:
            broker_port = next(p["published"] for p in model["services"]["data-rabbitmq"]["ports"]
                               if p["target"] == 15672)
            broker = model["services"]["data-rabbitmq"]["environment"]
            environment = {**os.environ, "EMS_BASE_URL": origin,
                           "EMS_BROKER_URL": f"http://localhost:{broker_port}",
                           "EMS_RABBIT_USER": broker["RABBITMQ_DEFAULT_USER"],
                           "EMS_RABBIT_PASSWORD": broker["RABBITMQ_DEFAULT_PASS"],
                           "EMS_TEST_USER_ID": user_id, "EMS_TEST_DEVICE_ID": device_id,
                           "EMS_TEST_JWT_PRIVATE_KEY": jwt_private_key,
                           "EMS_TEST_JWT_ISSUER": model["services"]["monitoring-service"]["environment"]["JWT_ISSUER"]}
            subprocess.run([shutil.which("node") or "node", str(ROOT / "reverse-proxy/tests/docker-alert-browser.mjs")],
                           env=environment, check=True)
        elif options.browser or options.browser_only:
            environment = {**os.environ, "EMS_BASE_URL": origin,
                           "EMS_SCREENSHOT_PATH": str(temporary / "client-devices.png")}
            subprocess.run([shutil.which("node") or "node", str(ROOT / "reverse-proxy/tests/docker-browser.mjs")],
                           env=environment, check=True)
        print("Docker verification passed.", flush=True)
        success = True
    except BaseException:
        with (temporary / "containers.log").open("w", encoding="utf-8") as log:
            subprocess.run([*compose, "logs", "--no-color", "--tail", "100"], stdout=log, stderr=subprocess.STDOUT)
        print("Verification logs:", temporary, flush=True)
        raise
    finally:
        if success or not options.keep_on_failure:
            cleanup(compose, compose_file, prefix, resources)


if __name__ == "__main__":
    main()
