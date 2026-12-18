# Frontend

Volt is a Romanian-language React and TypeScript application for clients and administrators. Clients manage their assigned devices, view hourly consumption and alerts, and contact support. Administrators manage users, assign meters, and respond to client chats. The administrator home highlights user management as its primary action and groups the remaining workflows in navigation.

## Development

Use Node.js 22, version 22.12 or later within that release line. From this directory:

```sh
npm ci
npm run dev
```

Open [the Vite development server](http://localhost:5173). By default, Vite sends API and WebSocket traffic to the [local Traefik stack](../reverse-proxy/README.md) at port 8000. Set `API_PROXY_TARGET` in a local `.env` to change the gateway. [The example](.env.example) lists per-service overrides for debugging. Use `VITE_GOOGLE_AUTH_BASE_URL=http://localhost:8083` for direct local OAuth redirects. In production, the frontend build uses the public gateway origin.

The Docker image builds the SPA and serves static assets through Nginx. Browser traffic uses same-origin routes behind Traefik. The session provider manages refresh and logout across tabs. HTTP changes made with session cookies send the CSRF header. WebSocket features reconnect and reconcile with HTTP history.

## Structure

| Path | Responsibility |
| --- | --- |
| `src/routes` | Public, authenticated, and administrator routes |
| `src/pages` and `src/components/layout` | Overview, navigation, breadcrumbs, and shared layout |
| `src/features` | Authentication, users, devices, consumption, alerts, and support |
| `src/api` and `src/hooks` | HTTP utilities and shared loading/mutation state |
| `tests` | Playwright scenarios for desktop and mobile |

## Verification

```sh
npm run lint
npm run build
npx playwright install chromium
npm run test:e2e
```

Playwright mocks API and WebSocket contracts for browser workflows. For browser tests against real services, use the [gateway smoke harness](../reverse-proxy/README.md#verification). See the [Azure build configuration](deploy/azure/README.md) for historical deployment settings.
