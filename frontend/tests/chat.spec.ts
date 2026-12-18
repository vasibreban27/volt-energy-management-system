import { expect, test } from '@playwright/test'
import type { Browser, Page, WebSocketRoute } from '@playwright/test'

const clientId = '10000000-0000-4000-8000-000000000003'
const adminId = '10000000-0000-4000-8000-000000000004'
const conversationId = '20000000-0000-4000-8000-000000000005'

async function setup(page: Page, id: string, role: 'CLIENT' | 'ADMIN',
  conversations: () => { id: string; clientId: string; clientName: string; updatedAt: string }[],
  messages: () => unknown[]) {
  await page.routeWebSocket('**/ws/alerts', () => {})
  await page.route('**/api/consumption/alerts', (route) => route.fulfill({ json: [] }))
  await page.route('**/api/auth/**', (route) => route.fulfill({ json:
    route.request().url().endsWith('/csrf')
      ? { token: 'test-csrf', headerName: 'X-XSRF-TOKEN' }
      : { id, username: role.toLowerCase(), firstName: 'Test', lastName: role,
        email: `${role.toLowerCase()}@example.ro`, role },
  }))
  await page.route('**/api/support/conversations**', (route) => route.fulfill({ json:
    route.request().url().endsWith('/messages') ? messages() : conversations(),
  }))
}

test('client and admin exchange WebSocket messages in two browsers without refresh or duplicates', async ({ browser }: { browser: Browser }) => {
  const clientContext = await browser.newContext()
  const adminContext = await browser.newContext()
  const client = await clientContext.newPage()
  const admin = await adminContext.newPage()
  const stored: Array<Record<string, string>> = []
  let clientSocket: WebSocketRoute | undefined
  let adminSocket: WebSocketRoute | undefined
  const conversations = () => stored.length ? [{ id: conversationId, clientId, clientName: 'Test CLIENT', updatedAt: '2026-12-11T10:00:00Z' }] : []
  await setup(client, clientId, 'CLIENT', conversations, () => stored)
  await setup(admin, adminId, 'ADMIN', conversations, () => stored)

  function server(route: WebSocketRoute, senderId: string, role: 'CLIENT' | 'ADMIN') {
    route.onMessage((payload) => {
      const request = JSON.parse(String(payload)) as { type: string; clientMessageId: string; body: string }
      expect(request.type).toBe('chat.send')
      const message = { id: `30000000-0000-4000-8000-${String(stored.length + 1).padStart(12, '0')}`,
        conversationId, senderId, senderRole: role, senderName: `Test ${role}`, clientMessageId: request.clientMessageId,
        body: request.body, createdAt: `2026-12-11T10:00:0${stored.length}Z` }
      stored.push(message)
      const event = JSON.stringify({ type: 'chat.message', message })
      clientSocket?.send(event)
      adminSocket?.send(event)
      clientSocket?.send(event)
      adminSocket?.send(event)
    })
  }
  await client.routeWebSocket('**/ws/chat', (route) => { clientSocket = route; server(route, clientId, 'CLIENT') })
  await admin.routeWebSocket('**/ws/chat', (route) => { adminSocket = route; server(route, adminId, 'ADMIN') })
  try {
    await client.goto('/chat')
    await admin.goto('/chat')
    await expect.poll(() => Boolean(clientSocket && adminSocket)).toBe(true)
    await client.getByRole('textbox', { name: 'Mesaj' }).fill('Am nevoie de ajutor')
    await client.getByRole('button', { name: 'Trimite prin WebSocket' }).click()
    await expect(admin.getByRole('navigation', { name: 'Conversații' }).getByRole('button')).toHaveCount(1)
    await expect(admin.getByRole('navigation', { name: 'Conversații' }).getByRole('button')).toContainText('Test CLIENT')
    await admin.getByRole('navigation', { name: 'Conversații' }).getByRole('button').click()
    await expect(admin.getByRole('region', { name: 'Mesaje chat' })).toContainText('Am nevoie de ajutor')
    await expect(admin.getByRole('region', { name: 'Mesaje chat' })).toContainText('Test CLIENT · Client')
    await admin.getByRole('navigation', { name: 'Conversații' }).getByRole('button', { pressed: true }).click()
    await expect(admin.getByRole('region', { name: 'Mesaje chat' })).toContainText('Am nevoie de ajutor')
    await admin.getByRole('textbox', { name: 'Mesaj' }).fill('Te ajut acum')
    await admin.getByRole('button', { name: 'Trimite prin WebSocket' }).click()
    await expect(client.getByRole('region', { name: 'Mesaje chat' })).toContainText('Te ajut acum')
    await expect(client.getByRole('region', { name: 'Mesaje chat' })).toContainText('Test ADMIN · Administrator')
    await expect(client.getByRole('region', { name: 'Mesaje chat' })).toContainText('Tu · Client')
    await expect(client.getByRole('region', { name: 'Mesaje chat' }).locator('.support-bubble')).toHaveCount(2)
    await expect(admin.getByRole('region', { name: 'Mesaje chat' }).locator('.support-bubble')).toHaveCount(2)
    await client.reload()
    await expect(client.getByRole('region', { name: 'Mesaje chat' }).locator('.support-bubble')).toHaveCount(2)
  } finally {
    await clientContext.close()
    await adminContext.close()
  }
})
