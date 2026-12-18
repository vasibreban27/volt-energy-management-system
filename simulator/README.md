# Energy Measurement Simulator

Generates synthetic readings for active devices discovered through RabbitMQ. It keeps a local in-memory device registry and has no API or database. It includes active devices that are currently unassigned.

## Workflow

1. Publish `simulator.snapshot.request` to the `sync.events` exchange on startup.
2. Build the device registry from `device.changed`, then apply later changes and deletions.
3. Generate one deterministic kWh reading per owned device for the current aligned interval.
4. Publish to `meter.readings.exchange` with routing key `meter.readings`. The [load-balancing service](../load-balancing-service/README.md) routes the reading to monitoring.

An instance owns a device when `floorMod(deviceId.hashCode(), instanceCount)` equals its zero-based index. Local Compose runs three instances with explicit indexes. In Azure, Swarm task slots supplied the indexes. Samples use Unix milliseconds and energy consumed during the interval. Time spent offline is left as missing data.

## Configuration and verification

| Setting | Purpose |
| --- | --- |
| `SAMPLE_INTERVAL` | Sampling interval. Default is `10m`. Use a whole number of seconds that divides an hour evenly |
| `SIMULATOR_TIME_ZONE` | Zone for day/night consumption patterns. Default is `Europe/Bucharest` |
| `SIMULATOR_INSTANCE_INDEX`, `SIMULATOR_INSTANCE_COUNT` | Local partition configuration, overridden by the three-instance Compose stack |
| `DATA_RABBITMQ_*`, `SYNC_RABBITMQ_*` | Endpoints for measurements and device discovery |
| `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | Shared local broker credentials |

Copy [`.env.example`](.env.example) to `.env` and start the [integrated stack](../reverse-proxy/README.md). The `config`, `device`, `generator`, and `messaging` packages separate infrastructure, registry/partitioning, measurement generation, and publishing. Run `./mvnw test` or `.\mvnw.cmd test` on Windows. For an integrated check, inspect `docker compose logs -f simulator simulator-2 simulator-3` from `reverse-proxy`. See the [Azure stack](deploy/azure/README.md).
