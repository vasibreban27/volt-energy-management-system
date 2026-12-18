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
const deviceId = '20000000-0000-4000-8000-000000000001'
const foreignId = '20000000-0000-4000-8000-000000000009'
const otherUserId = '10000000-0000-4000-8000-000000000004'

interface DeviceFixture {
  id: string
  name: string
  description: string | null
  address: string | null
  maxConsumption: number
  userId: string
  createdAt: string
  updatedAt: string
}

function makeDevice(index: number): DeviceFixture {
  const names = [
    'Contor electric',
    'Aer condiționat',
    'Boiler electric',
    'Pompă de căldură',
    'Frigider',
    'Mașină de spălat',
    'Uscător',
  ]
  return {
    id: `20000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`,
    name: names[index],
    description: 'Dispozitiv pentru gestionarea energiei din locuință.',
    address: 'Cluj-Napoca, Strada Memorandumului 10',
    maxConsumption: index === 0 ? 5.5 : index + 1,
    userId: user.id,
    createdAt: '2026-10-01T10:00:00Z',
    updatedAt: '2026-10-15T12:00:00Z',
  }
}

async function setupApi(
  page: Page,
  options: {
    empty?: boolean
    role?: string
    expired?: boolean
    refreshRejected?: boolean
  } = {},
) {
  let devices = options.empty
    ? []
    : Array.from({ length: 7 }, (_, index) => makeDevice(index))
  let listStatus = 200
  let updateStatus = 200
  let expired = options.expired ?? false
  let refreshCount = 0
  const requests: {
    method: string
    url: URL
    body: Record<string, unknown> | null
  }[] = []

  await page.route('**/api/auth/**', async (route) => {
    const path = new URL(route.request().url()).pathname
    if (path.endsWith('/csrf'))
      return route.fulfill({
        json: { token: 'device-csrf', headerName: 'X-XSRF-TOKEN' },
      })
    if (path.endsWith('/refresh')) {
      refreshCount += 1
      if (options.refreshRejected)
        return route.fulfill({ status: 401, json: { message: 'Expired' } })
      expired = false
      return route.fulfill({ json: { user, expiresIn: 900 } })
    }
    return route.fulfill({ json: { ...user, role: options.role || user.role } })
  })

  await page.route('**/api/devices**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    const body = request.postDataJSON() as Record<string, unknown> | null
    requests.push({ method: request.method(), url, body })
    if (expired)
      return route.fulfill({ status: 401, json: { message: 'Expired' } })

    if (url.pathname === '/api/devices') {
      expect(url.searchParams.get('userId')).toBe(user.id)
      if (listStatus !== 200)
        return route.fulfill({
          status: listStatus,
          json: { message: 'Unavailable' },
        })
      const pageNumber = Number(url.searchParams.get('page'))
      const size = Number(url.searchParams.get('size'))
      const [field, direction] = (
        url.searchParams.get('sort') || 'name,asc'
      ).split(',')
      const search = url.searchParams.get('search')?.toLowerCase() || ''
      const sorted = [...devices]
        .filter((device) =>
          [device.name, device.description, device.address].some((value) =>
            (value || '').toLowerCase().includes(search),
          ),
        )
        .filter((device) => device.userId === user.id)
        .sort((a, b) => {
          const order =
            field === 'maxConsumption'
              ? a.maxConsumption - b.maxConsumption
              : a.name.localeCompare(b.name, 'ro')
          return direction === 'desc' ? -order : order
        })
      return route.fulfill({
        json: {
          content: sorted.slice(pageNumber * size, (pageNumber + 1) * size),
          page: pageNumber,
          size,
          totalElements: sorted.length,
          totalPages: Math.ceil(sorted.length / size),
        },
      })
    }

    const id = url.pathname.split('/').at(-1)
    const device =
      id === foreignId
        ? {
            ...makeDevice(0),
            id: foreignId,
            name: 'Dispozitiv străin',
            userId: otherUserId,
          }
        : devices.find((item) => item.id === id)
    if (!device)
      return route.fulfill({
        status: 404,
        json: { message: 'Device not found' },
      })
    if (request.method() === 'PUT') {
      expect(request.headers()['x-xsrf-token']).toBe('device-csrf')
      if (updateStatus !== 200)
        return route.fulfill({
          status: updateStatus,
          json: {
            message: 'Request validation failed',
            validationErrors:
              updateStatus === 400 ? { maxConsumption: 'Invalid value' } : {},
          },
        })
      const updated = {
        ...device,
        ...body,
        updatedAt: '2026-11-02T12:00:00Z',
      } as DeviceFixture
      devices = devices.map((item) => (item.id === id ? updated : item))
      return route.fulfill({ json: updated })
    }
    return route.fulfill({ json: device })
  })

  return {
    requests,
    updates: () => requests.filter((request) => request.method === 'PUT'),
    setListStatus: (status: number) => {
      listStatus = status
    },
    setUpdateStatus: (status: number) => {
      updateStatus = status
    },
    reassign: () => {
      devices = devices.map((device) =>
        device.id === deviceId ? { ...device, userId: otherUserId } : device,
      )
    },
    refreshes: () => refreshCount,
  }
}

test('client navigation opens a paginated list filtered by the session user', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/')
  await page
    .getByRole('link', { name: 'Vezi dispozitivele mele', exact: true })
    .click()
  await expect(
    page.getByRole('heading', { name: 'Dispozitivele mele.' }),
  ).toBeVisible()
  await expect(page.getByRole('article')).toHaveCount(6)
  await expect(page.getByText('Pagina 1 din 2')).toBeVisible()
  await page.getByRole('button', { name: 'Pagina următoare' }).click()
  await expect(page.getByRole('article')).toHaveCount(1)
  await expect(page.getByText('Pagina 2 din 2')).toBeVisible()
  await expect(
    page.getByRole('button', { name: 'Pagina următoare' }),
  ).toBeDisabled()
  await page
    .getByRole('combobox', { name: 'Sortează după' })
    .selectOption('maxConsumption,desc')
  await expect(page.getByText('Pagina 1 din 2')).toBeVisible()
  await expect(page.getByRole('article').first()).toContainText('Uscător')
  await page.getByRole('combobox', { name: 'Pe pagină' }).selectOption('12')
  await expect(page.getByRole('article')).toHaveCount(7)
  expect(
    api.requests.every(
      (request) => request.url.searchParams.get('userId') === user.id,
    ),
  ).toBe(true)
  await expect(
    page.getByRole('button', { name: /Creează|Șterge|Asociază/ }),
  ).toHaveCount(0)
})

test('query parameters cannot change the account used to fetch devices', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto(`/devices?userId=${otherUserId}`)
  await expect(page.getByRole('article')).toHaveCount(6)
  expect(
    api.requests.every(
      (request) => request.url.searchParams.get('userId') === user.id,
    ),
  ).toBe(true)
})

test('editing saves only the API fields and displays the updated device', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto(`/devices/${deviceId}`)
  await page
    .getByRole('link', { name: 'Editează dispozitivul', exact: true })
    .click()
  await expect(page.getByLabel('Nume dispozitiv', { exact: true })).toHaveValue(
    'Contor electric',
  )
  await expect(
    page.getByLabel('Consum maxim pe oră (kWh)', { exact: true }),
  ).toHaveValue('5,5')
  await page
    .getByLabel('Nume dispozitiv', { exact: true })
    .fill('Contor bucătărie')
  await page.getByLabel('Adresă', { exact: true }).fill('')
  await page.getByLabel('Descriere', { exact: false }).fill('')
  await page
    .getByLabel('Consum maxim pe oră (kWh)', { exact: true })
    .fill('6,125')
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(page).toHaveURL(`/devices/${deviceId}`)
  await expect(page.getByText('Modificările au fost salvate.')).toBeVisible()
  await expect(
    page.getByRole('heading', { name: 'Contor bucătărie.' }),
  ).toBeVisible()
  await expect(page.locator('.device-large-value')).toHaveText('6,125 kWh/oră')
  expect(api.updates()).toHaveLength(1)
  expect(api.updates()[0].body).toEqual({
    name: 'Contor bucătărie',
    description: null,
    address: null,
    maxConsumption: 6.125,
  })
})

test('client validation enforces required name and the backend decimal limits', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto(`/devices/${deviceId}/edit`)
  await page.getByLabel('Nume dispozitiv', { exact: true }).fill(' ')
  await page.getByLabel('Consum maxim pe oră (kWh)', { exact: true }).fill('0')
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(
    page.getByLabel('Nume dispozitiv', { exact: true }),
  ).toBeFocused()
  await expect(page.getByText('Introdu numele dispozitivului.')).toBeVisible()
  await page.getByLabel('Nume dispozitiv', { exact: true }).fill('Contor')
  for (const value of ['1,2345', '1000000000', '-1']) {
    await page
      .getByLabel('Consum maxim pe oră (kWh)', { exact: true })
      .fill(value)
    await page.getByRole('button', { name: 'Salvează modificările' }).click()
    await expect(
      page.getByLabel('Consum maxim pe oră (kWh)', { exact: true }),
    ).toHaveAttribute('aria-invalid', 'true')
  }
  expect(api.updates()).toHaveLength(0)
})

test('backend validationErrors are shown on the form without losing entered values', async ({
  page,
}) => {
  const api = await setupApi(page)
  api.setUpdateStatus(400)
  await page.goto(`/devices/${deviceId}/edit`)
  await page.getByLabel('Nume dispozitiv', { exact: true }).fill('Contor nou')
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(page.getByRole('alert')).toContainText(
    'Verifică datele introduse',
  )
  await expect(
    page.getByLabel('Consum maxim pe oră (kWh)', { exact: true }),
  ).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByLabel('Nume dispozitiv', { exact: true })).toHaveValue(
    'Contor nou',
  )
})

test('reassignment while the form is open prevents the update request', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto(`/devices/${deviceId}/edit`)
  await expect(page.getByLabel('Nume dispozitiv', { exact: true })).toHaveValue(
    'Contor electric',
  )
  api.reassign()
  await page.getByRole('button', { name: 'Salvează modificările' }).click()
  await expect(page.getByRole('alert')).toContainText(
    'nu mai este asociat contului tău',
  )
  await expect(
    page.getByRole('button', { name: 'Salvează modificările' }),
  ).toBeDisabled()
  expect(api.updates()).toHaveLength(0)
})

for (const suffix of ['', '/edit']) {
  test(`a foreign device is not displayed at a direct URL ${suffix || 'detail'}`, async ({
    page,
  }) => {
    const api = await setupApi(page)
    await page.goto(`/devices/${foreignId}${suffix}`)
    await expect(page.getByRole('alert')).toContainText(
      'nu mai este asociat contului tău',
    )
    await expect(page.getByText('Dispozitiv străin')).toHaveCount(0)
    await expect(
      page.getByLabel('Nume dispozitiv', { exact: true }),
    ).toHaveCount(0)
    expect(api.updates()).toHaveLength(0)
  })
}

test('an unassigned account sees an empty state', async ({ page }) => {
  await setupApi(page, { empty: true })
  await page.goto('/devices')
  await expect(
    page.getByText('Un spațiu pregătit pentru dispozitivele tale.'),
  ).toBeVisible()
  await expect(page.getByRole('article')).toHaveCount(0)
  await expect(
    page.getByRole('button', { name: 'Verifică din nou' }),
  ).toBeVisible()
})

test('a failed list request can be retried', async ({ page }) => {
  const api = await setupApi(page)
  api.setListStatus(503)
  await page.goto('/devices')
  await expect(page.getByRole('alert')).toContainText(
    'nu sunt disponibile momentan',
  )
  api.setListStatus(200)
  await page.getByRole('button', { name: 'Încearcă din nou' }).click()
  await expect(page.getByRole('article')).toHaveCount(6)
})

test('expired access is renewed before retrying a device request', async ({
  page,
}) => {
  const api = await setupApi(page, { expired: true })
  await page.goto('/devices')
  await expect(page.getByRole('article')).toHaveCount(6)
  expect(api.refreshes()).toBe(1)
})

test('a rejected refresh redirects to login', async ({ page }) => {
  await setupApi(page, { expired: true, refreshRejected: true })
  await page.goto('/devices')
  await expect(page).toHaveURL('/login')
  await expect(
    page.getByLabel('Nume de utilizator', { exact: true }),
  ).toBeVisible()
})

test('an admin can open their own devices without browsing all devices', async ({
  page,
}) => {
  const api = await setupApi(page, { role: 'ADMIN' })
  await page.goto('/devices')
  await expect(
    page.getByRole('heading', { name: 'Dispozitivele mele.' }),
  ).toBeVisible()
  await expect(
    page.getByRole('link', { name: 'Dispozitivele mele', exact: true }),
  ).toBeVisible()
  await expect(
    page.getByRole('link', { name: 'Toate dispozitivele', exact: true }),
  ).toBeVisible()
  await expect(
    page.getByRole('list', { name: 'Dispozitive asociate' }),
  ).toBeVisible()
  expect(
    api.requests.some(
      (request) => request.url.searchParams.get('userId') === user.id,
    ),
  ).toBe(true)
})

test('admin personal device routes still reject devices belonging to someone else', async ({
  page,
}) => {
  await setupApi(page, { role: 'ADMIN' })
  for (const path of [`/devices/${foreignId}`, `/devices/${foreignId}/edit`]) {
    await page.goto(path)
    await expect(page.getByRole('alert')).toContainText('nu a fost găsit')
    await expect(
      page.getByLabel('Nume dispozitiv', { exact: true }),
    ).toHaveCount(0)
    await expect(
      page.getByText('Dispozitiv străin', { exact: true }),
    ).toHaveCount(0)
  }
})

test('searching own devices keeps the account filter and can be cleared', async ({
  page,
}) => {
  const api = await setupApi(page)
  await page.goto('/devices')
  const search = page.getByRole('search', {
    name: 'Caută în dispozitivele mele',
  })
  await search.getByRole('searchbox').fill('Boiler')
  await search.getByRole('button', { name: 'Caută', exact: true }).click()
  await expect(
    page
      .getByRole('list', { name: 'Dispozitive asociate' })
      .getByRole('listitem'),
  ).toHaveCount(1)
  await expect(page.getByText('Boiler electric', { exact: true })).toBeVisible()
  expect(
    api.requests.some(
      (request) =>
        request.url.searchParams.get('search') === 'Boiler' &&
        request.url.searchParams.get('userId') === user.id &&
        request.url.searchParams.get('page') === '0',
    ),
  ).toBe(true)
  await search.getByRole('searchbox').fill('does-not-exist')
  await search.getByRole('button', { name: 'Caută', exact: true }).click()
  await expect(
    page.getByRole('heading', { name: 'Niciun dispozitiv găsit.' }),
  ).toBeVisible()
  await search.getByRole('button', { name: 'Șterge căutarea' }).click()
  await expect(
    page
      .getByRole('list', { name: 'Dispozitive asociate' })
      .getByRole('listitem'),
  ).toHaveCount(6)
})

test('device pages fit the viewport', async ({ page }, testInfo) => {
  await setupApi(page)
  for (const [path, heading, file] of [
    ['/devices', 'Dispozitivele mele.', 'devices'],
    [`/devices/${deviceId}`, 'Contor electric.', 'device-detail'],
    [`/devices/${deviceId}/edit`, 'Editează dispozitivul.', 'device-edit'],
  ]) {
    await page.goto(path)
    await expect(
      page.getByRole('heading', { name: heading, exact: true }),
    ).toBeVisible()
    if (file === 'devices')
      await expect(page.getByRole('article')).toHaveCount(6)
    if (file === 'device-edit')
      await expect(
        page.getByLabel('Nume dispozitiv', { exact: true }),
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
