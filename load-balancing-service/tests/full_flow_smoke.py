"""Native router + three monitoring JVMs + shared PostgreSQL + RabbitMQ smoke test."""

import base64
import decimal
import hashlib
import hmac
import json
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

RABBIT = "http://127.0.0.1:15678/api"
AUTH = "Basic " + base64.b64encode(b"tester:test-router-pass").decode()
SECRET = base64.b64decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
DEVICE = str(uuid.uuid4())
OWNER = str(uuid.uuid4())


def encoded(value):
    return base64.urlsafe_b64encode(value).rstrip(b"=")


def token():
    header = encoded(b'{"alg":"HS256","typ":"JWT"}')
    payload = encoded(json.dumps({"iss": "auth-service", "sub": OWNER, "role": "CLIENT",
                                  "token_type": "access", "iat": int(time.time()),
                                  "exp": int(time.time()) + 600}).encode())
    signed = header + b"." + payload
    return (signed + b"." + encoded(hmac.new(SECRET, signed, hashlib.sha256).digest())).decode()


def publish(exchange, key, payload):
    request = urllib.request.Request(RABBIT + "/exchanges/%2F/" + exchange + "/publish",
        json.dumps({"properties": {}, "routing_key": key, "payload": json.dumps(payload),
                    "payload_encoding": "string"}).encode(),
        {"Authorization": AUTH, "Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=5) as response:
        assert json.load(response)["routed"]


def get(port, endpoint):
    request = urllib.request.Request(f"http://127.0.0.1:{port}{endpoint}",
                                     headers={"Authorization": "Bearer " + token()})
    try:
        with urllib.request.urlopen(request, timeout=4) as response:
            return response.status, response.headers.get("X-Monitoring-Replica"), json.load(response)
    except urllib.error.HTTPError as error:
        return error.code, error.headers.get("X-Monitoring-Replica"), None


def wait_for(predicate, label):
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        if predicate():
            return
        time.sleep(0.25)
    raise AssertionError(f"Timed out waiting for {label}")


daily = "/api/consumption/daily?" + urllib.parse.urlencode({"deviceId": DEVICE, "date": "2026-12-11"})
publish("sync.events", "device.changed", {"eventType": "DEVICE_CREATED", "deviceId": DEVICE,
        "name": "Routing test", "maxConsumption": "0.50", "userId": OWNER, "eventId": 1})
wait_for(lambda: get(18084, daily)[0] == 200, "device synchronization")

for minute, value in [(0, "0.10"), (10, "0.20"), (20, "0.30")]:
    publish("meter.readings.exchange", "meter.readings", {"device_id": DEVICE,
            "timestamp": f"2026-12-11T10:{minute:02d}:00Z", "measurement_value": value})


def correct_total_and_alert():
    status, _, body = get(18084, daily)
    if status != 200:
        return False
    value = body["hourlyConsumption"][10]["energyKwh"]
    alerts_status, _, alerts = get(18085, "/api/consumption/alerts")
    return (value is not None and decimal.Decimal(str(value)) == decimal.Decimal("0.60")
            and alerts_status == 200 and len(alerts) == 1)


wait_for(correct_total_and_alert, "0.60 kWh total and immediate alert")
publish("meter.readings.exchange", "meter.readings", {"device_id": DEVICE,
        "timestamp": "2026-12-11T10:20:00Z", "measurement_value": "0.30"})
time.sleep(1)
assert correct_total_and_alert(), "Retransmission changed the total or duplicated the alert"
for replica, port in enumerate((18084, 18085, 18086), 1):
    status, header, body = get(port, daily)
    assert status == 200 and header == f"monitoring-{replica}"
    assert decimal.Decimal(str(body["hourlyConsumption"][10]["energyKwh"])) == decimal.Decimal("0.60")
print("PASS: central queue -> router -> one monitoring replica -> shared DB; 0.60 kWh, one alert, retry idempotent, three HTTP replicas.")
