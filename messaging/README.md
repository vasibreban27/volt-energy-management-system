# Messaging Infrastructure

The local stack uses two RabbitMQ brokers with independent persistent volumes. They listen on AMQP 5672 and management 15672 inside the network.

| Broker | Local AMQP port | Local management port | Responsibility |
| --- | --- | --- | --- |
| `data-rabbitmq` | 5672 | [15672](http://localhost:15672) | Telemetry, alerts, and support replies |
| `sync-rabbitmq` | 5673 | [15673](http://localhost:15673) | User and device changes and snapshot requests |

## Message topology

| Exchange | Routing key | Queue or consumer |
| --- | --- | --- |
| `sync.events` | `user.changed` | Device-service user projection |
| `sync.events` | `device.changed` | Monitoring projection and simulator queues |
| `sync.events` | `user.snapshot.request` | User-service snapshot handler |
| `sync.events` | `simulator.snapshot.request` | Device-service snapshot handler |
| `meter.readings.exchange` | `meter.readings` | `meter.readings.queue`, consumed by the load balancer |
| `meter.ingest.exchange` | `monitoring.<slot>` | `ingest.monitoring.<slot>`, one queue per monitoring replica |
| `alerts.exchange` | `overconsumption` | `alerts.websocket.queue` |
| `support.events` | `support.reply` | `support.websocket.queue` |

User and device publishers use PostgreSQL outboxes and broker confirmations. Rejection queues include `sync.device-service.users.dlq`, `sync.monitoring-service.dlq`, `meter.readings.dlq`, and `meter.ingest.dlq`.

## Operation

Copy [`.env.example`](.env.example) to `.env`. Configure credentials and share them with the relevant producer and consumer services. In Docker, services use `data-rabbitmq:5672` and `sync-rabbitmq:5672`. Start the [integrated Compose stack](../reverse-proxy/README.md) and check `docker compose logs -f data-rabbitmq sync-rabbitmq` from the reverse-proxy directory. See the [Azure configuration](deploy/azure/README.md) for the private cloud broker placement.
