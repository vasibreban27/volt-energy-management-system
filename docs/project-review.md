# Project review

## Addressed in the refactor

- The administrator home displayed multiple green actions alongside links to the same destinations in the sidebar. It now shows one primary action for managing users. Device administration stays in the navigation. Detail and edit pages use the breadcrumb to return to the parent section.
- Clicking an already selected conversation cleared the chat history. Selecting it again now preserves the visible messages.
- The support API measured the raw question before trimming it. It now validates the normalized value, so whitespace cannot satisfy the two-character minimum.
- Device form tests still used the previous threshold label. The browser checks now target the current label, which includes the hourly kWh unit.
- The Docker browser test navigated to the login page while the second logout request was pending. It now waits for the application to return to login before testing the renamed account.
- The root repository ignored application directories and documented a multi-repository setup. The applications, deploy templates, and tests are now regular files in the monorepo. The runtime auth log was excluded from the import.

## Addressed in the review follow-up

- A demoted administrator kept administrator access in device-service until the token expired. The gateway now rejects a token whose role no longer matches the account, and the user signs in again.
- Clients could raise the threshold of their own devices. Thresholds are now administrator-only in the API, and the client form shows them read-only.
- Usernames and emails were unique only with matching letter case. Uniqueness is now case-insensitive and emails are stored in lower case.
- Demo profiles and devices were part of the versioned migrations that also ran in production. They moved to `db/seed` and load only with the `dev` profile.
- The monitoring replica count was set in three places, and modulo hashing moved most devices when it changed. The router uses rendezvous hashing, monitoring replicas declare their own queue, both Azure stacks read one `MONITORING_REPLICAS`, and a partition monitor warns about queues without consumers or extra consumers.
- Sign-in timing revealed which usernames exist, and sign-in had no rate limit. Unknown usernames now run a password comparison, and Traefik limits sign-in and registration per client IP. AI support questions are limited per user.
- Database transactions stayed open during calls to other services and to Gemini. Auth and the support worker now make those calls outside transactions. The support worker also queues fairly between users and retries temporary Gemini failures.
- Outbox publishers rolled back a whole batch when one event failed, so confirmed events were sent again. They now stop at the failed event and keep the earlier confirmations.
- The simulator skipped a reading permanently after a failed publish or a delayed run. It now catches up on every missed slot in order.
- All six services shared one HS256 secret, so any of them could create administrator tokens. Auth-service now signs with RS256 and publishes a JWKS. The others only verify, and service tokens carry an audience.
- Live chat cleared every pending message when one was rejected. It now marks only the rejected message and returns its text to the input.
- CI now runs Playwright and builds every Docker image, and Dependabot proposes weekly dependency updates.

## Open findings

| Priority | Finding | Improvement |
| --- | --- | --- |
| High for a live deployment | WebSocket connections are authenticated at handshake and the live handlers retain the authenticated session for delivery. Changes to an account or its role are recognized on a new handshake. | Revalidate long-lived sockets periodically or close them when sessions expire or account access changes. [WebSocket configuration](../websocket-service/src/main/java/ro/utcn/ds/websocketservice/config/SecurityConfig.java) · [Chat handler](../customer-support-service/src/main/java/ro/utcn/ds/customersupport/websocket/ChatSocketHandler.java) |
| High for a live deployment | The administrator threshold demo publishes a synthetic reading into the same pipeline as ordinary telemetry. Running it changes stored usage and may notify the device owner and administrators. | Gate the demo with a deployment setting or give it an isolated demo device and data path. [Simulation](../monitoring-service/src/main/java/ro/utcn/ds/monitoringservice/demo/OverconsumptionSimulation.java) |
| Medium | When live chat disconnects after sending a frame, a pending message clears if history contains the matching client message ID. A message that never reached the server can remain marked as sending. (A message the server rejects is now handled.) | Add a confirmed/failed delivery state and retry with the same client message ID after reconciliation. [Live chat UI](../frontend/src/features/support/LiveChatPage.tsx) |
| Medium | The measurement router immediately requeues deliveries after a failed destination publish. A sustained routing outage can repeatedly consume the same delivery. | Use delayed retries with a bounded policy and observable dead-letter handling. [Measurement router](../load-balancing-service/src/main/java/ro/utcn/ds/loadbalancing/messaging/MeasurementRouter.java) |
| Medium | WebSocket delivery and live chat keep the connected sockets in process memory. Additional replicas would split the recipients across instances. | Route events to each instance through fan-out or a shared delivery layer before increasing replica counts. [Azure WebSocket stack](../websocket-service/deploy/azure/stack.yaml) · [Azure support stack](../customer-support-service/deploy/azure/stack.yaml) |
| Medium | The historical auth deploy script can create a bridge network if started before the Swarm bootstrap and uses the default Docker registry configuration. Other deploy scripts expect an attachable overlay and isolate registry credentials. | Use the same overlay prerequisite and per-service Docker configuration for auth before reusing the pipeline. [Auth deploy script](../auth-service/deploy/azure/deploy.sh) · [Messaging deploy script](../messaging/deploy/azure/deploy.sh) |
| Medium | The account deletion workflow cleans up credentials, the user profile, and device assignments. Support messages and chat records have no cleanup step in this workflow. | Define the desired retention and add explicit deletion or anonymization for support data if required. [Account deletion processor](../auth-service/src/main/java/ro/utcn/ds/authservice/service/AccountDeletionProcessor.java) · [Chat migration](../customer-support-service/src/main/resources/db/migration/V2__live_chat.sql) |
| Medium | GitHub Actions runs the Java tests, frontend lint/build/Playwright, and Docker image builds. The integrated Docker smoke harness still runs only locally. | Add a nightly job that runs `reverse-proxy/tests/docker-smoke.py` on the built images. [CI workflow](../.github/workflows/ci.yml) |
| Low | The six Java services copy the same JWT decoder, logging configuration, outbox publisher, and CSRF filter. A fix must be repeated in each copy. | Extract a shared library module for the security and messaging building blocks. |
