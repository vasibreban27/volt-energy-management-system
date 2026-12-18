"""Exercise a real client/admin WebSocket exchange through Traefik.

Uses existing accounts, creates two marked test messages, then removes only
those messages and an empty test conversation. No credentials are printed.
"""

import base64
import hashlib
import hmac
import json
import os
from pathlib import Path
import socket
import subprocess
import time
import urllib.request
import uuid


ROOT = Path(__file__).resolve().parents[1]
COMPOSE = ["docker", "compose", "--project-directory", str(ROOT), "-f", str(ROOT / "compose.yaml")]


def command(*args):
    return subprocess.check_output(args, text=True).strip()


def existing_user_id(model, role):
    db = model["services"]["user-db"]["environment"]
    container = command(*COMPOSE, "ps", "-q", "user-db")
    result = command("docker", "exec", container, "psql", "-U", db["POSTGRES_USER"],
                     "-d", db["POSTGRES_DB"], "-tA", "-c",
                     f"SELECT id FROM users WHERE role = '{role}' LIMIT 1")
    if not result:
        raise RuntimeError(f"No {role} account exists")
    return result


def token(model, user_id, role):
    config = model["services"]["customer-support-service"]["environment"]
    now = int(time.time())

    def encode(data):
        return base64.urlsafe_b64encode(json.dumps(data, separators=(",", ":")).encode()).rstrip(b"=")

    signed = encode({"alg": "HS256", "typ": "JWT"}) + b"." + encode({
        "sub": user_id, "role": role, "token_type": "access", "iss": config["JWT_ISSUER"],
        "iat": now, "exp": now + 3600,
    })
    secret = base64.b64decode(config["JWT_SECRET"])
    signature = base64.urlsafe_b64encode(hmac.new(secret, signed, hashlib.sha256).digest()).rstrip(b"=")
    return (signed + b"." + signature).decode()


class Socket:
    def __init__(self, credential):
        self.connection = socket.create_connection(("127.0.0.1", 8000), timeout=30)
        self.connection.settimeout(30)
        self.reader = self.connection.makefile("rb")
        key = base64.b64encode(os.urandom(16)).decode()
        self.connection.sendall((
            "GET /ws/chat HTTP/1.1\r\nHost: localhost:8000\r\n"
            "Upgrade: websocket\r\nConnection: Upgrade\r\n"
            f"Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n"
            "Origin: http://localhost:8000\r\n"
            f"Cookie: access_token={credential}\r\n\r\n"
        ).encode())
        status = self.reader.readline().decode().strip()
        while self.reader.readline() not in (b"\r\n", b""):
            pass
        if not status.startswith("HTTP/1.1 101"):
            self.close()
            raise RuntimeError("Chat handshake failed: " + status)

    def send(self, data):
        payload = json.dumps(data, separators=(",", ":")).encode()
        mask = os.urandom(4)
        size = len(payload)
        header = bytearray([0x81])
        if size < 126:
            header.append(0x80 | size)
        elif size < 65536:
            header.append(0x80 | 126)
            header.extend(size.to_bytes(2, "big"))
        else:
            raise ValueError("Test frame too large")
        self.connection.sendall(bytes(header) + mask +
                                bytes(value ^ mask[index % 4] for index, value in enumerate(payload)))

    def receive(self):
        header = self.reader.read(2)
        if len(header) != 2 or header[0] & 15 != 1:
            raise RuntimeError("Expected a text WebSocket frame")
        size = header[1] & 127
        if size == 126:
            size = int.from_bytes(self.reader.read(2), "big")
        elif size == 127:
            size = int.from_bytes(self.reader.read(8), "big")
        mask = self.reader.read(4) if header[1] & 128 else None
        payload = self.reader.read(size)
        if len(payload) != size:
            raise RuntimeError("Incomplete WebSocket frame")
        if mask:
            payload = bytes(value ^ mask[index % 4] for index, value in enumerate(payload))
        return json.loads(payload)

    def close(self):
        self.reader.close()
        self.connection.close()


def cleanup(model, message_ids, conversation_id):
    if not message_ids:
        return
    db = model["services"]["support-db"]["environment"]
    container = command(*COMPOSE, "ps", "-q", "support-db")
    ids = ",".join("'" + str(uuid.UUID(value)) + "'" for value in message_ids)
    conversation = str(uuid.UUID(conversation_id))
    sql = (f"DELETE FROM chat_messages WHERE id IN ({ids}); "
           f"DELETE FROM chat_conversations WHERE id = '{conversation}' "
           "AND NOT EXISTS (SELECT 1 FROM chat_messages WHERE conversation_id = chat_conversations.id)")
    command("docker", "exec", container, "psql", "-U", db["POSTGRES_USER"],
            "-d", db["POSTGRES_DB"], "-c", sql)


def support_rule(model, credential):
    marker = str(uuid.uuid4())
    question = "Unde văd consum pe ore? " + marker
    request = urllib.request.Request(
        "http://127.0.0.1:8000/api/support/messages",
        data=json.dumps({"question": question}).encode(), method="POST",
        headers={"Authorization": "Bearer " + credential, "Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=30) as response:
        status = response.status
        message = json.load(response)
    message_id = str(uuid.UUID(message["id"]))
    try:
        assert status == 200 and message["source"] == "RULE"
        assert message["status"] == "ANSWERED" and message["answer"]
        print("support rule POST through gateway: 200, immediate answer", flush=True)
    finally:
        db = model["services"]["support-db"]["environment"]
        container = command(*COMPOSE, "ps", "-q", "support-db")
        command("docker", "exec", container, "psql", "-U", db["POSTGRES_USER"],
                "-d", db["POSTGRES_DB"], "-c",
                "DELETE FROM support_messages WHERE id = '" + message_id + "'")


def main():
    model = json.loads(command(*COMPOSE, "config", "--format", "json"))
    client_id = existing_user_id(model, "CLIENT")
    admin_id = existing_user_id(model, "ADMIN")
    support_rule(model, token(model, client_id, "CLIENT"))
    sockets = []
    message_ids = []
    conversation_id = None
    try:
        client = Socket(token(model, client_id, "CLIENT"))
        sockets.append(client)
        admin = Socket(token(model, admin_id, "ADMIN"))
        sockets.append(admin)
        print("client and admin gateway connections: 101, 101", flush=True)
        marker = str(uuid.uuid4())
        client.send({"type": "chat.send", "clientMessageId": str(uuid.uuid4()),
                     "body": "Codex smoke client " + marker})
        seen_client, seen_admin = client.receive(), admin.receive()
        first = seen_client["message"]
        assert seen_client["type"] == seen_admin["type"] == "chat.message"
        assert first["id"] == seen_admin["message"]["id"]
        assert first["senderRole"] == "CLIENT"
        conversation_id = first["conversationId"]
        message_ids.append(first["id"])
        print("client to admin: delivered once to both sockets", flush=True)
        admin.send({"type": "chat.send", "conversationId": conversation_id,
                    "clientMessageId": str(uuid.uuid4()), "body": "Codex smoke admin " + marker})
        seen_client, seen_admin = client.receive(), admin.receive()
        second = seen_client["message"]
        assert seen_client["type"] == seen_admin["type"] == "chat.message"
        assert second["id"] == seen_admin["message"]["id"]
        assert second["senderRole"] == "ADMIN"
        message_ids.append(second["id"])
        print("admin to client: delivered once to both sockets", flush=True)
    finally:
        for connection in sockets:
            connection.close()
        if conversation_id:
            cleanup(model, message_ids, conversation_id)


if __name__ == "__main__":
    main()
