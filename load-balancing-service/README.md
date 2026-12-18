# Load-Balancing Service

Routes readings from RabbitMQ's central measurement queue to dedicated monitoring queues. One consumer assigns each device to a partition with rendezvous (highest random weight) hashing over `MONITORING_REPLICAS` partitions. The router uses RabbitMQ and its configured replica count as its routing state.

## Why Volt partitions readings

The simulator publishes every device's data through a single AMQP exchange. The router maps each device UUID to a fixed queue for the current replica count, so successive readings for that device go to the same partition. The three monitoring replicas consume their own queues and write to the same monitoring database.

Each partition is durable. If a monitoring replica stops, its queue can keep that partition's readings until a consumer returns. [Traefik](../reverse-proxy/README.md) handles HTTP requests to monitoring independently of this message path.

## Routing

| Stage | RabbitMQ destination |
| --- | --- |
| Ingress exchange and key | `meter.readings.exchange` / `meter.readings` |
| Ingress queue | `meter.readings.queue` |
| Partition exchange and key | `meter.ingest.exchange` / `monitoring.<slot>` |
| Consumer queues | `ingest.monitoring.1`, `.2`, and `.3` in the integrated stack |
| Dead-letter queues | `meter.readings.dlq` for invalid device IDs and `meter.ingest.dlq` for rejected partitioned readings |

## Handling a delivery

1. Decode the measurement as JSON and read its `device_id` as a UUID. A malformed message is rejected and sent to the ingress dead-letter queue.
2. Select the destination slot and forward the original JSON to `meter.ingest.exchange` with its corresponding routing key.
3. Wait for publisher confirmation and check for a returned message. A successful publish allows the router to acknowledge the original delivery. A failed publish requeues it.

Rendezvous hashing keeps most devices in place when the replica count changes: going from 3 to 4 replicas moves only about a quarter of the devices, while modulo hashing moved about three quarters. Every minute a partition monitor checks the partition queues. It logs a warning when a partition has no consumer, since its readings wait until one returns. It also warns when consumers listen on queues beyond the configured count, which means `MONITORING_REPLICAS` disagrees with the monitoring deployment.

The destination consumer validates the measurement value and timestamp. [Monitoring service](../monitoring-service/README.md) deduplicates readings using the device UUID and timestamp so a redelivery contributes only once to the hourly total.

## Structure and operation

`config` declares exchanges, bindings, and the RabbitMQ listener configuration. `messaging` handles validation, partition selection, publishing, and acknowledgements.

Copy [`.env.example`](.env.example) to `.env`, set the data broker credentials, and use `MONITORING_REPLICAS=3` with the [local stack](../reverse-proxy/README.md). The monitoring replicas use the matching `INGEST_QUEUE` values. Changing the replica count changes the partition mapping, so update the router and consumers together. In Azure both stacks read the same `MONITORING_REPLICAS` variable. Check the ingress and partition queues in the [data broker console](http://localhost:15672) to trace queued and delivered readings.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows to verify routing stability, confirmation handling, and malformed-message rejection. [Smoke scripts](tests/) cover live RabbitMQ routing and the three-replica flow on isolated infrastructure. See the [Azure stack](deploy/azure/README.md).
