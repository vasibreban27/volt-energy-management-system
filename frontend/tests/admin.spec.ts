import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

const adminId = '10000000-0000-4000-8000-000000000001'
const clientId = '10000000-0000-4000-8000-000000000002'
const lastUserId = '10000000-0000-4000-8000-000000000012'
const deviceId = '20000000-0000-4000-8000-000000000001'
const timestamp = '2026-11-02T10:00:00Z'

async function setupApi(page: Page, role = 'ADMIN', userCount = 12) {
  let users = Array.from({ length: userCount }, (_, index) => ({
    id: `10000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`,
    username:
      index === 0 ? 'admin' : `user${String(index + 1).padStart(2, '0')}`,
    firstName: index === 0 ? 'Maria' : 'Client',
    lastName: index === 0 ? 'Ionescu' : String(index + 1).padStart(2, '0'),
    email: `user${index + 1}@example.ro`,
    role: index === 0 ? role : 'CLIENT',
    createdAt: timestamp,
    updatedAt: timestamp,
  }))
  let devices = [
    {
      id: deviceId,
      name: 'Contor electric',
      description: 'Contor principal',
      address: 'Cluj-Napoca',
      maxConsumption: 5.5,
      userId: clientId as string | null,
      createdAt: timestamp,
      updatedAt: timestamp,
    },
    {
      id: '20000000-0000-4000-8000-000000000002',
      name: 'Boiler electric',
      description: null as string | null,
      address: null as string | null,
      maxConsumption: 3,
      userId: null as string | null,
      createdAt: timestamp,
      updatedAt: timestamp,
    },
  ]
  let listStatus = 200
  let writeStatus = 200
  let writeMessage = 'Email is already in use.'
  let userSequence = 20
  let deviceSequence = 20
  const requests: {
    path: string
    method: string
    query: URLSearchParams
    body: Record<string, unknown> | null
    csrf?: string
  }[] = []

  await page.route('**/api/auth/**', async (route) => {
    const path = new URL(route.request().url()).pathname
    if (path === '/api/auth/admin/user-deletions') return route.fulfill({ json: [] })
    if (path.endsWith('/csrf'))
      return route.fulfill({
        json: { token: 'admin-csrf', headerName: 'X-XSRF-TOKEN' },
      })
    const user = users.find((item) => item.id === adminId)
    if (!user)
      return route.fulfill({ status: 401, json: { message: 'Unauthorized' } })
    return route.fulfill({
      json: path.endsWith('/refresh') ? { user, expiresIn: 900 } : user,
    })
  })

  await page.route(
    /\/api\/(users|devices)(\/|\?|$)|\/api\/auth\/admin\/users(\/|$)/,
    async (route) => {
      const request = route.request()
      const url = new URL(request.url())
      const method = request.method()
      const body = request.postDataJSON() as Record<string, unknown> | null
      const csrf = request.headers()['x-xsrf-token']
      requests.push({
        path: url.pathname,
        method,
        query: url.searchParams,
        body,
        csrf,
      })
      if (method !== 'GET') {
        if (csrf !== 'admin-csrf')
          return route.fulfill({
            status: 403,
            json: { message: 'Invalid CSRF' },
          })
        if (writeStatus !== 200)
          return route.fulfill({
            status: writeStatus,
            json: {
              message: writeMessage,
              validationErrors:
                writeStatus === 400 ? { maxConsumption: 'Invalid' } : undefined,
            },
          })
      }

      const resourcePath =
        url.pathname.replace('/api/auth/admin/users', '/api/users')
      const [, , kind, id, association] = resourcePath.split('/')
      if (!id && method === 'GET') {
        if (listStatus !== 200)
          return route.fulfill({
            status: listStatus,
            json: { message: 'Unavailable' },
          })
        let records =
          kind === 'users'
            ? [...users]
            : devices.filter(
                (device) =>
                  !url.searchParams.has('userId') ||
                  device.userId === url.searchParams.get('userId'),
              )
        const search = url.searchParams.get('search')?.toLowerCase() || ''
        if (search) {
          records = records.filter((record) => {
            const values = record as unknown as Record<string, unknown>
            const fields =
              kind === 'users'
                ? [
                    values.username,
                    values.email,
                    values.firstName,
                    values.lastName,
                    `${values.firstName} ${values.lastName}`,
                  ]
                : [values.name, values.address, values.description]
            return fields.some((value) =>
              String(value || '')
                .toLowerCase()
                .includes(search),
            )
          })
        }
        const [field, direction] = (
          url.searchParams.get('sort') ||
          (kind === 'users' ? 'username,asc' : 'name,asc')
        ).split(',')
        records = records.sort((a, b) => {
          const av = (a as unknown as Record<string, string | number>)[field]
          const bv = (b as unknown as Record<string, string | number>)[field]
          const result =
            typeof av === 'number' && typeof bv === 'number'
              ? av - bv
              : String(av).localeCompare(String(bv))
          return direction === 'desc' ? -result : result
        })
        const pageNumber = Number(url.searchParams.get('page'))
        const size = Number(url.searchParams.get('size'))
        return route.fulfill({
          json: {
            content: records.slice(pageNumber * size, (pageNumber + 1) * size),
            page: pageNumber,
            size,
            totalElements: records.length,
            totalPages: Math.ceil(records.length / size),
          },
        })
      }

      if (kind === 'users') {
        if (!id && method === 'POST') {
          const created = {
            id: `10000000-0000-4000-8000-${String(userSequence++).padStart(12, '0')}`,
            ...body,
            createdAt: timestamp,
            updatedAt: timestamp,
          } as (typeof users)[number]
          delete (created as unknown as Record<string, unknown>).password
          users.push(created)
          return route.fulfill({ status: 201, json: created })
        }
        const user = users.find((item) => item.id === id)
        if (!user)
          return route.fulfill({
            status: 404,
            json: { message: 'User not found' },
          })
        if (method === 'PUT') {
          const updated = { ...user, ...body }
          users = users.map((item) => (item.id === id ? updated : item))
          return route.fulfill({ json: updated })
        }
        if (method === 'DELETE') {
          users = users.filter((item) => item.id !== id)
          return route.fulfill({ status: 202, json: { userId: id, step: 'DEVICES', attempts: 0, lastError: null } })
        }
        return route.fulfill({ json: user })
      }

      if (!id && method === 'POST') {
        const created = {
          id: `20000000-0000-4000-8000-${String(deviceSequence++).padStart(12, '0')}`,
          ...body,
          userId: null,
          createdAt: timestamp,
          updatedAt: timestamp,
        } as (typeof devices)[number]
        devices.push(created)
        return route.fulfill({ status: 201, json: created })
      }
      const device = devices.find((item) => item.id === id)
      if (!device)
        return route.fulfill({
          status: 404,
          json: { message: 'Device not found' },
        })
      if (association === 'user') {
        const updated = {
          ...device,
          userId: method === 'DELETE' ? null : String(body?.userId),
        }
        devices = devices.map((item) => (item.id === id ? updated : item))
        return route.fulfill({ json: updated })
      }
      if (method === 'PUT') {
        const updated = { ...device, ...body }
        devices = devices.map((item) => (item.id === id ? updated : item))
        return route.fulfill({ json: updated })
      }
      if (method === 'DELETE') {
        devices = devices.filter((item) => item.id !== id)
        return route.fulfill({ status: 204 })
      }
      return route.fulfill({ json: device })
    },
  )

  return {
    requests,
    writes: () => requests.filter((request) => request.method !== 'GET'),
    setListStatus: (value: number) => {
      listStatus = value
    },
    setWriteStatus: (value: number, message = 'Email is already in use.') => {
      writeStatus = value
      writeMessage = message
    },
  }
}

async function fillUser(page: Page) {
  await page.getByLabel('Prenume', { exact: true }).fill('Ana')
  await page.getByLabel('Nume', { exact: true }).fill('Popescu')
  await page
    .getByLabel('Nume de utilizator', { exact: true })
    .fill('ana.popescu')
  await page
    .getByLabel('Adresă de email', { exact: true })
    .fill('ana@example.ro')
  await page.getByLabel('Parolă', { exact: true }).fill('AccountPassword123!')
  await page
    .getByLabel('Confirmă parola', { exact: true })
    .fill('AccountPassword123!')
}

test('admin creates a complete account and manages its profile without changing the session', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/')
  const home = page.getByRole('main')
  await expect(home.locator('.button--primary')).toHaveCount(1)
  await expect(page.getByRole('navigation', { name: 'Navigare principală' })
    .getByRole('link', { name: 'Toate dispozitivele' })).toBeVisible()
  await home.getByRole('link', { name: 'Gestionează utilizatorii' }).click()
  await expect(page.getByRole('table', { name: 'Utilizatori' })).toBeVisible()
  await page
    .getByRole('link', { name: 'Adaugă utilizator', exact: true })
    .click()
  await expect(page.getByLabel('Parolă', { exact: true })).toBeVisible()
  await fillUser(page)
  await page
    .getByRole('combobox', { name: 'Rol', exact: true })
    .selectOption('ADMIN')
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(
    page.getByRole('heading', { name: 'Ana Popescu.' }),
  ).toBeVisible()
  const create = api
    .writes()
    .find(
      (request) =>
        request.path === '/api/auth/admin/users' && request.method === 'POST',
    )!
  expect(create.body).toEqual({
    username: 'ana.popescu',
    firstName: 'Ana',
    lastName: 'Popescu',
    email: 'ana@example.ro',
    role: 'ADMIN',
    password: 'AccountPassword123!',
  })
  await page.goto('/')
  await expect(page.getByRole('heading', { name: /Maria/ })).toBeVisible()
  await page.goto('/admin/users/10000000-0000-4000-8000-000000000020')
  await page.getByRole('link', { name: 'Editează profilul' }).click()
  await expect(page.getByLabel('Parolă', { exact: true })).toHaveCount(0)
  await page
    .getByLabel('Adresă de email', { exact: true })
    .fill('ana.nou@example.ro')
  await page
    .getByRole('combobox', { name: 'Rol', exact: true })
    .selectOption('CLIENT')
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(
    page.getByText('ana.nou@example.ro', { exact: true }),
  ).toBeVisible()
  await expect(page.locator('.admin-record-fields')).toContainText('Client')
  await page
    .getByRole('button', { name: 'Șterge utilizatorul', exact: true })
    .click()
  const dialog = page.getByRole('dialog')
  await expect(dialog).toBeVisible()
  await dialog.getByRole('button', { name: 'Renunță' }).click()
  expect(
    api.writes().filter((request) => request.method === 'DELETE'),
  ).toHaveLength(0)
  await page
    .getByRole('button', { name: 'Șterge utilizatorul', exact: true })
    .click()
  await dialog.getByRole('button', { name: 'Confirmă' }).click()
  await expect(page).toHaveURL('/admin/users')
  await expect(page.getByText(/Cererea de ștergere a fost înregistrată/)).toBeVisible()
  expect(api.writes().every((request) => request.csrf === 'admin-csrf')).toBe(
    true,
  )
})

test('device create and edit preserve the separate assignment contract', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/admin/devices')
  await page.getByRole('link', { name: 'Adaugă dispozitiv' }).click()
  await page.getByLabel('Nume dispozitiv', { exact: true }).fill('Contor nou')
  await page
    .getByLabel('Consum maxim pe oră (kWh)', { exact: true })
    .fill('2,345')
  await page.getByRole('button', { name: 'Creează dispozitivul' }).click()
  await expect(page.getByRole('heading', { name: 'Contor nou.' })).toBeVisible()
  await expect(
    page.getByText('Dispozitiv neasociat', { exact: true }),
  ).toBeVisible()
  expect(api.writes()[0].body).toEqual({
    name: 'Contor nou',
    description: null,
    address: null,
    maxConsumption: 2.345,
  })
  await page
    .getByRole('link', { name: 'Editează dispozitivul', exact: true })
    .click()
  await page
    .getByLabel('Nume dispozitiv', { exact: true })
    .fill('Contor modificat')
  await page.getByLabel('Adresă', { exact: true }).fill('Cluj')
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(
    page.getByRole('heading', { name: 'Contor modificat.' }),
  ).toBeVisible()
  expect(api.writes().at(-1)?.body).toEqual({
    name: 'Contor modificat',
    description: null,
    address: 'Cluj',
    maxConsumption: 2.345,
  })
  await page
    .getByRole('button', { name: 'Șterge dispozitivul', exact: true })
    .click()
  await page
    .getByRole('dialog')
    .getByRole('button', { name: 'Confirmă' })
    .click()
  await expect(page).toHaveURL('/admin/devices')
  await expect(page.getByText('Dispozitivul a fost șters.')).toBeVisible()
})

test('assignment supports users beyond the first page and unassigns without deleting records', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto(`/admin/devices/${deviceId}`)
  const assignment = page.getByRole('region', {
    name: 'Asociere cu un utilizator',
  })
  await expect(
    assignment.getByRole('combobox', { name: 'Utilizator', exact: true }),
  ).toBeVisible()
  await expect(assignment.locator(`option[value="${clientId}"]`)).toHaveText(
    'Client 02 — user2@example.ro',
  )
  await assignment
    .getByRole('combobox', { name: 'Pe pagină' })
    .selectOption('10')
  await assignment.getByRole('button', { name: 'Pagina următoare' }).click()
  await assignment
    .getByRole('combobox', { name: 'Utilizator', exact: true })
    .selectOption(lastUserId)
  await assignment.getByRole('button', { name: 'Salvează asocierea' }).click()
  await expect(
    page.getByText('Asocierea dispozitivului a fost actualizată.'),
  ).toBeVisible()
  await expect(assignment.locator('.admin-current-owner')).toContainText(
    'Client 12',
  )
  expect(api.writes()[0]).toMatchObject({
    method: 'PUT',
    path: `/api/devices/${deviceId}/user`,
    body: { userId: lastUserId },
  })
  await assignment
    .getByRole('link', { name: 'Client 12', exact: false })
    .click()
  await expect(page.getByRole('heading', { name: 'Client 12.' })).toBeVisible()
  await expect(page.getByRole('table', { name: 'Dispozitive' })).toContainText(
    'Contor electric',
  )
  await page.getByRole('link', { name: 'Contor electric', exact: true }).click()
  await assignment.getByRole('button', { name: 'Elimină asocierea' }).click()
  await page
    .getByRole('dialog')
    .getByRole('button', { name: 'Confirmă' })
    .click()
  await expect(
    assignment.getByText('Dispozitiv neasociat', { exact: true }),
  ).toBeVisible()
  expect(api.writes().at(-1)).toMatchObject({
    method: 'DELETE',
    path: `/api/devices/${deviceId}/user`,
    body: null,
  })
  expect(
    api
      .writes()
      .filter(
        (request) =>
          request.method === 'DELETE' && !request.path.endsWith('/user'),
      ),
  ).toHaveLength(0)
})

test('device list displays owner names and keeps technical IDs in details', async ({
  page,
}) => {
  await setupApi(page)
  await page.goto('/admin/devices')
  const table = page.getByRole('table', { name: 'Dispozitive' })
  await expect(
    table.getByRole('link', { name: 'Client 02', exact: true }),
  ).toBeVisible()
  await expect(table).toContainText('Neasociat')
  await expect(table).not.toContainText(deviceId)
  await expect(table).not.toContainText(clientId)
  await table
    .getByRole('link', { name: 'Contor electric', exact: true })
    .click()
  await expect(page.locator('.admin-record-fields')).toContainText(deviceId)
})

test('missing owner profiles have a readable fallback without an ID', async ({
  page,
}) => {
  await setupApi(page)
  await page.route(`**/api/users/${clientId}`, (route) =>
    route.fulfill({
      status: 404,
      json: { message: 'User not found' },
    }),
  )
  await page.goto('/admin/devices')
  const table = page.getByRole('table', { name: 'Dispozitive' })
  await expect(table).toContainText('Profil indisponibil')
  await expect(table).not.toContainText(clientId.slice(0, 8))
})

test('long Google usernames remain available and role badges stay on one line', async ({
  page,
}) => {
  await setupApi(page)
  const username = 'google_705ebc6a-a2e5-4bbf-aed0-584c08790dc9'
  await page.route('**/api/users?**', (route) =>
    route.fulfill({
      json: {
        content: [
          {
            id: clientId,
            username,
            firstName: 'Sergiu',
            lastName: 'Breban',
            email: 'sergiu@example.ro',
            role: 'ADMIN',
            createdAt: timestamp,
            updatedAt: timestamp,
          },
        ],
        page: 0,
        size: 10,
        totalElements: 1,
        totalPages: 1,
      },
    }),
  )
  await page.goto('/admin/users')
  const table = page.getByRole('table', { name: 'Utilizatori' })
  const name = table.locator('.username-text')
  await expect(name).toHaveAttribute('title', `@${username}`)
  await expect(name).toHaveCSS('text-overflow', 'ellipsis')
  await expect(table.locator('.role-badge')).toHaveCSS('white-space', 'nowrap')
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
    ),
  ).toBe(true)
})

test('user search finds records from other pages and resets pagination', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/admin/users')
  await page.getByRole('button', { name: 'Pagina următoare' }).click()
  const search = page.getByRole('search', { name: 'Caută utilizatori' })
  await search.getByRole('searchbox').fill('Client 12')
  await search.getByRole('button', { name: 'Caută', exact: true }).click()
  await expect(page.getByRole('table')).toContainText('Client 12')
  await expect(page.getByRole('table').getByRole('row')).toHaveCount(2)
  expect(
    api.requests.some(
      (request) =>
        request.path === '/api/users' &&
        request.query.get('search') === 'Client 12' &&
        request.query.get('page') === '0',
    ),
  ).toBe(true)
  await search.getByRole('button', { name: 'Șterge căutarea' }).click()
  await expect(page.getByText('Pagina 1 din 2')).toBeVisible()
})

test('device search supports empty results and clearing the filter', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/admin/devices')
  const search = page.getByRole('search', { name: 'Caută dispozitive' })
  await search.getByRole('searchbox').fill('Cluj')
  await search.getByRole('button', { name: 'Caută', exact: true }).click()
  await expect(page.getByRole('table')).toContainText('Contor electric')
  await expect(page.getByRole('table')).not.toContainText('Boiler electric')
  expect(
    api.requests.some(
      (request) =>
        request.path === '/api/devices' &&
        request.query.get('search') === 'Cluj',
    ),
  ).toBe(true)
  await search.getByRole('searchbox').fill('does-not-exist')
  await search.getByRole('button', { name: 'Caută', exact: true }).click()
  await expect(
    page.getByText('Nu am găsit dispozitive pentru această căutare.'),
  ).toBeVisible()
  await search.getByRole('button', { name: 'Șterge căutarea' }).click()
  await expect(page.getByRole('table').getByRole('row')).toHaveCount(3)
})

test('assignment searches all users and preserves an unsaved selection while filtering', async ({
  page,
}) => {
  const api = await setupApi(page, 'ADMIN', 45)
  const targetId = '10000000-0000-4000-8000-000000000045'
  await page.goto(`/admin/devices/${deviceId}`)
  const assignment = page.getByRole('region', {
    name: 'Asociere cu un utilizator',
  })
  const search = assignment.getByRole('search', {
    name: 'Caută utilizator pentru asociere',
  })
  await search.getByRole('searchbox').fill('Client 45')
  await search.getByRole('button', { name: 'Caută', exact: true }).click()
  const select = assignment.getByRole('combobox', {
    name: 'Utilizator',
    exact: true,
  })
  await expect(select.locator(`option[value="${targetId}"]`)).toHaveText(
    'Client 45 — user45@example.ro',
  )
  await select.selectOption(targetId)
  await search.getByRole('searchbox').fill('Client 44')
  await search.getByRole('button', { name: 'Caută', exact: true }).click()
  await expect(
    select.locator('option').filter({ hasText: 'Client 44' }),
  ).toHaveCount(1)
  await expect(select).toHaveValue(targetId)
  await assignment.getByRole('button', { name: 'Salvează asocierea' }).click()
  await expect(assignment.locator('.admin-current-owner')).toContainText(
    'Client 45',
  )
  expect(api.writes()[0].body).toEqual({ userId: targetId })
})

test('user pagination and sort use supported API parameters', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/admin/users')
  await expect(page.getByText('Pagina 1 din 2')).toBeVisible()
  await page.getByRole('button', { name: 'Pagina următoare' }).click()
  await expect(page.getByText('Pagina 2 din 2')).toBeVisible()
  await page
    .getByRole('combobox', { name: 'Sortează după' })
    .selectOption('email,asc')
  await expect(page.getByText('Pagina 1 din 2')).toBeVisible()
  await page.getByRole('combobox', { name: 'Pe pagină' }).selectOption('20')
  await expect(page.getByRole('table').getByRole('row')).toHaveCount(13)
  expect(
    api.requests.some(
      (request) =>
        request.query.get('sort') === 'email,asc' &&
        request.query.get('page') === '0',
    ),
  ).toBe(true)
})

test('validation and duplicate email errors preserve entered user data', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/admin/users/new')
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(
    page.getByLabel('Nume de utilizator', { exact: true }),
  ).toHaveAttribute('aria-invalid', 'true')
  expect(api.writes()).toHaveLength(0)
  await fillUser(page)
  api.setWriteStatus(409)
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(page.getByRole('alert')).toContainText(
    'Adresa de email este deja folosită',
  )
  await expect(
    page.getByLabel('Adresă de email', { exact: true }),
  ).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByLabel('Prenume', { exact: true })).toHaveValue('Ana')
  await page
    .getByLabel('Adresă de email', { exact: true })
    .fill('alt@example.ro')
  api.setWriteStatus(409, 'Username is already in use.')
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(
    page.getByLabel('Nume de utilizator', { exact: true }),
  ).toHaveAttribute('aria-invalid', 'true')
})

test('account creation validates password length and confirmation before sending', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/admin/users/new')
  await fillUser(page)
  await page.getByLabel('Parolă', { exact: true }).fill('short')
  await page.getByLabel('Confirmă parola', { exact: true }).fill('different')
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(page.getByLabel('Parolă', { exact: true })).toHaveAttribute(
    'aria-invalid',
    'true',
  )
  await expect(
    page.getByLabel('Confirmă parola', { exact: true }),
  ).toHaveAttribute('aria-invalid', 'true')
  expect(api.writes()).toHaveLength(0)
  await page.getByLabel('Parolă', { exact: true }).fill('ă'.repeat(37))
  await page.getByLabel('Confirmă parola', { exact: true }).fill('ă'.repeat(37))
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(
    page.getByText('Parola este prea lungă (maximum 72 de octeți).'),
  ).toBeVisible()
  expect(api.writes()).toHaveLength(0)
})

test('backend device validation is displayed beside its field', async ({
  page,
}) => {
  const api = await setupApi(page)
  api.setWriteStatus(400, 'Invalid request')
  await page.goto(`/admin/devices/${deviceId}/edit`)
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(page.getByRole('alert')).toContainText(
    'Verifică datele introduse',
  )
  await expect(
    page.getByLabel('Consum maxim pe oră (kWh)', { exact: true }),
  ).toHaveAttribute('aria-invalid', 'true')
})

test('failed deletion keeps the dialog open and leaves the user visible', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto(`/admin/users/${clientId}`)
  api.setWriteStatus(503)
  await page
    .getByRole('button', { name: 'Șterge utilizatorul', exact: true })
    .click()
  await page
    .getByRole('dialog')
    .getByRole('button', { name: 'Confirmă' })
    .click()
  await expect(page.getByRole('dialog').getByRole('alert')).toContainText(
    'momentan indisponibil',
  )
  await page
    .getByRole('dialog')
    .getByRole('button', { name: 'Renunță' })
    .click()
  await expect(page.getByRole('heading', { name: 'Client 02.' })).toBeVisible()
})

test('failed association keeps the previous owner', async ({ page }) => {
  const api = await setupApi(page)
  await page.goto(`/admin/devices/${deviceId}`)
  const assignment = page.getByRole('region', {
    name: 'Asociere cu un utilizator',
  })
  await assignment
    .getByRole('combobox', { name: 'Utilizator', exact: true })
    .selectOption(adminId)
  api.setWriteStatus(503)
  await assignment.getByRole('button', { name: 'Salvează asocierea' }).click()
  await expect(assignment.getByRole('alert')).toContainText(
    'momentan indisponibil',
  )
  await expect(assignment.locator('.admin-current-owner')).toContainText(
    'Client 02',
  )
})

test('admin reads and writes show permission failures without discarding the session', async ({
  page,
}) => {
  const api = await setupApi(page)
  api.setListStatus(403)
  await page.goto('/admin/users')
  await expect(page.getByRole('alert')).toContainText('Nu ai permisiunea')
  api.setListStatus(200)
  await page.getByRole('button', { name: 'Încearcă din nou' }).click()
  await expect(page.getByRole('table', { name: 'Utilizatori' })).toBeVisible()
  await page.goto('/admin/users/new')
  await fillUser(page)
  api.setWriteStatus(403)
  await page.getByRole('button', { name: 'Creează contul' }).click()
  await expect(page.getByRole('alert')).toContainText('Nu ai permisiunea')
  await expect(page).toHaveURL('/admin/users/new')
})

test('changing the current admin role refreshes the session and closes admin access', async ({
  page,
}) => {
  await setupApi(page)
  await page.goto(`/admin/users/${adminId}/edit`)
  await page
    .getByRole('combobox', { name: 'Rol', exact: true })
    .selectOption('CLIENT')
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(page).toHaveURL('/')
  await expect(
    page.getByRole('link', { name: 'Dispozitivele mele', exact: true }),
  ).toBeVisible()
  await expect(
    page.getByRole('link', { name: 'Utilizatori', exact: true }),
  ).toHaveCount(0)
})

test('deleting the current profile returns to login', async ({ page }) => {
  await setupApi(page)
  await page.goto(`/admin/users/${adminId}`)
  await page
    .getByRole('button', { name: 'Șterge utilizatorul', exact: true })
    .click()
  await page
    .getByRole('dialog')
    .getByRole('button', { name: 'Confirmă' })
    .click()
  await expect(page).toHaveURL('/login')
})

test('clients cannot open admin routes or trigger privileged requests', async ({
  page,
}) => {
  const api = await setupApi(page, 'CLIENT')
  for (const path of [
    '/admin/users',
    '/admin/users/new',
    `/admin/users/${clientId}/edit`,
    '/admin/devices',
    '/admin/devices/new',
    `/admin/devices/${deviceId}`,
  ]) {
    await page.goto(path)
    await expect(page).toHaveURL('/')
  }
  expect(api.requests).toHaveLength(0)
  await expect(
    page.getByRole('link', { name: 'Utilizatori', exact: true }),
  ).toHaveCount(0)
})

test('unknown records show an error rather than an editable form', async ({
  page,
}) => {
  await setupApi(page)
  await page.goto('/admin/users/10000000-0000-4000-8000-999999999999/edit')
  await expect(page.getByRole('alert')).toContainText(
    'Înregistrarea nu a fost găsită',
  )
  await expect(
    page.getByLabel('Nume de utilizator', { exact: true }),
  ).toHaveCount(0)
})

test('admin pages fit the viewport', async ({ page }, testInfo) => {
  await setupApi(page)
  for (const [path, heading, file] of [
    ['/', 'Bine ai venit, Maria.', 'home'],
    ['/admin/users', 'Utilizatori.', 'users'],
    ['/admin/users/new', 'Adaugă utilizator.', 'new-user'],
    [`/admin/users/${clientId}`, 'Client 02.', 'user-detail'],
    [`/admin/users/${clientId}/edit`, 'Editează utilizatorul.', 'edit-user'],
    ['/admin/devices', 'Dispozitive.', 'devices'],
    ['/admin/devices/new', 'Adaugă dispozitiv.', 'new-device'],
    [`/admin/devices/${deviceId}`, 'Contor electric.', 'device-detail'],
    [
      `/admin/devices/${deviceId}/edit`,
      'Editează dispozitivul.',
      'edit-device',
    ],
  ]) {
    await page.goto(path)
    await expect(
      page.getByRole('heading', { name: heading, exact: true }),
    ).toBeVisible()
    if (file === 'users' || file === 'devices')
      await expect(page.getByRole('table')).toBeVisible()
    if (file.includes('user') && file !== 'users' && file !== 'user-detail')
      await expect(page.getByLabel('Prenume', { exact: true })).toBeVisible()
    if (file === 'new-device' || file === 'edit-device')
      await expect(
        page.getByLabel('Nume dispozitiv', { exact: true }),
      ).toBeVisible()
    if (file === 'device-detail')
      await expect(
        page.getByRole('combobox', { name: 'Utilizator', exact: true }),
      ).toBeVisible()
    await page.evaluate(() => document.fonts.ready)
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= document.documentElement.clientWidth,
      ),
    ).toBe(true)
    await page.screenshot({
      path: testInfo.outputPath(`${file}.png`),
      fullPage: true,
    })
  }
})

test('pending deletions are visible and refresh until cleanup completes', async ({ page }) => {
  await setupApi(page)
  let pending = true
  await page.route('**/api/auth/admin/user-deletions', route => route.fulfill({
    json: pending ? [{ userId: clientId, step: 'DEVICES', attempts: 1, lastError: 'DEVICES_CLEANUP_FAILED' }] : [],
  }))
  await page.goto('/admin/users')
  await expect(page.getByText(/Un serviciu nu a răspuns/)).toBeVisible()
  await expect(page.getByText('Ștergere în curs', { exact: true })).toBeVisible()
  pending = false
  await expect(page.getByText(/operații de ștergere în curs/)).toHaveCount(0, { timeout: 12000 })
})
