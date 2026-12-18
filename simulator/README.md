# Energy Measurement Simulator

Generates synthetic readings for active devices discovered through RabbitMQ. It keeps a local in-memory device registry and has no API or database. It includes active devices that are currently unassigned.

## What it makes possible

The simulator supplies continuous input for the dashboard during local development and demonstrations. Creating or updating a device in the inventory changes what the running simulator sees through synchronization events. Assigning the device to a client makes its consumption visible through monitoring.

The generated values represent kWh consumed in one interval. The generator aligns timestamps to the configured interval and produces a deterministic sample based on the device and time slot. This provides repeatable input for observing hourly aggregation, dashboards, and delivery retries.

## Workflow

1. Publish `simulator.snapshot.request` to the `sync.events` exchange on startup.
2. Build the device registry from `device.changed`, then apply later changes and deletions.
3. Generate one deterministic kWh reading per owned device for the current aligned interval.
4. Publish to `meter.readings.exchange` with routing key `meter.readings`. The [load-balancing service](../load-balancing-service/README.md) routes the reading to monitoring.

An instance owns a device when `floorMod(deviceId.hashCode(), instanceCount)` equals its zero-based index. Local Compose runs three instances with explicit indexes. In Azure, Swarm task slots supplied the indexes. Samples use Unix milliseconds and energy consumed during the interval. Time spent offline is left as missing data. Within a running process no slot is skipped: if a publish fails or a run is delayed, the next run publishes every missed slot in order, up to 36 slots (six hours at the default interval). The values are deterministic, so a resent slot carries the same reading and monitoring deduplicates it.

A reading uses the same contract as the rest of the measurement pipeline.

```json
{
  "device_id": "550e8400-e29b-41d4-a716-446655440000",
  "timestamp": 1795255800000,
  "measurement_value": 0.45
}
```

## Configuration and verification

| Setting | Purpose |
| --- | --- |
| `SAMPLE_INTERVAL` | Sampling interval. Default is `10m`. Use a whole number of seconds that divides an hour evenly |
| `SIMULATOR_TIME_ZONE` | Zone for day/night consumption patterns. Default is `Europe/Bucharest` |
| `SIMULATOR_INSTANCE_INDEX`, `SIMULATOR_INSTANCE_COUNT` | Local partition configuration, overridden by the three-instance Compose stack |
| `DATA_RABBITMQ_*`, `SYNC_RABBITMQ_*` | Endpoints for measurements and device discovery |
| `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | Shared local broker credentials |

Copy [`.env.example`](.env.example) to `.env` and start the [integrated stack](../reverse-proxy/README.md). The `config`, `device`, `generator`, and `messaging` packages separate infrastructure, registry/partitioning, measurement generation, and publishing.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows. For an integrated check, create a device and inspect `docker compose logs -f simulator simulator-2 simulator-3` from `reverse-proxy`. A successful publication logs the device ID, time slot, energy value, and simulator partition. The consumption page can show the resulting aggregate after the reading is processed by [monitoring](../monitoring-service/README.md). See the [Azure stack](deploy/azure/README.md).
