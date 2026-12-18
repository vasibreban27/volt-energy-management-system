# WebSocket Service

Delivers persisted overconsumption alerts and asynchronous support replies to authenticated browsers. The gateway upgrades connections to this service. Producers publish into the data broker.

## When Volt uses WebSocket delivery

- When [monitoring](../monitoring-service/README.md) records an overconsumption alert, this service pushes it to the relevant notification panels. A user can see the alert while the consumption chart is open.
- When [customer support](../customer-support-service/README.md) finishes a pending assistant request, this service pushes the reply to its requester. The support page can replace the pending state as soon as the answer arrives.

Monitoring and customer support own the durable event history. This service owns the active delivery connections. The customer support service also handles the separate `/ws/chat` conversation channel through Traefik.

## Endpoints and delivery

| Endpoint | Queue | Recipients |
| --- | --- | --- |
| `/ws/alerts` | `alerts.websocket.queue` | The device owner and connected administrators |
| `/ws/support` | `support.websocket.queue` | The user who submitted the support question |

1. The browser requests an upgrade through Traefik. The service validates the access JWT and checks the origin against `APP_ALLOWED_ORIGINS`.
2. A RabbitMQ consumer receives an event and the delivery handler uses its recipient information to choose the connected sessions.
3. The frontend receives the event and can reconcile it with HTTP history after a reconnect. Event IDs remain stable across redeliveries.

Alert messages have type `OVERCONSUMPTION` and include the device, hour, reading total, and threshold. Support messages have type `SUPPORT_REPLY` and include the original request ID, question, answer, and answer source.

The service runs a single replica because its WebSocket sessions are held in memory. Horizontal scaling requires a broker topology that fans each event out to the instances with eligible connections.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env`. Configure `JWT_ISSUER` and `JWT_JWKS_URI` (auth-service's public key), the RabbitMQ data broker credentials, and the allowed public origin. Run through the [gateway](../reverse-proxy/README.md) at `ws://localhost:8000` for local Compose.

`config` contains security, RabbitMQ, and handshake configuration. `messaging` consumes events, and `websocket` tracks sessions and delivers messages.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows for handshake and recipient tests. For an integrated check, keep an authenticated browser open, run the overconsumption demo on a demo device, and watch the notification panel. The [gateway smoke harness](../reverse-proxy/README.md#verification) also supports an alert-only flow. See the [Azure stack](deploy/azure/README.md).
