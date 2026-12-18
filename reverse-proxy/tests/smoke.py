"""Exercise the real services and Traefik using disposable PostgreSQL databases."""

import http.cookiejar
import json
import os
from pathlib import Path
import secrets
import socket
import subprocess
import tempfile
import time
import urllib.error
import urllib.request
import uuid


ROOT = Path(__file__).resolve().parents[2]


def command(*args):
    return subprocess.check_output(args, text=True, stderr=subprocess.STDOUT).strip()


def free_port():
    with socket.socket() as connection:
        connection.bind(("", 0))
        return connection.getsockname()[1]


def wait_until(check, description, seconds=120):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        try:
            if check():
                return
        except (OSError, subprocess.CalledProcessError, urllib.error.URLError):
            pass
        time.sleep(0.5)
    raise AssertionError("Timed out: " + description)


class Session:
    def __init__(self, origin):
        self.origin = origin
        self.cookies = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cookies))

    def send(self, method, path, body=None, expected=200, headers=None, origin=None):
        headers = {"Content-Type": "application/json", **(headers or {})}
        request = urllib.request.Request(
            (origin or self.origin) + path,
            data=json.dumps(body).encode() if body is not None else None,
            headers=headers,
            method=method,
        )
        try:
            response = self.opener.open(request, timeout=30)
        except urllib.error.HTTPError as error:
            response = error
        data = response.read().decode()
        assert response.status == expected, f"{method} {path}: expected {expected}, got {response.status}: {data}"
        if not data:
            return None
        return json.loads(data) if response.headers.get_content_type() == "application/json" else data

    def api(self, method, path, body=None, expected=200):
        headers = {}
        if method in ("POST", "PUT", "DELETE"):
            csrf = self.send("GET", "/api/auth/csrf")
            headers[csrf["headerName"]] = csrf["token"]
        return self.send(method, path, body, expected, headers)


def bootstrap_admin(origin, database_container, database_user, database_name):
    anonymous = Session(origin)
    account = {"username": "smoke-admin", "firstName": "Smoke", "lastName": "Admin",
               "email": "smoke-admin@example.ro", "password": "SmokePassword123!"}
    admin_profile = anonymous.api("POST", "/api/auth/register", account, 201)
    command("docker", "exec", database_container, "psql", "-U", database_user, "-d", database_name, "-v", "ON_ERROR_STOP=1",
            "-c", "UPDATE users SET role='ADMIN' WHERE id='" + admin_profile["id"] + "'")
    return account, admin_profile


def verify_flow(origin, database_container, database_user, database_name, direct_device_origin):
    anonymous = Session(origin)
    wait_until(lambda: urllib.request.urlopen(origin + "/api/auth/csrf", timeout=2).status == 200, "Traefik routing")
    anonymous.send("GET", "/api/devices", expected=401)
    anonymous.send("GET", "/api/auth/authorize", expected=404)
    anonymous.send("GET", "/api/devices", expected=401,
                   headers={"X-Forwarded-Uri": "/api/auth/csrf", "X-Forwarded-Method": "GET", "X-User-Role": "ADMIN"})
    account, admin_profile = bootstrap_admin(origin, database_container, database_user, database_name)
    admin = Session(origin)
    assert admin.api("POST", "/api/auth/login", account)["user"]["role"] == "ADMIN"
    new_account = {**account, "username": "created-client", "email": "created-client@example.ro", "role": "CLIENT"}
    created = admin.api("POST", "/api/auth/admin/users", new_account, 201)
    assert "password" not in created and "passwordHash" not in created and created["createdAt"]
    assert admin.send("GET", "/api/auth/me")["id"] == admin_profile["id"]
    conflict = admin.api("POST", "/api/auth/admin/users", {**new_account, "username": "another-client"}, 409)
    assert "email" in conflict["errors"]
    admin.api("POST", "/api/auth/admin/users", {**new_account, "username": "invalid-client",
              "email": "invalid@example.ro", "password": "short"}, 400)
    client = Session(origin)
    assert client.api("POST", "/api/auth/login", new_account)["user"]["id"] == created["id"]
    print("Admin-created account logs in; duplicate email stays 409; admin session is preserved.", flush=True)

    body = {"name": "Smoke meter", "description": None, "address": None, "maxConsumption": 12.5}
    owned = admin.api("POST", "/api/devices", body, 201)
    foreign = admin.api("POST", "/api/devices", body, 201)
    admin.api("PUT", f"/api/devices/{owned['id']}/user", {"userId": created["id"]})
    listing = client.send("GET", "/api/devices")
    assert listing["totalElements"] == 1 and listing["content"][0]["id"] == owned["id"]
    client.send("GET", "/api/users", expected=403)
    client.send("GET", "/api/users", expected=403,
                headers={"X-Forwarded-Uri": "/api/devices", "X-Forwarded-Method": "GET", "X-User-Role": "ADMIN"})
    anonymous.send("GET", "/api/users/me", expected=401)
    assert client.send("GET", "/api/users/me")["id"] == created["id"]
    personal = {"username": "updated-client", "firstName": "Updated", "lastName": "Client",
                "email": "updated-client@example.ro"}
    client.send("PUT", "/api/users/me", personal, 403)
    updated = client.api("PUT", "/api/users/me", {**personal, "role": "ADMIN", "id": admin_profile["id"]})
    assert updated["id"] == created["id"] and updated["role"] == "CLIENT"
    assert client.send("GET", "/api/auth/me")["username"] == personal["username"]
    client.api("PUT", "/api/users/me", {**personal, "email": account["email"]}, 409)
    client.api("PUT", f"/api/users/{created['id']}", {**personal, "role": "ADMIN"}, 403)
    renamed = Session(origin)
    assert renamed.api("POST", "/api/auth/login", {"username": personal["username"],
                       "password": account["password"]})["user"]["id"] == created["id"]
    renamed.api("POST", "/api/auth/logout", expected=204)
    print("Own-profile updates preserve identity and role, report conflicts and keep password login working.", flush=True)
    client.api("POST", "/api/auth/admin/users", new_account, 403)
    client.api("POST", "/api/devices", body, 403)
    client.api("DELETE", f"/api/devices/{owned['id']}", expected=403)
    client.api("PUT", f"/api/devices/{owned['id']}/user", {"userId": admin_profile["id"]}, 403)
    client.send("GET", f"/api/devices?userId={admin_profile['id']}", expected=403)
    client.send("GET", f"/api/devices/{foreign['id']}", expected=404)
    client.api("PUT", f"/api/devices/{foreign['id']}", body, 404)
    direct = direct_device_origin
    anonymous.send("GET", "/api/devices", expected=401, origin=direct)
    client.send("GET", f"/api/devices/{foreign['id']}", expected=404, origin=direct)
    client.send("GET", f"/api/devices?userId={admin_profile['id']}", expected=403, origin=direct)
    client.send("PUT", f"/api/devices/{owned['id']}", body, 403, origin=direct)
    client.api("PUT", f"/api/devices/{owned['id']}", {**body, "name": "Client updated"})
    admin.api("PUT", f"/api/devices/{owned['id']}/user", {"userId": admin_profile["id"]})
    client.api("PUT", f"/api/devices/{owned['id']}", body, 404)
    assert client.send("GET", "/api/devices")["totalElements"] == 0
    print("Gateway and direct API enforce roles, ownership and cookie CSRF, including reassignment.", flush=True)

    access = next(cookie for cookie in client.cookies if cookie.name == "access_token")
    access.value = "invalid"
    client.send("GET", "/api/devices", expected=401)
    client.api("POST", "/api/auth/refresh")
    client.send("GET", "/api/devices")
    client.api("POST", "/api/auth/logout", expected=204)
    client.send("GET", "/api/devices", expected=401)
    print("Refresh and logout work through ForwardAuth. Smoke verification passed.", flush=True)


def main():
    java = Path(os.environ["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java")
    jars = {}
    for module in ("user-service", "auth-service", "device-service"):
        candidates = list((ROOT / module / "target").glob("*-SNAPSHOT.jar"))
        assert len(candidates) == 1, f"Build {module} first: mvnw -DskipTests package"
        jars[module] = candidates[0]
    logs = Path(tempfile.mkdtemp(prefix="sd-security-smoke-"))
    containers, processes, streams = [], [], []
    suffix = uuid.uuid4().hex[:10]
    password = secrets.token_urlsafe(20)
    try:
        postgres = command("docker", "run", "-d", "--rm", "--name", "sd-smoke-db-" + suffix,
                           "--label", "sd.verification=smoke", "-p", "127.0.0.1::5432",
                           "-e", "POSTGRES_USER=verification", "-e", "POSTGRES_PASSWORD=" + password,
                           "-e", "POSTGRES_DB=users", "postgres:17")
        containers.append(postgres)
        wait_until(lambda: "accepting connections" in command("docker", "exec", postgres,
                   "pg_isready", "-h", "127.0.0.1", "-U", "verification", "-d", "users"), "PostgreSQL")
        for database in ("auth", "devices"):
            command("docker", "exec", postgres, "psql", "-U", "verification", "-d", "users",
                    "-v", "ON_ERROR_STOP=1", "-c", "CREATE DATABASE " + database)
        db_port = command("docker", "port", postgres, "5432/tcp").split(":")[-1]
        ports = {name: free_port() for name in jars}
        common = {
            **os.environ,
            "SPRING_PROFILES_ACTIVE": "smoke", "APP_ENVIRONMENT": "smoke",
            # auth-service signs with a temporary RSA key; the others read its public key from the JWKS endpoint.
            "JWT_ISSUER": "auth-service",
            "JWT_ACCESS_TOKEN_TTL": "15m", "JWT_REFRESH_TOKEN_TTL": "7d", "COOKIE_SECURE": "false",
            "CORS_ALLOWED_ORIGINS": "http://localhost:5173", "DB_USERNAME": "verification", "DB_PASSWORD": password,
            "USER_SERVICE_BASE_URL": f"http://localhost:{ports['user-service']}",
            "DEVICE_SERVICE_BASE_URL": f"http://localhost:{ports['device-service']}",
            "USER_SERVICE_URL": f"http://localhost:{ports['user-service']}",
            "JWT_JWKS_URI": f"http://localhost:{ports['auth-service']}/.well-known/jwks.json",
            "LOG_FILE_PATH": str(logs), "LOG_ARCHIVE_PATH": str(logs / "archive"),
            "APP_LOGGING_FILEPATH": str(logs), "APP_LOGGING_ARCHIVEPATH": str(logs / "archive"),
        }
        for module, database in (("user-service", "users"), ("auth-service", "auth"), ("device-service", "devices")):
            stream = (logs / (module + "-console.log")).open("w", encoding="utf-8")
            streams.append(stream)
            environment = {**common, "SERVER_PORT": str(ports[module]),
                           "DB_URL": f"jdbc:postgresql://localhost:{db_port}/{database}"}
            processes.append(subprocess.Popen([str(java), "-Xmx256m", "-jar", str(jars[module])],
                             env=environment, cwd=logs, stdout=stream, stderr=subprocess.STDOUT,
                             creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0))
            wait_until(lambda: urllib.request.urlopen(f"http://localhost:{ports[module]}/actuator/health", timeout=2).status == 200,
                       module, seconds=180)
        print("Real services started with disposable databases.", flush=True)
        gateway_port = free_port()
        gateway = command("docker", "run", "-d", "--rm", "--name", "sd-smoke-gateway-" + suffix,
                          "--label", "sd.verification=smoke", "-p", f"127.0.0.1:{gateway_port}:80",
                          "-e", f"AUTH_SERVICE_URL=http://host.docker.internal:{ports['auth-service']}",
                          "-e", f"USER_SERVICE_URL=http://host.docker.internal:{ports['user-service']}",
                          "-e", f"DEVICE_SERVICE_URL=http://host.docker.internal:{ports['device-service']}",
                          "--mount", f"type=bind,source={ROOT / 'reverse-proxy/config/dynamic.yaml'},target=/etc/traefik/dynamic.yaml,readonly",
                          "traefik:v3.6", "--entrypoints.web.address=:80", "--providers.file.filename=/etc/traefik/dynamic.yaml")
        containers.append(gateway)
        origin = f"http://localhost:{gateway_port}"
        verify_flow(origin, postgres, "verification", "users", f"http://localhost:{ports['device-service']}")
    except BaseException:
        print("Verification logs:", logs, flush=True)
        raise
    finally:
        for process in processes:
            process.terminate()
        for process in processes:
            try:
                process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
        for stream in streams:
            stream.close()
        for container in reversed(containers):
            subprocess.run(["docker", "rm", "-f", container], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


if __name__ == "__main__":
    main()
