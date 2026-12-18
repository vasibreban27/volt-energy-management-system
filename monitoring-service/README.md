# Monitoring Service

Persists energy readings, aggregates hourly consumption, and generates threshold alerts. Three replicas consume separate RabbitMQ queues and share one PostgreSQL database. Each replica must be given its queue in `INGEST_QUEUE` (`ingest.monitoring.<n>`); it refuses to start without one and declares that queue itself, so it can start before the router. The local Compose stack configures the instances individually. Azure Swarm derives the queue names from task slots.

## What monitoring provides

- **Consumption charts.** The frontend requests a device and date and receives an ordered series of 24 hourly UTC buckets. A bucket with no readings uses `null`, which allows the chart to distinguish a gap in telemetry from a measured zero.
- **Overconsumption notifications.** Monitoring compares the running total for each hour with the latest threshold it received from [device service](../device-service/README.md). For example, two readings of 1.2 and 1.1 kWh in the same hour take a meter with a 2.0 kWh threshold over its limit.
- **Alert history.** A persisted alert lets the frontend recover notifications after a reconnect. The [WebSocket service](../websocket-service/README.md) delivers live alerts to the assigned client and connected administrators.

## Measurement flow

1. Device-service publishes full device events on `sync.events` with routing key `device.changed`. Monitoring updates its device projection and rejects stale events.
2. The [router](../load-balancing-service/README.md) sends each reading to its assigned `ingest.monitoring.<slot>` queue on the data broker.
3. Monitoring inserts a reading once per `(device_id, measured_at)` and adds its kWh value to the UTC hourly total in the same transaction.
4. The first threshold breach for an assigned device in an hour creates a durable alert. The publisher marks it delivered to RabbitMQ after confirmation.

```json
{"timestamp":1795255800000,"device_id":"550e8400-e29b-41d4-a716-446655440000","measurement_value":0.45}
```

The value is energy consumed over one sample interval. The timestamp uses Unix milliseconds. Older ISO-8601 timestamps are accepted. Rejected partitioned readings go to `meter.ingest.dlq` and synchronization failures go to `sync.monitoring-service.dlq`. Alerts use `alerts.exchange` with routing key `overconsumption`.

## Storage and delivery

| PostgreSQL table | Role |
| --- | --- |
| `monitored_devices` | Read model of meter activity, owner, threshold, and the last synchronization event ID. |
| `energy_readings` | Raw accepted measurements keyed by device and timestamp for duplicate detection. |
| `hourly_consumption` | Running kWh total per device and UTC hour, updated with the reading. |
| `overconsumption_alerts` | One threshold alert per device and hour, with measured energy, threshold, and publication status. |

The ingestion path accepts nonnegative energy values for active, synchronized devices. PostgreSQL handles duplicate readings across replicas, and the alert publisher can retry unconfirmed publications. The router's partition queues choose which replica processes a reading. The shared database lets any replica answer HTTP queries.

## API

| Route | Behavior |
| --- | --- |
| `GET /api/consumption/daily?deviceId=<uuid>&date=YYYY-MM-DD` | Return 24 UTC buckets. A missing reading is represented as `null` |
| `GET /api/consumption/alerts` | Return the latest 50 alerts visible to the current user |
| `POST /api/consumption/devices/{deviceId}/simulated-overconsumption` | An administrator injects a threshold demo through the measurement pipeline |

Clients can read currently assigned devices and retrieve alerts generated for them while the device remains active and assigned to them. Administrators can inspect active devices and retrieve alerts across clients. HTTP responses include `X-Monitoring-Replica` to identify the serving replica.

The administrator demo publishes a synthetic reading through the normal ingestion path. Use a demo device because the reading contributes to its hour's total.

## Configuration and verification

The code is organized into controllers, services, repositories, domain objects, and RabbitMQ consumers and publishers. Copy [`.env.example`](.env.example) to `.env` and configure PostgreSQL, both brokers, `JWT_ISSUER` and `JWT_JWKS_URI`, and the `messaging` profile. The [integrated stack](../reverse-proxy/README.md) supplies a distinct `INGEST_QUEUE` per replica. For a service process outside Docker, the PostgreSQL host port is 5437 and the RabbitMQ AMQP ports are 5672 and 5673.

The local Compose configuration maps the first replica's HTTP port to `8084`. For an integrated check, use a demo meter, trigger an overconsumption reading, and verify that the chart total and alert history update.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows. Set `ALERT_TEST_DB_URL`, `ALERT_TEST_DB_USER`, and `ALERT_TEST_DB_PASSWORD` for the alert integration tests against disposable PostgreSQL. The [gateway's alert smoke test](../reverse-proxy/README.md#verification) exercises RabbitMQ, aggregation, and live delivery. See the [Azure stack](deploy/azure/README.md).
