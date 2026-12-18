# Frontend

Volt is a Romanian-language React and TypeScript application for clients and administrators. Clients manage their assigned devices, view hourly consumption and alerts, and contact support. Administrators manage users, assign meters, and respond to client chats. The administrator home highlights user management as its primary action and groups the remaining workflows in navigation.

## Pages and access

| Route | Audience | Purpose |
| --- | --- | --- |
| `/login` | Visitors | Sign in with a username and password or start Google sign-in when configured. |
| `/register` | Visitors | Create a client account with a name, username, email, and password. |
| `/auth/google/callback` | Google sign-in flow | Restore the session created by auth-service or display an authentication error. |
| `/` | Signed-in users | Show a role-specific welcome page with a primary link to devices or user administration. |
| `/profile` | Signed-in users | View and update personal profile details. |
| `/devices` | Signed-in users | List the devices assigned to the signed-in user. |
| `/devices/:deviceId` | Signed-in users | Inspect an assigned meter and its configured threshold. |
| `/devices/:deviceId/edit` | Signed-in users | Update the settings of an assigned meter where the device API permits it. |
| `/consumption` | Signed-in users | Select a device and date and view hourly kWh totals from monitoring. |
| `/support` | Signed-in users | Ask a support question, read the answer, and follow pending replies. |
| `/chat` | Signed-in users | Open a client conversation or respond to client conversations as an administrator. |
| `/admin/users` | Administrators | Search, sort, and paginate accounts and inspect pending deletions. |
| `/admin/users/new` | Administrators | Create a user account with credentials and a selected role. |
| `/admin/users/:userId` | Administrators | Inspect a profile and its device assignments and initiate account deletion. |
| `/admin/users/:userId/edit` | Administrators | Update the profile and role. |
| `/admin/devices` | Administrators | Search and browse the complete meter inventory. |
| `/admin/devices/new` | Administrators | Register a meter and set its hourly consumption threshold. |
| `/admin/devices/:deviceId` | Administrators | Inspect a device, manage its assignment, and run the overconsumption demo. |
| `/admin/devices/:deviceId/edit` | Administrators | Update the device details and threshold. |

The shared navigation provides profile access and a notification panel. The route guards choose the user interface for the current session. Auth, user, device, monitoring, and customer-support backends enforce their corresponding permissions on requests.

## How the UI gets its data

- **Accounts and devices.** The app calls the auth, user, and device APIs for session state, profile updates, inventory, and user assignments.
- **Consumption and notifications.** The chart loads hourly aggregates over HTTP. The notification panel receives live overconsumption alerts on `/ws/alerts` and reconciles them with recent alert history.
- **Support and chat.** The assistant submits questions over HTTP and receives asynchronous replies on `/ws/support`. Live client–administrator conversations use `/ws/chat` and load their stored messages over HTTP.

Administrator and support pages load on first use, so clients download a smaller bundle. Rendering errors show a recovery screen instead of a blank page. After sign-in, the app returns to the page that required it. Tabs take turns refreshing the session (Web Locks API), so two open tabs cannot invalidate each other's refresh token.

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

Playwright mocks API and WebSocket contracts for browser workflows, so CI runs it without a backend. The production image serves the build through Nginx with a Content Security Policy and other security headers, gzip, and long-lived caching for hashed assets. It needs the `VITE_GOOGLE_AUTH_BASE_URL` build argument. For browser tests against real services, use the [gateway smoke harness](../reverse-proxy/README.md#verification). See the [Azure build configuration](deploy/azure/README.md) for historical deployment settings.
