# Messaging Infrastructure

The local stack uses two RabbitMQ brokers with independent persistent volumes. They listen on AMQP 5672 and management 15672 inside the network.

## What the brokers carry

- **Synchronization** keeps the services' local views of users and devices up to date. A device assignment or threshold change can reach monitoring and simulator as an event. Snapshot requests help a consumer rebuild its local state when it starts.
- **Runtime data** carries the simulator's readings, the router's partitioned measurements, and the alerts and support replies sent to the browser. The queues let publishers hand work off to consumers that process at their own pace.

The two-broker layout keeps synchronization queues and telemetry queues in separate runtime resources. Their management consoles allow each flow to be inspected independently.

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

## Trace a message

| Workflow | Places to inspect |
| --- | --- |
| Create or reassign a meter | Check the synchronization broker for `device.changed` bindings and the consumers for monitoring and simulator. |
| Ingest a reading | Check `meter.readings.queue` on the data broker, then `ingest.monitoring.<slot>` for the partition selected by the router. |
| Deliver an alert or assistant reply | Check `alerts.websocket.queue` or `support.websocket.queue` on the data broker and the [WebSocket service](../websocket-service/README.md). |
| Diagnose a rejected message | Inspect the relevant dead-letter queue and correlate its records with the originating publisher and consumer logs. |

## Operation

Copy [`.env.example`](.env.example) to `.env`. Set `RABBITMQ_USER` and `RABBITMQ_PASSWORD` for the brokers and use the same credentials in the services' `RABBITMQ_USERNAME` and `RABBITMQ_PASSWORD` settings. In Docker, services use `data-rabbitmq:5672` and `sync-rabbitmq:5672`. The table above shows the distinct ports for connections from the host.

Start the [integrated Compose stack](../reverse-proxy/README.md) and check `docker compose logs -f data-rabbitmq sync-rabbitmq` from the reverse-proxy directory. See the [Azure configuration](deploy/azure/README.md) for the private cloud broker placement.
