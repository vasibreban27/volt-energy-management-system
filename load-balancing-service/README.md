# Load-Balancing Service

Routes readings from RabbitMQ's central measurement queue to dedicated monitoring queues. One consumer assigns each device consistently using `floorMod(deviceId.hashCode(), replicaCount) + 1`. The service has no database.

## Routing

| Stage | RabbitMQ destination |
| --- | --- |
| Ingress exchange and key | `meter.readings.exchange` / `meter.readings` |
| Ingress queue | `meter.readings.queue` |
| Partition exchange and key | `meter.ingest.exchange` / `monitoring.<slot>` |
| Consumer queues | `ingest.monitoring.1`, `.2`, and `.3` in the integrated stack |
| Dead-letter queues | `meter.readings.dlq` for invalid device IDs and `meter.ingest.dlq` for rejected partitioned readings |

The router acknowledges an ingress delivery after a confirmed publish to its destination. On publish failure the source message is requeued. Durable partition queues hold readings while their monitoring consumers are offline. Changing the replica count changes the partition mapping, so update the router and consumers together.

## Structure and operation

`config` declares exchanges, bindings, and the RabbitMQ listener configuration. `messaging` handles validation, partition selection, publishing, and acknowledgements.

Copy [`.env.example`](.env.example) to `.env`, set the data broker credentials, and use `MONITORING_REPLICAS=3` with the [local stack](../reverse-proxy/README.md). Run `./mvnw test` or `.\mvnw.cmd test` on Windows to verify routing stability, confirmation handling, and malformed-message rejection. [Smoke scripts](tests/) cover live RabbitMQ routing and the three-replica flow on isolated infrastructure. See the [Azure stack](deploy/azure/README.md).
