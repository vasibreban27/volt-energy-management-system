# Customer Support Service

Answers common questions with eleven local rules and sends unmatched questions to an asynchronous Gemini worker. It also provides authenticated, persistent chat between clients and administrators. PostgreSQL stores questions, replies, conversations, and chat messages.

## Two support workflows

### Support assistant

1. A user sends a question from the support page. The service validates the trimmed text and checks the local rules.
2. A matching rule saves an answered message and returns it in the HTTP response. Other questions are saved with status `PENDING` and return HTTP `202` so the user can continue using the app while a worker handles the request.
3. The worker claims questions fairly: at most one per user per pass, oldest first, so one busy user cannot delay everyone else. It calls Gemini outside any database transaction. Rate limits (429), server errors and network failures are retried up to three times with growing delays (30 s, 60 s). Other failures store the unavailable response at once. Claims left by a stopped worker are released after a timeout.
4. With the messaging profile enabled, the publisher sends the completed reply to RabbitMQ so the browser can update without refreshing the page.

Each user may have at most 3 unanswered AI questions and 20 AI questions per hour (`app.support.max-open-ai-questions`, `app.support.max-ai-questions-per-hour`). Beyond that the API returns HTTP 429, and the support page explains the limit. Phone numbers, emails and long digit runs are redacted before a question is sent to Gemini.

The stored question and answer let the frontend rebuild support history when the user returns or reconnects.

### Live client–administrator chat

The chat connects a client with administrators through `/ws/chat`. A client can start or continue their conversation. Administrators see a queue of client conversations ordered by recent activity and choose one to reply to. The service persists each message before broadcasting it and exposes HTTP endpoints to reload conversation history.

## Interfaces

| Interface | Behavior |
| --- | --- |
| `POST /api/support/messages` | Accepts a `question` of 2–1,000 characters after trimming. Returns `200` with a rule answer or `202` with a pending message |
| `GET /api/support/messages` | Returns the current user's most recent 50 messages in chronological order |
| `GET /api/support/conversations` | Returns a client's conversation or up to 100 conversations for an administrator |
| `GET /api/support/conversations/{id}/messages` | Returns up to 100 messages to the owning client or an administrator |
| `/ws/chat` | Receives `chat.send` with the conversation ID, client message ID, and body. Sends `chat.message` after persistence |

A client's first chat message can omit the conversation ID. The server derives the sender and role from the access token. Reusing the same client message ID for the same sender preserves the stored message ID. Browser requests use access cookies and CSRF for state-changing HTTP calls.

Completed assistant replies are published as `SUPPORT_REPLY` events on `support.events` with routing key `support.reply`. WebSocket service delivers them through `/ws/support`. The provider receives the question after email and phone redaction. See [WebSocket service](../websocket-service/README.md) for the delivery flow.

## Stored data

| Table | Use |
| --- | --- |
| `support_messages` | Questions, processing status, answers, answer source, and publication timestamp for assistant replies. |
| `chat_conversations` | A client's conversation and last activity time for the administrator inbox. |
| `chat_messages` | Persisted chat messages, sender details, and client-generated IDs for deduplication. |

## Structure

`controller` owns the HTTP endpoints. `websocket` owns live chat sessions and frames. `service` contains support orchestration, rule matching, and the AI worker. `domain` and `repository` model and persist support messages and chat records. `client` contains the Gemini adapter, and `messaging` publishes completed AI replies.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env`. Set PostgreSQL, `JWT_ISSUER` and `JWT_JWKS_URI`, data broker credentials, and allowed origins. Keep the `messaging` profile for realtime support replies. Set `GEMINI_API_KEY` and optionally `GEMINI_MODEL` to enable AI. The in-app unavailable response and local rules work without a provider key.

The local API port is `8086` and the database host port is `5438`. For an integrated check, ask a support question as a client, then open a chat and reply from a separate administrator session.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows. Integration tests cover the support API, persisted replies, and chat. They use a disposable PostgreSQL database identified by `SUPPORT_TEST_DB_URL`, `SUPPORT_TEST_DB_USER`, and `SUPPORT_TEST_DB_PASSWORD`. The Gemini tests use a local HTTP stub. See the [gateway guide](../reverse-proxy/README.md) and [Azure stack](deploy/azure/README.md).
