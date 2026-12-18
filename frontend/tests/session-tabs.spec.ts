import { expect, test } from '@playwright/test'
import type { BrowserContext } from '@playwright/test'

const admin = { id: '10000000-0000-4000-8000-000000000001', username: 'admin1', firstName: 'Alexandru',
  lastName: 'Popescu', email: 'admin1@example.ro', role: 'ADMIN' }
const client = { id: '10000000-0000-4000-8000-000000000003', username: 'client1', firstName: 'Andrei',
  lastName: 'Pop', email: 'client1@example.ro', role: 'CLIENT' }

// Both tabs share one cookie jar, like two tabs of the same browser profile.
async function mockServer(context: BrowserContext, current: () => typeof admin) {
  await context.routeWebSocket((url) => url.pathname.startsWith('/ws/'), () => {})
  await context.route((url) => url.pathname.startsWith('/api/'), (route) => {
    const url = route.request().url()
    if (url.endsWith('/api/auth/csrf')) return route.fulfill({ json: { token: 'test-csrf', headerName: 'X-XSRF-TOKEN' } })
    if (url.endsWith('/api/auth/me')) return route.fulfill({ json: current() })
    if (url.includes('/api/devices') || url.includes('/api/users'))
      return route.fulfill({ json: { content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 } })
    return route.fulfill({ json: [] })
  })
}

test('a tab follows the user signed in from another tab of the same browser', async ({ browser }) => {
  const context = await browser.newContext()
  let signedIn = admin
  await mockServer(context, () => signedIn)
  try {
    const adminTab = await context.newPage()
    await adminTab.goto('/')
    const adminNav = adminTab.getByRole('navigation', { name: 'Navigare principală' })
    await expect(adminNav).toContainText('Chat clienți')

    // The cookie now belongs to the client: a login in the second tab announces it.
    signedIn = client
    const clientTab = await context.newPage()
    await clientTab.goto('/')
    await expect(clientTab.getByRole('navigation', { name: 'Navigare principală' })).toContainText('Chat administrator')

    await expect(adminNav).toContainText('Chat administrator')
    await expect(adminNav).not.toContainText('Utilizatori')
  } finally {
    await context.close()
  }
})
