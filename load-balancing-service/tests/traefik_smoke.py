"""Check round-robin HTTP routing through a temporary Traefik instance on port 18080."""

import base64
import hashlib
import hmac
import json
import time
import urllib.request
import uuid


def encoded(value):
    return base64.urlsafe_b64encode(value).rstrip(b"=")


key = base64.b64decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
header = encoded(b'{"alg":"HS256","typ":"JWT"}')
payload = encoded(json.dumps({"iss": "auth-service", "sub": str(uuid.uuid4()), "role": "CLIENT",
                              "token_type": "access", "iat": int(time.time()),
                              "exp": int(time.time()) + 600}).encode())
signed = header + b"." + payload
token = (signed + b"." + encoded(hmac.new(key, signed, hashlib.sha256).digest())).decode()
seen = set()
for _ in range(15):
    request = urllib.request.Request("http://127.0.0.1:18080/api/consumption/alerts",
                                     headers={"Authorization": "Bearer " + token})
    with urllib.request.urlopen(request, timeout=5) as response:
        assert response.status == 200
        seen.add(response.headers.get("X-Monitoring-Replica"))
assert seen == {"monitoring-1", "monitoring-2", "monitoring-3"}, seen
print("PASS: Traefik distributed authenticated HTTP requests to all three monitoring replicas.")
