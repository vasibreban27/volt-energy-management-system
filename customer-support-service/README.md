# Customer Support Service

Answers common questions with eleven local rules and sends unmatched questions to an asynchronous Gemini worker. It also provides authenticated, persistent chat between clients and administrators. PostgreSQL stores questions, replies, conversations, and chat messages.

## Interfaces

| Interface | Behavior |
| --- | --- |
| `POST /api/support/messages` | Accepts a `question` of 2–1,000 characters after trimming. Returns `200` with a rule answer or `202` with a pending message |
| `GET /api/support/messages` | Returns the current user's most recent 50 messages in chronological order |
| `GET /api/support/conversations` | Returns a client's conversation or up to 100 conversations for an administrator |
| `GET /api/support/conversations/{id}/messages` | Returns up to 100 messages to the owning client or an administrator |
| `/ws/chat` | Receives `chat.send` with the conversation ID, client message ID, and body. Sends `chat.message` after persistence |

A client's first chat message can omit the conversation ID. The server derives the sender and role from the access token. Reusing the same client message ID for the same sender preserves the stored message ID. Browser requests use access cookies and CSRF for state-changing HTTP calls.

The AI worker persists the answer, then the publisher posts `SUPPORT_REPLY` to `support.events` using `support.reply`. [WebSocket service](../websocket-service/README.md) delivers the response through `/ws/support`. The provider receives the question after email and phone redaction. Avoid entering sensitive account data into support questions.

## Structure

`controller` owns the HTTP endpoints. `websocket` owns live chat sessions and frames. `service` contains support orchestration, rule matching, and the AI worker. `domain` and `repository` model and persist support messages and chat records. `client` contains the Gemini adapter, and `messaging` publishes completed AI replies.

## Configuration and verification

Copy [`.env.example`](.env.example) to `.env`. Set PostgreSQL, JWT settings, data broker credentials, and allowed origins. Keep the `messaging` profile for realtime support replies. Set `GEMINI_API_KEY` and optionally `GEMINI_MODEL` to enable AI. The in-app unavailable response and local rules work without a provider key.

Run `./mvnw test` or `.\mvnw.cmd test` on Windows. Integration tests use a disposable PostgreSQL database identified by `SUPPORT_TEST_DB_URL`, `SUPPORT_TEST_DB_USER`, and `SUPPORT_TEST_DB_PASSWORD`. The Gemini tests use a local HTTP stub. See the [gateway guide](../reverse-proxy/README.md) and [Azure stack](deploy/azure/README.md).
