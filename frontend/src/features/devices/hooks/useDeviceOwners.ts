import { useCallback } from 'react'
import { ApiError } from '../../../api/httpClient'
import { useApiResource } from '../../../hooks/useApiResource'
import { usersApi } from '../../users/usersApi'
import type { UserProfile } from '../../users/types'
import type { Device } from '../types'

export function useDeviceOwners(devices: Device[]) {
  const ownerIds = [
    ...new Set(
      devices.flatMap((device) => (device.userId ? [device.userId] : [])),
    ),
  ]
    .sort()
    .join(',')
  const load = useCallback(
    async (signal: AbortSignal) => {
      const entries = await Promise.all(
        (ownerIds ? ownerIds.split(',') : []).map(async (id) => {
          try {
            return [id, await usersApi.get(id, signal)] as const
          } catch (error) {
            if (
              signal.aborted ||
              (error instanceof ApiError && error.status === 401)
            )
              throw error
            return [id, null] as const
          }
        }),
      )
      return Object.fromEntries(entries) as Record<string, UserProfile | null>
    },
    [ownerIds],
  )
  return useApiResource(`device-owners:${ownerIds}`, load)
}
