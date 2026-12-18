import { ApiError } from './httpClient'

export function resourcePath(resource: 'users' | 'devices', id: string) {
  if (!/^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i.test(id)) {
    throw new ApiError(404, 'Înregistrarea nu a fost găsită.')
  }
  return `/api/${resource}/${encodeURIComponent(id)}`
}
