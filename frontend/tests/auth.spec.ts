import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

const profile = {
  id: '82d63ee5-4821-4b90-9d3d-e4c3a14579a2', username: 'andrei',
  firstName: 'Andrei', lastName: 'Popescu', email: 'andrei@example.ro', role: 'CLIENT',
}
const password = 'Test-energy-2026!'

// Intercept only at the HTTP boundary, preserving the Spring auth-service contract.
// These tests never create accounts in the development database.
async function mockAuth(page: Page, options: { authenticated?: boolean; expired?: boolean; offline?: boolean; role?: string; shortSession?: boolean } = {}) {
  let authenticated = options.authenticated ?? false
  let expired = options.expired ?? false
  let offline = options.offline ?? false
  let logoutFails = false
  const calls: { path: string; body: Record<string, string> | null }[] = []
  const user = { ...profile, role: options.role || 'CLIENT' }
  await page.route('**/api/auth/**', async (route) => {
    const request = route.request()
    const path = new URL(request.url()).pathname.replace('/api/auth/', '')
    if (offline) return route.abort('failed')
    const body = request.postDataJSON() as Record<string, string> | null
    calls.push({ path, body })
    if (path === 'csrf') return route.fulfill({ json: { token: 'test-csrf', headerName: 'X-XSRF-TOKEN', parameterName: '_csrf' } })
    if (request.method() === 'POST' && request.headers()['x-xsrf-token'] !== 'test-csrf') {
      return route.fulfill({ status: 403, json: { status: 403, message: 'Missing CSRF' } })
    }
    if (path === 'me') return route.fulfill({ status: authenticated && !expired ? 200 : 401, json: authenticated && !expired ? user : { message: 'Unauthorized' } })
    if (path === 'refresh') {
      if (!authenticated) return route.fulfill({ status: 401, json: { message: 'Unauthorized' } })
      expired = false
      return route.fulfill({ json: { user, expiresIn: options.shortSession ? 2 : 900 } })
    }
    if (path === 'login') {
      if (body?.username !== profile.username || body?.password !== password) {
        return route.fulfill({ status: 401, json: { status: 401, message: 'Invalid credentials' } })
      }
      authenticated = true
      return route.fulfill({
        headers: { 'Set-Cookie': 'access_token=test-http-only; HttpOnly; Path=/; SameSite=Lax' },
        json: { user, expiresIn: options.shortSession ? 2 : 900 },
      })
    }
    if (path === 'register') {
      if (body?.username === 'taken') return route.fulfill({ status: 409, json: { status: 409, message: 'Username is already in use.', errors: { username: 'Username is already in use.' } } })
      if (body?.username === 'email-taken') return route.fulfill({ status: 409, json: { status: 409, message: 'Email is already in use.', errors: { email: 'Email is already in use.' } } })
      return route.fulfill({ status: 201, json: { ...user, ...body, password: undefined } })
    }
    if (path === 'logout') {
      if (logoutFails) return route.fulfill({ status: 503, json: { message: 'Unavailable' } })
      authenticated = false
      return route.fulfill({ status: 204, headers: { 'Set-Cookie': 'access_token=; Max-Age=0; Path=/' } })
    }
    return route.fulfill({ status: 404, json: { message: 'Not found' } })
  })
  return {
    calls,
    setOffline: (value: boolean) => { offline = value },
    setLogoutFails: (value: boolean) => { logoutFails = value },
    setAuthenticated: (value: boolean) => { authenticated = value },
  }
}

async function logIn(page: Page) {
  await page.getByLabel('Nume de utilizator', { exact: true }).fill(profile.username)
  await page.getByLabel('Parolă', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Autentifică-te', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Bine ai venit, Andrei.' })).toBeVisible()
}

async function fillRegistration(page: Page, username = profile.username) {
  await page.getByLabel('Prenume', { exact: true }).fill(profile.firstName)
  await page.getByLabel('Nume', { exact: true }).fill(profile.lastName)
  await page.getByLabel('Nume de utilizator', { exact: true }).fill(username)
  await page.getByLabel('Adresă de email', { exact: true }).fill(profile.email)
  await page.getByLabel('Parolă', { exact: true }).fill(password)
  await page.getByLabel('Confirmă parola', { exact: true }).fill(password)
}

test('protected page redirects; validates empty login and toggles password visibility', async ({ page }) => {
  const api = await mockAuth(page)
  await page.goto('/')
  await expect(page).toHaveURL('/login')
  await page.getByRole('button', { name: 'Autentifică-te', exact: true }).click()
  await expect(page.getByText('Introdu numele de utilizator.')).toBeVisible()
  await expect(page.getByLabel('Nume de utilizator')).toBeFocused()
  expect(api.calls.filter((call) => call.path === 'login')).toHaveLength(0)
  await page.getByLabel('Parolă', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Arată parolă', exact: true }).click()
  await expect(page.getByLabel('Parolă', { exact: true })).toHaveAttribute('type', 'text')
  await page.getByRole('button', { name: 'Ascunde parolă', exact: true }).click()
  await expect(page.getByLabel('Parolă', { exact: true })).toHaveAttribute('type', 'password')
})

test('login, reload restoration, public route guard and logout work without browser token storage', async ({ page }) => {
  const api = await mockAuth(page)
  await page.goto('/login')
  await logIn(page)
  await expect(page.getByText(profile.email, { exact: true })).toBeVisible()
  await expect(page.getByRole('main')).toContainText('Client')
  expect(await page.evaluate(() => ({ local: { ...localStorage }, session: { ...sessionStorage }, cookies: document.cookie }))).toEqual({ local: {}, session: {}, cookies: '' })
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Bine ai venit, Andrei.' })).toBeVisible()
  await page.goto('/register')
  await expect(page).toHaveURL('/')
  await page.getByRole('button', { name: 'Deconectează-te' }).click()
  await expect(page).toHaveURL('/login')
  expect(api.calls.some((call) => call.path === 'logout')).toBe(true)
  await page.goto('/')
  await expect(page).toHaveURL('/login')
})

test('invalid credentials remain on the login page with a useful error', async ({ page }) => {
  await mockAuth(page)
  await page.goto('/login')
  await page.getByLabel('Nume de utilizator', { exact: true }).fill(profile.username)
  await page.getByLabel('Parolă', { exact: true }).fill('wrong-password')
  await page.getByRole('button', { name: 'Autentifică-te', exact: true }).click()
  await expect(page.getByRole('alert')).toHaveText('Numele de utilizator sau parola este incorectă.')
  await expect(page).toHaveURL('/login')
})

test('registration validates matching passwords and sends the backend profile shape', async ({ page }) => {
  const api = await mockAuth(page)
  await page.goto('/register')
  await fillRegistration(page)
  await page.getByLabel('Confirmă parola', { exact: true }).fill('different-password')
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(page.getByText('Parolele nu coincid.')).toBeVisible()
  expect(api.calls.filter((call) => call.path === 'register')).toHaveLength(0)
  await page.getByLabel('Confirmă parola', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(page).toHaveURL('/login')
  await expect(page.getByRole('status')).toContainText('Contul tău a fost creat.')
  await expect(page.getByLabel('Nume de utilizator', { exact: true })).toHaveValue(profile.username)
  expect(api.calls.find((call) => call.path === 'register')?.body).toEqual({ username: profile.username, firstName: profile.firstName, lastName: profile.lastName, email: profile.email, password })
  await logIn(page)
})

test('registration conflict preserves the form so the username can be corrected', async ({ page }) => {
  await mockAuth(page)
  await page.goto('/register')
  await fillRegistration(page, 'taken')
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(page.getByRole('alert')).toContainText('Numele de utilizator este deja folosit.')
  await expect(page.getByLabel('Nume de utilizator', { exact: true })).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByLabel('Adresă de email')).toHaveValue(profile.email)
  await expect(page).toHaveURL('/register')
})

test('expired access is restored with one refresh, including React StrictMode', async ({ page }) => {
  const api = await mockAuth(page, { authenticated: true, expired: true, role: 'ADMIN' })
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Bine ai venit, Andrei.' })).toBeVisible()
  expect(api.calls.filter((call) => call.path === 'refresh')).toHaveLength(1)
  await expect(page.getByRole('main')).toContainText('Administrator')
})

test('network failure offers retry and does not discard an authenticated session', async ({ page }) => {
  const api = await mockAuth(page, { authenticated: true, offline: true })
  await page.goto('/')
  await expect(page.getByRole('alert')).toContainText('Nu putem contacta serverul')
  api.setOffline(false)
  await page.getByRole('button', { name: 'Încearcă din nou' }).click()
  await expect(page.getByRole('heading', { name: 'Bine ai venit, Andrei.' })).toBeVisible()
})

test('a failed logout preserves the profile and can be retried', async ({ page }) => {
  const api = await mockAuth(page, { authenticated: true })
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Bine ai venit, Andrei.' })).toBeVisible()
  api.setLogoutFails(true)
  await page.getByRole('button', { name: 'Deconectează-te' }).click()
  await expect(page.getByRole('alert')).toContainText('momentan indisponibil')
  await expect(page).toHaveURL('/')
  api.setLogoutFails(false)
  await page.getByRole('button', { name: 'Deconectează-te' }).click()
  await expect(page).toHaveURL('/login')
})

test('session renewal continues after failed logout and redirects if refresh expires', async ({ page }) => {
  const api = await mockAuth(page, { shortSession: true })
  await page.clock.install()
  await page.goto('/login')
  await logIn(page)
  api.setLogoutFails(true)
  await page.getByRole('button', { name: 'Deconectează-te' }).click()
  await expect(page.getByRole('alert')).toBeVisible()
  const initialRefreshes = api.calls.filter((call) => call.path === 'refresh').length
  await page.clock.fastForward(1700)
  // The installed clock keeps running in real time, so a refresh may already be due when the
  // count is taken; what matters is that renewal keeps going after the failed logout.
  await expect.poll(() => api.calls.filter((call) => call.path === 'refresh').length).toBeGreaterThan(initialRefreshes)
  await expect(page.getByRole('heading', { name: 'Bine ai venit, Andrei.' })).toBeVisible()
  api.setAuthenticated(false)
  await page.clock.fastForward(1700)
  await expect(page).toHaveURL('/login')
})

test('pages fit the viewport and render the generated illustration', async ({ page }, testInfo) => {
  await mockAuth(page)
  for (const path of ['/login', '/register']) {
    await page.goto(path)
    await expect(page.getByRole('button', { name: path === '/login' ? 'Autentifică-te' : 'Creează contul', exact: true })).toBeVisible()
    await page.evaluate(() => document.fonts.ready)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    if (testInfo.project.name === 'desktop') {
      const image = page.locator('.energy-home')
      await expect(image).toBeVisible()
      await expect.poll(() => image.evaluate((node) => (node as HTMLImageElement).naturalWidth)).toBeGreaterThan(0)
    }
    await page.screenshot({ path: testInfo.outputPath(`${path.slice(1)}.png`), fullPage: true })
  }
  await page.goto('/login')
  await logIn(page)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.screenshot({ path: testInfo.outputPath('home.png'), fullPage: true })
})
