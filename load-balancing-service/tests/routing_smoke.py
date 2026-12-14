"""Exercise the native router against a disposable RabbitMQ management endpoint."""

import base64
import json
import os
import time
import urllib.request
import uuid

BASE = os.environ.get("RABBIT_MGMT_URL", "http://127.0.0.1:15678/api")
USER = os.environ.get("RABBITMQ_USERNAME", "tester")
PASSWORD = os.environ.get("RABBITMQ_PASSWORD", "test-router-pass")
AUTH = "Basic " + base64.b64encode(f"{USER}:{PASSWORD}".encode()).decode()


def post(path, body):
    request = urllib.request.Request(BASE + path, json.dumps(body).encode(),
                                     {"Authorization": AUTH, "Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=5) as response:
        return json.load(response)


def publish(payload):
    result = post("/exchanges/%2F/meter.readings.exchange/publish", {
        "properties": {}, "routing_key": "meter.readings", "payload": payload,
        "payload_encoding": "string"})
    assert result["routed"], result


def drain(queue):
    return post(f"/queues/%2F/{queue}/get", {
        "count": 100, "ackmode": "ack_requeue_false", "encoding": "auto"})


devices = [str(uuid.uuid5(uuid.NAMESPACE_DNS, f"routing-device-{i}")) for i in range(30)]
for index, device in enumerate(devices):
    for sample in range(2):
        publish(json.dumps({"device_id": device, "timestamp": f"2026-12-11T10:{index:02d}:{sample:02d}Z",
                            "measurement_value": "0.1"}))
publish("invalid-json")

received = []
dead = []
deadline = time.monotonic() + 20
while time.monotonic() < deadline and (len(received) < 60 or not dead):
    for replica in range(1, 4):
        received += [(replica, json.loads(item["payload"]))
                     for item in drain(f"ingest.monitoring.{replica}")]
    dead += drain("meter.readings.dlq")
    if len(received) < 60 or not dead:
        time.sleep(0.2)

assert len(received) == 60, f"Expected 60 routed messages, got {len(received)}"
assert len(dead) == 1, f"Expected one dead-lettered invalid message, got {len(dead)}"
assert not drain("meter.readings.queue"), "Central queue was not acknowledged"
destinations = {}
for replica, measurement in received:
    destinations.setdefault(measurement["device_id"], []).append(replica)
assert len(destinations) == 30
assert all(len(routes) == 2 and routes[0] == routes[1] for routes in destinations.values())
assert set(replica for replica, _ in received) == {1, 2, 3}
print("PASS: 60 readings routed to three queues; each device stayed on one replica; one invalid message reached DLQ.")
