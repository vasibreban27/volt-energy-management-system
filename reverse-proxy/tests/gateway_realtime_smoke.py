"""Read-only smoke check for authenticated support and WebSocket gateway routes.

Run with the main Compose stack up. Uses an existing client profile and never
prints the JWT or configured secrets.
"""

import base64
import argparse
import hashlib
import hmac
import json
import os
from pathlib import Path
import socket
import subprocess
import time
import urllib.error
import urllib.request


ROOT = Path(__file__).resolve().parents[1]
COMPOSE = ["docker", "compose", "--project-directory", str(ROOT), "-f", str(ROOT / "compose.yaml")]


def command(*args):
    return subprocess.check_output(args, text=True).strip()


def token_for_existing_client(model):
    db = model["services"]["user-db"]["environment"]
    container = command(*COMPOSE, "ps", "-q", "user-db")
    if not container:
        raise RuntimeError("user-db is not running")
    user_id = command("docker", "exec", container, "psql", "-U", db["POSTGRES_USER"],
                      "-d", db["POSTGRES_DB"], "-tA", "-c",
                      "SELECT id FROM users WHERE role = 'CLIENT' LIMIT 1")
    if not user_id:
        raise RuntimeError("Register a client account before running this check")
    config = model["services"]["customer-support-service"]["environment"]
    now = int(time.time())
    header = {"alg": "HS256", "typ": "JWT"}
    payload = {"sub": user_id, "role": "CLIENT", "token_type": "access",
               "iss": config["JWT_ISSUER"], "iat": now, "exp": now + 3600}

    def encoded(value):
        raw = json.dumps(value, separators=(",", ":")).encode()
        return base64.urlsafe_b64encode(raw).rstrip(b"=")

    signed = encoded(header) + b"." + encoded(payload)
    secret = base64.b64decode(config["JWT_SECRET"])
    signature = base64.urlsafe_b64encode(hmac.new(secret, signed, hashlib.sha256).digest()).rstrip(b"=")
    return (signed + b"." + signature).decode()


def http_status(url, token):
    request = urllib.request.Request(url, headers={"Cookie": "access_token=" + token})
    try:
        with urllib.request.urlopen(request, timeout=15) as response:
            return response.status
    except urllib.error.HTTPError as error:
        return error.code


def websocket_status(path, token):
    key = base64.b64encode(os.urandom(16)).decode()
    request = (f"GET {path} HTTP/1.1\r\nHost: localhost:8000\r\n"
               "Upgrade: websocket\r\nConnection: Upgrade\r\n"
               f"Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n"
               "Origin: http://localhost:8000\r\n"
               f"Cookie: access_token={token}\r\n\r\n").encode()
    with socket.create_connection(("127.0.0.1", 8000), timeout=30) as connection:
        connection.settimeout(30)
        connection.sendall(request)
        response = connection.recv(4096)
    return response.split(b"\r\n", 1)[0].decode(errors="replace")


def websocket_backend_status(path, token):
    container = command(*COMPOSE, "ps", "-q", "customer-support-service")
    if path == "/ws/chat":
        target = "http://127.0.0.1:8086" + path
    else:
        target = "http://websocket-service:8085" + path
    request = ["docker", "exec", container, "curl", "--silent", "--include",
               "--http1.1", "--max-time", "8", "--header", "Upgrade: websocket",
               "--header", "Connection: Upgrade",
               "--header", "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==",
               "--header", "Sec-WebSocket-Version: 13",
               "--header", "Origin: http://localhost:8000",
               "--header", "Cookie: access_token=" + token, target]
    result = subprocess.run(request, capture_output=True)
    return result.stdout.split(b"\r\n", 1)[0].decode(errors="replace")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--support-only", action="store_true",
                        help="Skip monitoring HTTP checks while its replicas are stopped")
    parser.add_argument("--repeat-chat", type=int, default=0,
                        help="Repeat the authenticated chat handshake to expose intermittent gateway failures")
    options = parser.parse_args()
    model = json.loads(command(*COMPOSE, "config", "--format", "json"))
    token = token_for_existing_client(model)
    requests = [
        ("support direct", "http://127.0.0.1:8086/api/support/messages"),
        ("support gateway", "http://127.0.0.1:8000/api/support/messages"),
        ("chat history gateway", "http://127.0.0.1:8000/api/support/conversations"),
    ]
    if not options.support_only:
        requests += [
            ("alerts direct", "http://127.0.0.1:8084/api/consumption/alerts"),
            ("alerts gateway", "http://127.0.0.1:8000/api/consumption/alerts"),
        ]
    failures = []
    for label, url in requests:
        try:
            status = http_status(url, token)
        except Exception as error:
            status = type(error).__name__
        print(f"{label}: {status}", flush=True)
        if status != 200:
            failures.append(label)
    for path in ("/ws/alerts", "/ws/support", "/ws/chat"):
        direct = websocket_backend_status(path, token)
        print(f"{path} direct: {direct}", flush=True)
        if not direct.startswith("HTTP/1.1 101"):
            failures.append(path + " direct")
        try:
            gateway = websocket_status(path, token)
        except Exception as error:
            gateway = type(error).__name__
        print(f"{path} gateway: {gateway}", flush=True)
        if not gateway.startswith("HTTP/1.1 101"):
            failures.append(path + " gateway")
    for attempt in range(options.repeat_chat):
        try:
            status = websocket_status("/ws/chat", token)
        except Exception as error:
            status = type(error).__name__
        print(f"/ws/chat repeat {attempt + 1}: {status}", flush=True)
        if not status.startswith("HTTP/1.1 101"):
            failures.append(f"/ws/chat repeat {attempt + 1}")
    if failures:
        raise SystemExit("Failed checks: " + ", ".join(failures))


if __name__ == "__main__":
    main()
