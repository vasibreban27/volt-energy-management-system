# Monitoring Service

Persists energy readings, aggregates hourly consumption, and generates threshold alerts. Three replicas consume separate RabbitMQ queues and share one PostgreSQL database. The local Compose stack configures the instances individually. Azure Swarm derived queue names from task slots.

## Measurement flow

1. Device-service publishes full device events on `sync.events` with routing key `device.changed`. Monitoring updates its device projection and rejects stale events.
2. The [router](../load-balancing-service/README.md) sends each reading to its assigned `ingest.monitoring.<slot>` queue on the data broker.
3. Monitoring inserts a reading once per `(device_id, measured_at)` and adds its kWh value to the UTC hourly total in the same transaction.
4. The first threshold breach for an assigned device in an hour creates a durable alert. The publisher marks it delivered to RabbitMQ after confirmation.

```json
{"timestamp":1795255800000,"device_id":"550e8400-e29b-41d4-a716-446655440000","measurement_value":0.45}
```

The value is energy consumed over one sample interval. The timestamp uses Unix milliseconds. Older ISO-8601 timestamps are accepted. Rejected partitioned readings go to `meter.ingest.dlq` and synchronization failures go to `sync.monitoring-service.dlq`. Alerts use `alerts.exchange` with routing key `overconsumption`.

## API

| Route | Behavior |
| --- | --- |
| `GET /api/consumption/daily?deviceId=<uuid>&date=YYYY-MM-DD` | Return 24 UTC buckets. A missing reading is represented as `null` |
| `GET /api/consumption/alerts` | Return the latest 50 alerts visible to the current user |
| `POST /api/consumption/devices/{deviceId}/simulated-overconsumption` | An administrator injects a threshold demo through the measurement pipeline |

Clients can read currently assigned devices. Administrators can inspect active devices and receive alerts across clients. HTTP responses include `X-Monitoring-Replica` to identify the serving replica.

## Configuration and verification

The code is organized into controllers, services, repositories, domain objects, and RabbitMQ consumers and publishers. Copy [`.env.example`](.env.example) to `.env` and configure PostgreSQL, both brokers, shared JWT settings, and the `messaging` profile. The [integrated stack](../reverse-proxy/README.md) supplies a distinct `INGEST_QUEUE` per replica. For a service process outside Docker, the PostgreSQL host port is 5437 and the RabbitMQ AMQP ports are 5672 and 5673.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows. Set `ALERT_TEST_DB_URL`, `ALERT_TEST_DB_USER`, and `ALERT_TEST_DB_PASSWORD` for the alert integration tests against disposable PostgreSQL. The gateway's alert smoke test exercises RabbitMQ, aggregation, and live delivery. See the [Azure stack](deploy/azure/README.md).
