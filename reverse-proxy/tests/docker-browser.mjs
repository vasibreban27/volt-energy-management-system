import { createRequire } from 'node:module'

const require = createRequire(new URL('../../frontend/package.json', import.meta.url))
const { chromium, expect } = require('@playwright/test')
const browser = await chromium.launch({
  channel: process.env.PLAYWRIGHT_CHANNEL || (process.platform === 'win32' ? 'msedge' : undefined),
})

try {
  const page = await browser.newPage({ baseURL: process.env.EMS_BASE_URL })
  const password = 'SmokePassword123!'
  async function login(username) {
    await page.goto('/login')
    await page.getByLabel('Nume de utilizator').fill(username)
    await page.getByLabel('Parolă', { exact: true }).fill(password)
    await page.getByRole('button', { name: 'Autentifică-te', exact: true }).click()
    await expect(page).toHaveURL(process.env.EMS_BASE_URL + '/')
  }

  await login('smoke-admin')
  await page.getByRole('link', { name: 'Deschide profilul meu' }).click()
  await page.getByLabel('Prenume', { exact: true }).fill('Updated')
  await page.getByRole('button', { name: 'Salvează modificările', exact: true }).click()
  await expect(page.getByText('Profilul a fost actualizat.')).toBeVisible()
  await expect(page.locator('.header-user-name')).toHaveText('Updated Admin')
  await expect(page.getByRole('combobox', { name: 'Rol', exact: true })).toHaveCount(0)
  await page.goto('/admin/users/new')
  await page.getByLabel('Prenume', { exact: true }).fill('Docker')
  await page.getByLabel('Nume', { exact: true }).fill('Client')
  await page.getByLabel('Nume de utilizator', { exact: true }).fill('docker-ui-client')
  await page.getByLabel('Adresă de email', { exact: true }).fill('docker-ui-client@example.ro')
  await page.getByLabel('Parolă', { exact: true }).fill(password)
  await page.getByLabel('Confirmă parola', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(page.getByRole('heading', { name: 'Docker Client.' })).toBeVisible()
  const userId = new URL(page.url()).pathname.split('/').at(-1)
  await expect(page.locator('.header-user-name')).toHaveText('Updated Admin')

  await page.goto('/admin/devices/new')
  await page.getByLabel('Nume dispozitiv', { exact: true }).fill('Docker browser meter')
  await page.getByLabel('Consum maxim pe oră (kWh)', { exact: true }).fill('7,5')
  await page.getByRole('button', { name: 'Creează dispozitivul' }).click()
  await expect(page.getByRole('heading', { name: 'Docker browser meter.' })).toBeVisible()
  const deviceId = new URL(page.url()).pathname.split('/').at(-1)
  await expect(page.getByRole('combobox', { name: 'Utilizator', exact: true })).toBeVisible()
  const ownerSearch = page.getByRole('search', { name: 'Caută utilizator pentru asociere' })
  await ownerSearch.getByRole('searchbox').fill('docker-ui-client@example.ro')
  await ownerSearch.getByRole('button', { name: 'Caută', exact: true }).click()
  await expect(page.locator(`option[value="${userId}"]`)).toBeAttached()
  await page.getByRole('combobox', { name: 'Utilizator', exact: true }).selectOption(userId)
  await Promise.all([
    page.waitForResponse(response => response.url().endsWith(`/api/devices/${deviceId}/user`)
      && response.request().method() === 'PUT' && response.status() === 200),
    page.getByRole('button', { name: 'Salvează asocierea', exact: true }).click(),
  ])
  await page.goto('/admin/devices')
  const row = page.getByRole('row').filter({ hasText: 'Docker browser meter' })
  await expect(row.getByRole('link', { name: 'Docker Client', exact: true })).toBeVisible()
  await expect(row).not.toContainText(deviceId)
  await expect(row).not.toContainText(userId)
  await page.getByRole('button', { name: 'Deconectează-te', exact: true }).click()
  await expect(page).toHaveURL(process.env.EMS_BASE_URL + '/login')

  await login('docker-ui-client')
  await page.getByRole('link', { name: 'Profilul meu', exact: true }).click()
  await page.getByLabel('Prenume', { exact: true }).fill('Dana')
  await page.getByLabel('Nume', { exact: true }).fill('Popescu')
  await page.getByLabel('Nume de utilizator', { exact: true }).fill('docker-ui-client-updated')
  await page.getByLabel('Adresă de email', { exact: true }).fill('docker-ui-client-updated@example.ro')
  await page.getByRole('button', { name: 'Salvează modificările', exact: true }).click()
  await expect(page.getByText('Profilul a fost actualizat.')).toBeVisible()
  await expect(page.locator('.header-user-name')).toHaveText('Dana Popescu')
  if (process.env.EMS_SCREENSHOT_PATH)
    await page.screenshot({ path: process.env.EMS_SCREENSHOT_PATH.replace('.png', '-profile.png'), fullPage: true })
  await page.getByRole('button', { name: 'Deconectează-te', exact: true }).click()
  await login('docker-ui-client-updated')
  await page.goto('/devices')
  await expect(page.getByText('Docker browser meter', { exact: true })).toBeVisible()
  await page.goto(`/devices/${deviceId}/edit`)
  await page.getByLabel('Nume dispozitiv', { exact: true }).fill('Updated from Docker browser')
  await page.getByRole('button', { name: 'Salvează modificările', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Updated from Docker browser.' })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Updated from Docker browser.' })).toBeVisible()
  if (process.env.EMS_SCREENSHOT_PATH) await page.screenshot({ path: process.env.EMS_SCREENSHOT_PATH, fullPage: true })
  console.log('Browser flow passed: admin/client profile updates, renamed-account login, device CRUD and owner names.')
} finally {
  await browser.close()
}
