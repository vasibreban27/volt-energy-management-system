import { ApiError, get } from '../../api/httpClient'
import { authenticatedRequest } from '../../api/authenticatedRequest'
import { devicesApi } from '../devices/devicesApi'
import type { Device } from '../devices/types'
import type { DailyConsumption } from './types'

export const consumptionApi = {
  async myDevices(userId: string, signal: AbortSignal): Promise<Device[]> {
    const devices: Device[] = []
    let page = 0
    let totalPages: number
    do {
      const result = await devicesApi.listMine(
        userId,
        page,
        100,
        'name,asc',
        signal,
      )
      devices.push(...result.content)
      totalPages = result.totalPages
      page += 1
    } while (page < totalPages)
    return devices
  },

  daily(deviceId: string, date: string, signal: AbortSignal) {
    return authenticatedRequest(async () => {
      const query = new URLSearchParams({ deviceId, date })
      const result = await get<DailyConsumption>(
        `/api/consumption/daily?${query}`,
        { signal },
      )
      if (
        typeof result?.deviceId !== 'string' ||
        result.deviceId.toLowerCase() !== deviceId.toLowerCase() ||
        result.date !== date ||
        !Array.isArray(result.hourlyConsumption) ||
        result.hourlyConsumption.length !== 24 ||
        result.hourlyConsumption.some(
          (value, hour) =>
            value?.hour !== hour ||
            (value.energyKwh !== null &&
              (typeof value.energyKwh !== 'number' ||
                !Number.isFinite(value.energyKwh) ||
                value.energyKwh < 0)),
        )
      ) {
        throw new ApiError(502, 'Datele de consum nu au formatul așteptat.')
      }
      return result
    })
  },
}
