# WebSocket Service

Delivers persisted overconsumption alerts and asynchronous support replies to authenticated browsers. The gateway upgrades connections to this service. Producers publish into the data broker.

| Endpoint | Queue | Recipients |
| --- | --- | --- |
| `/ws/alerts` | `alerts.websocket.queue` | The device owner and connected administrators |
| `/ws/support` | `support.websocket.queue` | The user who submitted the support question |

The handshake validates an access JWT and checks the browser origin against `APP_ALLOWED_ORIGINS`. Alert messages have type `OVERCONSUMPTION` and include the device, hour, reading total, and threshold. Support messages have type `SUPPORT_REPLY` and include the original request ID, question, answer, and answer source. Event IDs remain stable across re-deliveries. After reconnection the frontend reconciles live delivery with the HTTP history in monitoring or customer support.

The service runs a single replica because its WebSocket sessions are held in memory. Horizontal scaling requires a broker topology that fans each event out to the instances with eligible connections.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env`. Configure the shared JWT secret and issuer, the RabbitMQ data broker credentials, and the allowed public origin. Run through the [gateway](../reverse-proxy/README.md) at `ws://localhost:8000` for local Compose.

`config` contains security, RabbitMQ, and handshake configuration. `messaging` consumes events, and `websocket` tracks sessions and delivers messages. Run `./mvnw test` or `.\mvnw.cmd test` on Windows for handshake and recipient tests. See the [Azure stack](deploy/azure/README.md).
