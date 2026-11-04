import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

const user = { id: 'google-test-id', username: 'google_123', firstName: 'Ana', lastName: 'Popescu', email: 'ana@example.ro', role: 'CLIENT' }

async function googleApi(page: Page) {
  let authenticated = false
  await page.route('**/api/auth/**', async (route) => {
    const path = new URL(route.request().url()).pathname
    if (path.endsWith('/csrf')) return route.fulfill({ json: { token: 'csrf', headerName: 'X-XSRF-TOKEN' } })
    if (path.endsWith('/me') && authenticated) return route.fulfill({ json: user })
    return route.fulfill({ status: 401, json: { message: 'Unauthorized' } })
  })
  return { signIn: () => { authenticated = true } }
}

test('Google login navigates through backend and restores the HttpOnly session on callback', async ({ page }) => {
  const api = await googleApi(page)
  const errors: string[] = []
  page.on('pageerror', (error) => errors.push(error.message))
  await page.route('http://localhost:8083/oauth2/authorization/google?flow=web', async (route) => {
    expect(route.request().isNavigationRequest()).toBe(true)
    api.signIn()
    return route.fulfill({ status: 303, headers: { Location: 'http://localhost:5173/auth/google/callback' } })
  })
  await page.goto('/login')
  await expect(page.getByRole('link', { name: 'Continuă cu Google' })).toHaveAttribute('href', 'http://localhost:8083/oauth2/authorization/google?flow=web')
  await page.getByRole('link', { name: 'Continuă cu Google' }).click()
  await expect(page).toHaveURL('/')
  await expect(page.getByRole('heading', { name: 'Bine ai venit, Ana.' })).toBeVisible()
  expect(errors).toEqual([])
})

test('registration offers the same backend Google authorization flow', async ({ page }) => {
  await googleApi(page)
  await page.goto('/register')
  await expect(page.getByRole('link', { name: 'Continuă cu Google' })).toHaveAttribute('href', 'http://localhost:8083/oauth2/authorization/google?flow=web')
})

for (const [code, expected] of [
  ['email_conflict', 'Există deja un cont cu această adresă de email.'],
  ['authentication_failed', 'Autentificarea cu Google a fost anulată'],
  ['service_unavailable', 'Serviciul de autentificare este momentan indisponibil.'],
  ['service_timeout', 'Serverul nu a răspuns la timp.'],
  ['profile_incomplete', 'Contul Google trebuie să conțină'],
  ['toString', 'Autentificarea cu Google a fost anulată'],
]) {
  test(`Google callback explains ${code} without displaying arbitrary query content`, async ({ page }) => {
    await googleApi(page)
    await page.goto(`/auth/google/callback?error=${code}`)
    await expect(page.getByRole('alert')).toContainText(expected)
    await page.getByRole('link', { name: 'Înapoi la autentificare' }).click()
    await expect(page).toHaveURL('/login')
  })
}

test('a callback without session cookies does not grant access', async ({ page }) => {
  await googleApi(page)
  await page.goto('/auth/google/callback')
  await expect(page.getByRole('alert')).toContainText('Nu am putut confirma sesiunea Google.')
  await expect(page.getByRole('heading', { name: 'Bine ai venit, Ana.' })).toHaveCount(0)
})

test('duplicate email registration names the cause and marks the email field', async ({ page }) => {
  await googleApi(page)
  await page.route('**/api/auth/register', async (route) => route.fulfill({ status: 409, json: {
    status: 409, message: 'Email is already in use.', errors: { email: 'Email is already in use.' },
  } }))
  await page.goto('/register')
  await page.getByLabel('Prenume', { exact: true }).fill('Ana')
  await page.getByLabel('Nume', { exact: true }).fill('Popescu')
  await page.getByLabel('Nume de utilizator', { exact: true }).fill('ana')
  await page.getByLabel('Adresă de email', { exact: true }).fill('ana@example.ro')
  await page.getByLabel('Parolă', { exact: true }).fill('My-secure-password!')
  await page.getByLabel('Confirmă parola', { exact: true }).fill('My-secure-password!')
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(page.getByRole('alert')).toContainText('Adresa de email este deja folosită.')
  await expect(page.getByLabel('Adresă de email', { exact: true })).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByLabel('Adresă de email', { exact: true })).toHaveValue('ana@example.ro')
  await expect(page.getByLabel('Nume de utilizator', { exact: true })).toHaveAttribute('aria-invalid', 'false')
})
