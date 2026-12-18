import { ApiError, get, post, put, remove } from '../../api/httpClient'
import { authenticatedRequest } from '../../api/authenticatedRequest'
import { resourcePath } from '../../api/resourcePath'
import type {
  Device,
  DevicePage,
  DeviceSort,
  UpdateDeviceRequest,
} from './types'

async function getMine(
  id: string,
  userId: string,
  signal?: AbortSignal,
): Promise<Device> {
  if (!/^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i.test(id)) {
    throw new ApiError(404, 'Dispozitivul nu este disponibil.')
  }
  const device = await get<Device>(`/api/devices/${encodeURIComponent(id)}`, {
    signal,
  })
  // Verificarea din interfata trebuie dublata de autorizare in backend.
  if (
    device.id.toLowerCase() !== id.toLowerCase() ||
    device.userId !== userId
  ) {
    throw new ApiError(404, 'Dispozitivul nu mai este asociat contului tău.')
  }
  return device
}

export const devicesApi = {
  list: (
    page: number,
    size: number,
    sort: DeviceSort = 'name,asc',
    userId?: string,
    signal?: AbortSignal,
    search = '',
  ) =>
    authenticatedRequest(() => {
      const query = new URLSearchParams({
        page: String(page),
        size: String(size),
        sort,
      })
      query.append('sort', 'id,asc')
      if (userId) query.set('userId', userId)
      if (search.trim()) query.set('search', search.trim())
      return get<DevicePage>(`/api/devices?${query}`, { signal })
    }),
  get: (id: string, signal?: AbortSignal) =>
    authenticatedRequest(() =>
      get<Device>(resourcePath('devices', id), { signal }),
    ),
  create: (fields: UpdateDeviceRequest) =>
    authenticatedRequest(() => post<Device>('/api/devices', fields)),
  update: (id: string, fields: UpdateDeviceRequest) =>
    authenticatedRequest(() =>
      put<Device>(resourcePath('devices', id), fields),
    ),
  remove: (id: string) =>
    authenticatedRequest(() => remove(resourcePath('devices', id))),
  assign: (id: string, userId: string) =>
    authenticatedRequest(() =>
      put<Device>(`${resourcePath('devices', id)}/user`, { userId }),
    ),
  unassign: (id: string) =>
    authenticatedRequest(() =>
      remove<Device>(`${resourcePath('devices', id)}/user`),
    ),
  listMine: (
    userId: string,
    page: number,
    size: number,
    sort: DeviceSort,
    signal?: AbortSignal,
    search = '',
  ) =>
    authenticatedRequest(async () => {
      const query = new URLSearchParams({
        userId,
        page: String(page),
        size: String(size),
        sort,
      })
      query.append('sort', 'id,asc')
      if (search.trim()) query.set('search', search.trim())
      const result = await get<DevicePage>(`/api/devices?${query}`, { signal })
      if (
        !Array.isArray(result.content) ||
        result.content.some((device) => device.userId !== userId)
      ) {
        throw new ApiError(
          502,
          'Lista dispozitivelor nu a putut fi încărcată. Încearcă din nou.',
        )
      }
      return result
    }),
  getMine: (id: string, userId: string, signal?: AbortSignal) =>
    authenticatedRequest(() => getMine(id, userId, signal)),
  updateMine: (id: string, userId: string, fields: UpdateDeviceRequest) =>
    authenticatedRequest(async () => {
      // Asocierea se poate schimba cat timp formularul este deschis.
      await getMine(id, userId)
      return put<Device>(`/api/devices/${encodeURIComponent(id)}`, fields)
    }),
}
