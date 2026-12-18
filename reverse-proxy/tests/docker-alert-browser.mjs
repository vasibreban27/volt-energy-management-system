import assert from 'node:assert/strict'
import { createPrivateKey, createSign } from 'node:crypto'
import { createRequire } from 'node:module'

const require = createRequire(new URL('../../frontend/package.json', import.meta.url))
const { chromium, expect } = require('@playwright/test')
const browser = await chromium.launch({
  channel: process.env.PLAYWRIGHT_CHANNEL || (process.platform === 'win32' ? 'msedge' : undefined),
})

const baseURL = process.env.EMS_BASE_URL
const brokerURL = process.env.EMS_BROKER_URL
const userId = process.env.EMS_TEST_USER_ID
const deviceId = process.env.EMS_TEST_DEVICE_ID
const encoded = (value) => Buffer.from(JSON.stringify(value)).toString('base64url')
const now = Math.floor(Date.now() / 1000)
// Sign like auth-service (RS256) with the key the harness gave auth-service.
const signingInput = `${encoded({ alg: 'RS256', typ: 'JWT' })}.${encoded({
  sub: userId, iss: process.env.EMS_TEST_JWT_ISSUER, role: 'CLIENT', token_type: 'access',
  iat: now, exp: now + 3600,
})}`
const privateKey = createPrivateKey({
  key: Buffer.from(process.env.EMS_TEST_JWT_PRIVATE_KEY, 'base64'), format: 'der', type: 'pkcs8',
})
const signature = createSign('RSA-SHA256').update(signingInput).sign(privateKey).toString('base64url')
const token = `${signingInput}.${signature}`

async function publishReading(deviceId, timestamp, energyKwh) {
  const response = await fetch(`${brokerURL}/api/exchanges/%2F/meter.readings.exchange/publish`, {
    method: 'POST',
    headers: {
      Authorization: `Basic ${Buffer.from(`${process.env.EMS_RABBIT_USER}:${process.env.EMS_RABBIT_PASSWORD}`).toString('base64')}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      properties: { content_type: 'application/json' },
      routing_key: 'meter.readings',
      payload: JSON.stringify({ timestamp, device_id: deviceId, measurement_value: energyKwh }),
      payload_encoding: 'string',
    }),
  })
  assert.equal(response.status, 200, 'RabbitMQ management API must accept the measurement')
  assert.equal((await response.json()).routed, true, 'Measurement must reach the monitoring queue')
}

try {
  const page = await browser.newPage({ baseURL })
  page.setDefaultTimeout(120_000)
  page.on('pageerror', (error) => console.error('Browser page error:', error.message))
  page.on('console', (message) => {
    if (message.type() === 'error') console.error('Browser console error:', message.text())
  })
  page.on('requestfailed', (request) => console.error('Browser request failed:', request.url(), request.failure()?.errorText))
  await page.context().addCookies([{
    name: 'access_token', value: token, url: baseURL, httpOnly: true, secure: false, sameSite: 'Lax',
  }])
  await page.route('**/api/auth/**', (route) => route.fulfill({ json: {
    id: userId, username: 'alert-client', firstName: 'Alert', lastName: 'Client',
    email: 'alert-client@example.ro', role: 'CLIENT',
  } }))
  await page.route('**/api/devices?**', (route) => route.fulfill({ json: {
    content: [{ id: deviceId, name: 'Alert test meter', maxConsumption: 0.5, userId }],
    page: 0, size: 100, totalElements: 1, totalPages: 1,
  } }))
  const socketEvents = []
  const sockets = []
  let historyRequests = 0
  page.on('websocket', (socket) => {
    if (!socket.url().endsWith('/ws/alerts')) return
    sockets.push(socket)
    socket.on('framereceived', ({ payload }) => {
      try { socketEvents.push(JSON.parse(payload.toString())) } catch { /* malformed event fails assertions below */ }
    })
  })
  page.on('response', (response) => {
    if (response.url().endsWith('/api/consumption/alerts') && response.status() === 200)
      historyRequests += 1
  })

  await page.goto('/consumption', { timeout: 120_000 })
  await expect.poll(() => sockets.length, { timeout: 120_000 }).toBeGreaterThan(0).catch(async (error) => {
    console.error('Browser state:', page.url(), (await page.locator('body').innerText({ timeout: 10_000 })).slice(0, 500))
    throw error
  })
  await expect.poll(() => historyRequests, { timeout: 120_000 }).toBeGreaterThanOrEqual(2)
  console.log('Authenticated browser and WebSocket connected.')

  const hourStart = new Date()
  hourStart.setUTCMinutes(0, 0, 0)
  const date = hourStart.toISOString().slice(0, 10)
  const hour = hourStart.getUTCHours()
  const dailyURL = `/api/consumption/daily?deviceId=${deviceId}&date=${date}`
  await expect.poll(async () => (await page.request.get(dailyURL, { timeout: 120_000 })).status(),
    { timeout: 180_000 }).toBe(200)
  async function hourlyTotal() {
    const response = await page.request.get(dailyURL, { timeout: 120_000 })
    assert.equal(response.status(), 200)
    return (await response.json()).hourlyConsumption[hour].energyKwh
  }
  async function alertHistory() {
    const response = await page.request.get('/api/consumption/alerts', { timeout: 120_000 })
    assert.equal(response.status(), 200)
    return response.json()
  }
  const at = (minute) => new Date(hourStart.getTime() + minute * 60_000).toISOString()
  assert.deepEqual(await alertHistory(), [])
  await publishReading(deviceId, at(5), 0.1)
  await expect.poll(hourlyTotal, { timeout: 180_000 }).toBe(0.1)
  await publishReading(deviceId, at(10), 0.2)
  await expect.poll(hourlyTotal, { timeout: 180_000 }).toBe(0.3)
  assert.deepEqual(await alertHistory(), [], 'No alert before crossing the threshold')

  const sentAt = Date.now()
  await publishReading(deviceId, at(15), 0.3)
  await expect.poll(hourlyTotal, { timeout: 180_000 }).toBe(0.6)
  await expect.poll(() => socketEvents.length, { timeout: 120_000 }).toBe(1)
  await expect(page.getByRole('region', { name: 'Alerte de consum' })).toContainText('0,6 kWh')
  const elapsedMs = Date.now() - sentAt
  const events = socketEvents.filter((event) => event.type === 'OVERCONSUMPTION')
  assert.equal(events.length, 1)
  assert.equal(events[0].deviceId, deviceId)
  assert.equal(events[0].userId, userId)
  assert.equal(events[0].energyKwh, 0.6)
  assert.equal(events[0].thresholdKwh, 0.5)
  const alerts = await alertHistory()
  assert.equal(alerts.length, 1)
  assert.equal(alerts[0].id, events[0].id)
  assert.equal(page.url(), baseURL + '/consumption', 'The alert must appear without a page refresh')

  await publishReading(deviceId, at(15), 0.3)
  await new Promise((resolve) => setTimeout(resolve, 1500))
  assert.equal(await hourlyTotal(), 0.6, 'The same reading must not be added twice')
  assert.equal((await alertHistory()).length, 1, 'Only one alert per device and hour')
  assert.equal(socketEvents.length, 1, 'The duplicate reading must not create another socket event')
  assert.equal(await page.locator('.alert-item').count(), 1)
  console.log(`Alert path passed: RabbitMQ -> monitoring 0.6 kWh -> alert outbox -> real WebSocket -> browser in ${elapsedMs} ms; duplicate ignored.`)
} finally {
  await browser.close()
}
