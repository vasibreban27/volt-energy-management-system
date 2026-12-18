import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

const user = {
  id: '10000000-0000-4000-8000-000000000003',
  username: 'andrei',
  firstName: 'Andrei',
  lastName: 'Popescu',
  email: 'andrei@example.ro',
  role: 'CLIENT',
}
const firstId = '20000000-0000-4000-8000-000000000001'
const secondId = '20000000-0000-4000-8000-000000000002'
const foreignId = '20000000-0000-4000-8000-000000000009'

async function setupApi(page: Page) {
  const requests: URL[] = []
  let empty = false
  let failed = false
  await page.route('**/api/auth/**', (route) =>
    route.fulfill({ json: user }),
  )
  await page.route('**/api/devices?**', (route) => {
    const url = new URL(route.request().url())
    expect(url.searchParams.get('userId')).toBe(user.id)
    return route.fulfill({ json: {
      content: [
        { id: firstId, name: 'Contor electric', userId: user.id },
        { id: secondId, name: 'Boiler electric', userId: user.id },
      ],
      page: 0, size: 100, totalElements: 2, totalPages: 1,
    } })
  })
  await page.route('**/api/consumption/daily?**', (route) => {
    const url = new URL(route.request().url())
    requests.push(url)
    if (failed) return route.fulfill({ status: 503, json: { message: 'Unavailable' } })
    const deviceId = url.searchParams.get('deviceId')!
    return route.fulfill({ json: {
      deviceId,
      date: url.searchParams.get('date'),
      hourlyConsumption: Array.from({ length: 24 }, (_, hour) => ({
        hour,
        energyKwh: empty ? null : hour === 10 ? 1.25 : hour === 11 ? 0 : null,
      })),
    } })
  })
  return {
    requests,
    setEmpty: (value: boolean) => { empty = value },
    setFailed: (value: boolean) => { failed = value },
  }
}

test('a client selects a device and calendar day to inspect hourly consumption', async ({ page }, testInfo) => {
  const api = await setupApi(page)
  await page.goto(`/consumption?deviceId=${foreignId}`)
  await expect(page.getByRole('heading', { name: 'Istoric consum.' })).toBeVisible()
  await expect(page.getByRole('combobox', { name: 'Dispozitiv' })).toHaveValue(firstId)
  await page.getByLabel('Ziua').fill('2026-11-21')
  await expect(page.getByRole('heading', { name: '21 noiembrie 2026' })).toBeVisible()
  await expect(page.locator('.consumption-summary')).toContainText('1,25')
  await expect(page.locator('.consumption-summary')).toContainText('2 din 24')
  await page.getByText('Vezi valorile exacte pentru fiecare oră').click()
  await expect(page.getByRole('row', { name: '10:00 1,25 kWh' })).toBeVisible()
  await expect(page.getByRole('row', { name: '11:00 0 kWh' })).toBeVisible()
  await expect(page.getByRole('row', { name: '12:00 Fără măsurători' })).toBeVisible()
  await page.getByRole('combobox', { name: 'Dispozitiv' }).selectOption(secondId)
  await expect(page).toHaveURL(`/consumption?deviceId=${secondId}`)
  await expect(page.getByRole('heading', { name: '21 noiembrie 2026' })).toBeVisible()
  expect(api.requests.at(-1)?.searchParams.get('deviceId')).toBe(secondId)
  expect(api.requests.at(-1)?.searchParams.get('date')).toBe('2026-11-21')
  expect(api.requests.every((url) => url.searchParams.get('deviceId') !== foreignId)).toBe(true)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth)).toBe(true)
  await page.screenshot({ path: testInfo.outputPath('consumption.png'), fullPage: true })
})

test('empty days and failed requests show useful states and allow retry', async ({ page }) => {
  const api = await setupApi(page)
  api.setEmpty(true)
  await page.goto('/consumption')
  await expect(page.getByRole('heading', { name: 'Nu există măsurători pentru această zi.' })).toBeVisible()
  api.setFailed(true)
  await page.getByRole('button', { name: 'Reîmprospătează consumul' }).click()
  await expect(page.getByRole('alert')).toBeVisible()
  api.setFailed(false)
  api.setEmpty(false)
  await page.getByRole('button', { name: 'Încearcă din nou' }).click()
  await expect(page.locator('.consumption-summary')).toContainText('1,25')
})
