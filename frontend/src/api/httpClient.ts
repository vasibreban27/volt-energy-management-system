const apiBaseUrl = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '')

export class ApiError extends Error {
  status: number
  fields: Record<string, string>

  constructor(
    status: number,
    message: string,
    fields: Record<string, string> = {},
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fields =
      fields && typeof fields === 'object'
        ? Object.fromEntries(
            Object.entries(fields).filter(
              ([, value]) => typeof value === 'string',
            ),
          )
        : {}
  }
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${apiBaseUrl}${path}`, {
      ...options,
      credentials: 'include',
      cache: 'no-store',
      signal: options.signal
        ? AbortSignal.any([options.signal, AbortSignal.timeout(15_000)])
        : AbortSignal.timeout(15_000),
      headers: { Accept: 'application/json', ...options.headers },
    })
  } catch (error) {
    if (options.signal?.aborted) throw error
    throw new ApiError(
      0,
      'Nu putem contacta serverul. Verifică conexiunea și încearcă din nou.',
    )
  }

  if (!response.ok) {
    const body = await response.json().catch(() => null)
    throw new ApiError(
      response.status,
      body?.message ?? 'Cererea nu a putut fi procesată.',
      body?.errors ?? body?.validationErrors,
    )
  }

  if (response.status === 204) return undefined as T
  // Also detects an incorrectly configured proxy returning the SPA's HTML.
  if (!response.headers.get('content-type')?.includes('application/json')) {
    throw new ApiError(
      502,
      'Serverul nu este disponibil. Încearcă din nou mai târziu.',
    )
  }
  return response.json() as Promise<T>
}

export function get<T>(path: string, options?: RequestInit) {
  return request<T>(path, options)
}

export async function post<T>(path: string, body?: unknown): Promise<T> {
  return write<T>('POST', path, body)
}

export async function put<T>(path: string, body: unknown): Promise<T> {
  return write<T>('PUT', path, body)
}

export function remove<T = void>(path: string): Promise<T> {
  return write<T>('DELETE', path)
}

async function write<T>(
  method: 'POST' | 'PUT' | 'DELETE',
  path: string,
  body?: unknown,
): Promise<T> {
  // Fetch per write: Spring can clear the CSRF cookie after authentication.
  // This also avoids sharing a stale token between browser tabs.
  const csrf = await get<{ token: string; headerName: string }>(
    '/api/auth/csrf',
  )
  return request<T>(path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      [csrf.headerName]: csrf.token,
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
}
