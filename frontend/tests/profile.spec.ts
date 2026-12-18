import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

async function setupProfileApi(page: Page, role = 'CLIENT') {
  let profile = {
    id: '10000000-0000-4000-8000-000000000001',
    username: 'maria.ionescu',
    firstName: 'Maria',
    lastName: 'Ionescu',
    email: 'maria@example.ro',
    role,
    createdAt: '2026-11-02T10:00:00Z',
    updatedAt: '2026-11-02T10:00:00Z',
  }
  let active = true
  let readStatus = 200
  let writeStatus = 200
  let message = 'Email is already in use.'
  const requests: {
    path: string
    method: string
    body: Record<string, unknown> | null
    csrf?: string
  }[] = []

  await page.route(
    (url) => url.pathname.startsWith('/api/'),
    async (route) => {
      const request = route.request()
      const path = new URL(request.url()).pathname
      const method = request.method()
      const body = request.postDataJSON() as Record<string, unknown> | null
      const csrf = request.headers()['x-xsrf-token']
      requests.push({ path, method, body, csrf })
      if (path === '/api/auth/csrf')
        return route.fulfill({
          json: { token: 'profile-csrf', headerName: 'X-XSRF-TOKEN' },
        })
      if (!active)
        return route.fulfill({ status: 401, json: { message: 'Unauthorized' } })
      if (path === '/api/auth/me') return route.fulfill({ json: profile })
      if (path === '/api/auth/refresh')
        return route.fulfill({ json: { user: profile, expiresIn: 900 } })
      if (path === '/api/users/me') {
        if (method === 'GET')
          return route.fulfill({ status: readStatus, json: profile })
        if (method === 'PUT') {
          if (csrf !== 'profile-csrf')
            return route.fulfill({ status: 403, json: {} })
          if (writeStatus !== 200)
            return route.fulfill({ status: writeStatus, json: { message } })
          profile = { ...profile, ...body }
          return route.fulfill({ json: profile })
        }
      }
      return route.fulfill({
        status: 404,
        json: { message: 'Unexpected API request' },
      })
    },
  )
  return {
    requests,
    writes: () =>
      requests.filter(
        (request) =>
          request.path === '/api/users/me' && request.method === 'PUT',
      ),
    expire: () => {
      active = false
    },
    setReadStatus: (status: number) => {
      readStatus = status
    },
    setWriteStatus: (status: number, error = 'Email is already in use.') => {
      writeStatus = status
      message = error
    },
  }
}

for (const role of ['CLIENT', 'ADMIN']) {
  test(`${role} can edit their own profile and refresh the displayed identity`, async ({
    page,
  }) => {
    const api = await setupProfileApi(page, role)
    await page.goto('/')
    await page.getByRole('link', { name: 'Profilul meu', exact: true }).click()
    await expect(
      page.getByRole('heading', { name: 'Profilul meu.' }),
    ).toBeVisible()
    await expect(
      page.getByRole('combobox', { name: 'Rol', exact: true }),
    ).toHaveCount(0)
    await expect(page.getByLabel('Parolă', { exact: true })).toHaveCount(0)
    await page.getByLabel('Prenume', { exact: true }).fill('Ana')
    await page.getByLabel('Nume', { exact: true }).fill('Popescu')
    await page
      .getByLabel('Nume de utilizator', { exact: true })
      .fill('ana.popescu')
    await page
      .getByLabel('Adresă de email', { exact: true })
      .fill('ana@example.ro')
    await page.getByRole('button', { name: 'Salvează modificările' }).click()
    await expect(page.getByText('Profilul a fost actualizat.')).toBeVisible()
    await expect(page.locator('.header-user-name')).toHaveText('Ana Popescu')
    expect(api.writes()).toHaveLength(1)
    expect(api.writes()[0]).toMatchObject({
      csrf: 'profile-csrf',
      body: {
        username: 'ana.popescu',
        firstName: 'Ana',
        lastName: 'Popescu',
        email: 'ana@example.ro',
      },
    })
    expect(Object.keys(api.writes()[0].body!).sort()).toEqual([
      'email',
      'firstName',
      'lastName',
      'username',
    ])
    expect(
      api.requests.filter(
        (request) =>
          request.path.startsWith('/api/users') &&
          request.path !== '/api/users/me',
      ),
    ).toHaveLength(0)
    await page.goto('/')
    await expect(
      page.getByRole('heading', { name: 'Bine ai venit, Ana.' }),
    ).toBeVisible()
    await page.getByRole('link', { name: 'Deschide profilul meu' }).click()
    await expect(
      page.getByLabel('Nume de utilizator', { exact: true }),
    ).toHaveValue('ana.popescu')
    await page.reload()
    await expect(
      page.getByLabel('Adresă de email', { exact: true }),
    ).toHaveValue('ana@example.ro')
    await expect(page.locator('.profile-role')).toHaveText(
      role === 'ADMIN' ? 'Administrator' : 'Client',
    )
  })
}

test('profile validation blocks empty values and reset restores saved data', async ({
  page,
}) => {
  const api = await setupProfileApi(page)
  await page.goto('/profile')
  const firstName = page.getByLabel('Prenume', { exact: true })
  await firstName.fill('')
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(firstName).toHaveAttribute('aria-invalid', 'true')
  expect(api.writes()).toHaveLength(0)
  await page.getByRole('button', { name: 'Renunță la modificări' }).click()
  await expect(firstName).toHaveValue('Maria')
  await expect(firstName).toHaveAttribute('aria-invalid', 'false')
})

test('profile conflicts explain the affected field and preserve the form', async ({
  page,
}) => {
  const api = await setupProfileApi(page)
  await page.goto('/profile')
  const email = page.getByLabel('Adresă de email', { exact: true })
  const username = page.getByLabel('Nume de utilizator', { exact: true })
  await email.fill('taken@example.ro')
  api.setWriteStatus(409)
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(page.getByRole('alert')).toContainText(
    'Adresa de email este deja folosită',
  )
  await expect(email).toHaveValue('taken@example.ro')
  await expect(email).toHaveAttribute('aria-invalid', 'true')
  await username.fill('taken.username')
  api.setWriteStatus(409, 'Username is already in use.')
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(username).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByRole('alert')).toContainText(
    'Numele de utilizator este deja folosit',
  )
})

test('expired sessions redirect profile writes to login', async ({ page }) => {
  const api = await setupProfileApi(page)
  await page.goto('/profile')
  await expect(page.getByLabel('Prenume', { exact: true })).toBeVisible()
  api.expire()
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(page).toHaveURL('/login')
})

test('profile loading errors can be retried', async ({ page }) => {
  const api = await setupProfileApi(page)
  api.setReadStatus(503)
  await page.goto('/profile')
  await expect(page.getByRole('alert')).toContainText(
    'Serviciul este momentan indisponibil',
  )
  api.setReadStatus(200)
  await page.getByRole('button', { name: 'Încearcă din nou' }).click()
  await expect(page.getByLabel('Prenume', { exact: true })).toHaveValue('Maria')
})

test('anonymous users cannot load the profile page', async ({ page }) => {
  const api = await setupProfileApi(page)
  api.expire()
  await page.goto('/profile')
  await expect(page).toHaveURL('/login')
  expect(
    api.requests.filter((request) => request.path === '/api/users/me'),
  ).toHaveLength(0)
})

test('profile form fits the viewport', async ({ page }, testInfo) => {
  await setupProfileApi(page)
  await page.goto('/profile')
  await expect(page.getByLabel('Prenume', { exact: true })).toBeVisible()
  await page.evaluate(() => document.fonts.ready)
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true)
  await page.screenshot({
    path: testInfo.outputPath('my-profile.png'),
    fullPage: true,
  })
})
