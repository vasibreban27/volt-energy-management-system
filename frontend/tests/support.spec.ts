import { expect, test } from '@playwright/test'
import type { WebSocketRoute } from '@playwright/test'

const userId = '10000000-0000-4000-8000-000000000003'

async function mockAuth(page: import('@playwright/test').Page) {
  await page.routeWebSocket('**/ws/alerts', () => {})
  await page.route('**/api/consumption/alerts', (route) => route.fulfill({ json: [] }))
  await page.route('**/api/auth/**', (route) => route.fulfill({ json:
    route.request().url().endsWith('/csrf')
      ? { token: 'test-csrf', headerName: 'X-XSRF-TOKEN' }
      : { id: userId, username: 'client', firstName: 'Ana', lastName: 'Pop',
        email: 'ana@example.ro', role: 'CLIENT' },
  }))
}

test('known question gets its rule answer directly from HTTP', async ({ page }) => {
  await mockAuth(page)
  await page.routeWebSocket('**/ws/support', () => { /* Keep the channel open. */ })
  await page.route('**/api/support/messages', (route) => route.fulfill({ json:
    route.request().method() === 'GET' ? [] : {
      id: '30000000-0000-4000-8000-000000000001', userId,
      question: 'Unde văd dispozitivele mele?', answer: 'Deschide Dispozitivele mele.',
      source: 'RULE', status: 'ANSWERED', createdAt: '2026-12-11T10:00:00Z',
      answeredAt: '2026-12-11T10:00:00Z',
    },
  }))

  await page.goto('/support')
  await page.getByRole('textbox', { name: 'Întrebarea ta' }).fill('Unde văd dispozitivele mele?')
  await page.getByRole('button', { name: 'Trimite întrebarea' }).click()
  await expect(page.getByRole('region', { name: 'Conversație de suport' })).toContainText('Deschide Dispozitivele mele.')
  await expect(page.locator('.support-exchange')).toHaveCount(1)
})

test('AI answer arrives once through WebSocket without refresh', async ({ page }) => {
  let socket: WebSocketRoute | undefined
  let historyRequests = 0
  await mockAuth(page)
  await page.routeWebSocket('**/ws/support', (route) => { socket = route })
  await page.route('**/api/support/messages', (route) => {
    if (route.request().method() === 'GET') {
      historyRequests += 1
      return route.fulfill({ json: [] })
    }
    return route.fulfill({ status: 202, json: {
      id: '30000000-0000-4000-8000-000000000002', userId,
      question: 'De ce fluctuează tensiunea?', answer: null, source: null,
      status: 'PENDING', createdAt: '2026-12-11T10:01:00Z', answeredAt: null,
    } })
  })

  await page.goto('/support')
  await expect.poll(() => Boolean(socket)).toBe(true)
  await expect.poll(() => historyRequests).toBeGreaterThanOrEqual(2)
  await page.getByRole('textbox', { name: 'Întrebarea ta' }).fill('De ce fluctuează tensiunea?')
  await page.getByRole('button', { name: 'Trimite întrebarea' }).click()
  await expect(page.getByRole('region', { name: 'Conversație de suport' })).toContainText('Pregătesc răspunsul')
  const answer = {
    type: 'SUPPORT_REPLY', id: '30000000-0000-4000-8000-000000000002', userId,
    question: 'De ce fluctuează tensiunea?', answer: 'Verifică alimentarea dispozitivului.',
    source: 'AI', status: 'ANSWERED', createdAt: '2026-12-11T10:01:00Z',
    answeredAt: '2026-12-11T10:01:01Z',
  }
  socket!.send(JSON.stringify(answer))
  await expect(page.getByRole('region', { name: 'Conversație de suport' })).toContainText(answer.answer)
  socket!.send(JSON.stringify(answer))
  socket!.send(JSON.stringify({ ...answer, id: 'foreign', userId: 'other' }))
  await expect(page.locator('.support-exchange')).toHaveCount(1)
  await expect(page).toHaveURL(/\/support$/)
})

test('restoring the page reloads a missed AI answer and reconnects the socket', async ({ page }) => {
  let answered = false
  let connections = 0
  await mockAuth(page)
  await page.routeWebSocket('**/ws/support', () => { connections += 1 })
  const message = {
    id: '30000000-0000-4000-8000-000000000003', userId,
    question: 'Ce face aplicația?', answer: 'Arată consumul dispozitivelor.',
    source: 'AI', status: 'ANSWERED', createdAt: '2026-12-11T10:02:00Z',
    answeredAt: '2026-12-11T10:02:10Z',
  }
  await page.route('**/api/support/messages', (route) => route.fulfill({
    status: route.request().method() === 'GET' ? 200 : 202,
    json: route.request().method() === 'GET'
      ? answered ? [message] : []
      : { ...message, answer: null, source: null, status: 'PENDING', answeredAt: null },
  }))

  await page.goto('/support')
  await page.getByRole('textbox', { name: 'Întrebarea ta' }).fill(message.question)
  await page.getByRole('button', { name: 'Trimite întrebarea' }).click()
  await expect(page.getByRole('region', { name: 'Conversație de suport' })).toContainText('Pregătesc răspunsul')
  answered = true
  await page.evaluate(() => window.dispatchEvent(new PageTransitionEvent('pageshow', { persisted: true })))
  await expect(page.getByRole('region', { name: 'Conversație de suport' })).toContainText(message.answer)
  await expect.poll(() => connections).toBeGreaterThanOrEqual(2)
  await expect(page.locator('.support-exchange')).toHaveCount(1)
})
