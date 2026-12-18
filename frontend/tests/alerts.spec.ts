import { expect, test } from '@playwright/test'
import type { WebSocketRoute } from '@playwright/test'

const userId = '10000000-0000-4000-8000-000000000003'
const deviceId = '20000000-0000-4000-8000-000000000001'

test('alerts arrive through WebSocket without refresh and appear once', async ({ page }) => {
  let socket: WebSocketRoute | undefined
  let historyRequests = 0
  let history: unknown[] = []
  await page.routeWebSocket('**/ws/alerts', (route) => { socket = route })
  await page.route('**/api/auth/**', (route) => route.fulfill({ json: {
    id: userId, username: 'client', firstName: 'Ana', lastName: 'Pop',
    email: 'ana@example.ro', role: 'CLIENT',
  } }))
  await page.route('**/api/devices?**', (route) => route.fulfill({ json: {
    content: [], page: 0, size: 100, totalElements: 0, totalPages: 0,
  } }))
  await page.route('**/api/consumption/alerts', (route) => {
    historyRequests += 1
    return route.fulfill({ json: history })
  })

  await page.goto('/consumption')
  await expect.poll(() => Boolean(socket)).toBe(true)
  await expect.poll(() => historyRequests).toBeGreaterThanOrEqual(2)
  const alert = {
    type: 'OVERCONSUMPTION', id: '30000000-0000-4000-8000-000000000001',
    userId, deviceId, hourStart: '2026-11-21T10:00:00Z',
    energyKwh: 0.6, thresholdKwh: 0.5, createdAt: '2026-11-21T10:20:00Z',
  }
  socket!.send(JSON.stringify(alert))
  const bell = page.getByRole('button', { name: 'Notificări, 1 necitite' })
  await expect(bell).toBeVisible()
  await expect(bell).toHaveClass(/notifications-trigger--unread/)
  await expect(page.getByRole('region', { name: 'Notificări de consum' })).toHaveCount(0)
  socket!.send(JSON.stringify(alert))
  socket!.send(JSON.stringify({ ...alert, id: '30000000-0000-4000-8000-000000000002', userId: 'other' }))
  await bell.click()
  await expect(page.locator('.notification-item')).toHaveCount(1)
  await expect(page.getByRole('region', { name: 'Notificări de consum' })).toContainText('0,6 kWh')
  await expect(page.getByRole('button', { name: 'Notificări', exact: true })).not.toHaveClass(/notifications-trigger--unread/)
  await expect(page.getByRole('link', { name: 'Vezi consumul' })).toHaveAttribute(
    'href', `/consumption?deviceId=${deviceId}`,
  )
  history = [alert]
  await page.reload()
  await expect(page.getByRole('button', { name: 'Notificări', exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Notificări', exact: true })).not.toHaveClass(/notifications-trigger--unread/)
  await page.getByRole('button', { name: 'Notificări', exact: true }).click()
  await expect(page.locator('.notification-item')).toHaveCount(1)
  for (let index = 2; index <= 13; index++) {
    socket!.send(JSON.stringify({
      ...alert,
      id: `30000000-0000-4000-8000-${String(index).padStart(12, '0')}`,
      createdAt: `2026-11-21T10:${String(index + 20).padStart(2, '0')}:00Z`,
    }))
  }
  await expect(page.locator('.notification-item')).toHaveCount(13)
  expect(await page.locator('.notifications-list').evaluate((list) => list.scrollHeight > list.clientHeight)).toBe(true)
  const menu = await page.getByRole('region', { name: 'Notificări de consum' }).boundingBox()
  expect(menu).not.toBeNull()
  expect(menu!.x).toBeGreaterThanOrEqual(0)
  expect(menu!.x + menu!.width).toBeLessThanOrEqual(page.viewportSize()!.width)
  await expect(page.locator('.alerts-panel')).toHaveCount(0)
})

test('administrators see every client alert with the device name', async ({ page }) => {
  let socket: WebSocketRoute | undefined
  await page.routeWebSocket('**/ws/alerts', (route) => { socket = route })
  await page.route('**/api/auth/**', (route) => route.fulfill({ json: {
    id: '10000000-0000-4000-8000-000000000001', username: 'admin1', firstName: 'Alexandru',
    lastName: 'Popescu', email: 'admin@example.ro', role: 'ADMIN',
  } }))
  await page.route('**/api/devices?**', (route) => route.fulfill({ json: {
    content: [{
      id: deviceId, name: 'Boiler bucătărie', description: null, address: null, maxConsumption: 0.5,
      userId, createdAt: '2026-11-01T10:00:00Z', updatedAt: '2026-11-01T10:00:00Z',
    }],
    page: 0, size: 100, totalElements: 1, totalPages: 1,
  } }))
  let historyRequests = 0
  await page.route('**/api/consumption/alerts', (route) => {
    historyRequests += 1
    return route.fulfill({ json: [] })
  })
  // The device table looks up owners; answer it so no request reaches a real backend.
  await page.route('**/api/users/**', (route) => route.fulfill({ json: {
    id: userId, username: 'client1', firstName: 'Andrei', lastName: 'Pop', email: 'c@example.ro', role: 'CLIENT',
  } }))
  await page.route('**/api/users?**', (route) => route.fulfill({ json: {
    content: [], page: 0, size: 20, totalElements: 0, totalPages: 0,
  } }))

  await page.goto('/admin/devices')
  await expect.poll(() => Boolean(socket)).toBe(true)
  // History is loaded again once the socket is open, so the alert below is not sent too early.
  await expect.poll(() => historyRequests).toBeGreaterThanOrEqual(2)
  socket!.send(JSON.stringify({
    type: 'OVERCONSUMPTION', id: '30000000-0000-4000-8000-000000000101',
    userId, deviceId, hourStart: '2026-11-21T10:00:00Z',
    energyKwh: 0.6, thresholdKwh: 0.5, createdAt: '2026-11-21T10:20:00Z',
  }))
  const bell = page.getByRole('button', { name: 'Notificări, 1 necitite' })
  await expect(bell).toBeVisible()
  await bell.click()
  await expect(page.locator('.notification-item')).toContainText('Prag depășit · Boiler bucătărie')
})

test('administrator can send a test reading over the device threshold', async ({ page }) => {
  let simulated = 0
  await page.routeWebSocket('**/ws/alerts', () => {})
  await page.route('**/api/auth/**', (route) => {
    if (route.request().url().endsWith('/api/auth/csrf')) {
      return route.fulfill({ json: { token: 'csrf', headerName: 'X-XSRF-TOKEN' } })
    }
    return route.fulfill({ json: {
      id: '10000000-0000-4000-8000-000000000001', username: 'admin1', firstName: 'Alexandru',
      lastName: 'Popescu', email: 'admin@example.ro', role: 'ADMIN',
    } })
  })
  await page.route('**/api/consumption/alerts', (route) => route.fulfill({ json: [] }))
  await page.route(`**/api/devices/${deviceId}`, (route) => route.fulfill({ json: {
    id: deviceId, name: 'Boiler bucătărie', description: null, address: null, maxConsumption: 0.5,
    userId, createdAt: '2026-11-01T10:00:00Z', updatedAt: '2026-11-01T10:00:00Z',
  } }))
  await page.route('**/api/users/**', (route) => route.fulfill({ json: {
    id: userId, username: 'client1', firstName: 'Andrei', lastName: 'Pop', email: 'c@example.ro', role: 'CLIENT',
  } }))
  await page.route('**/api/users?**', (route) => route.fulfill({ json: {
    content: [], page: 0, size: 20, totalElements: 0, totalPages: 0,
  } }))
  await page.route(`**/api/consumption/devices/${deviceId}/simulated-overconsumption`, (route) => {
    simulated += 1
    expect(route.request().method()).toBe('POST')
    expect(route.request().headers()['x-xsrf-token']).toBe('csrf')
    return route.fulfill({ status: 202, json: {
      deviceId, energyKwh: 0.6, thresholdKwh: 0.5, hourTotalBefore: 0, alreadyAlerted: false,
    } })
  })

  await page.goto(`/admin/devices/${deviceId}`)
  await expect(page.getByRole('heading', { name: /Boiler bucătărie/ })).toBeVisible()
  const send = page.getByRole('button', { name: 'Simulează depășirea pragului' })
  await expect(send).toBeEnabled()
  await send.click()
  await expect.poll(() => simulated).toBe(1)
  await expect(page.getByRole('status').filter({ hasText: 'Alerta apare la clopoțel' })).toBeVisible({ timeout: 10_000 })
})
