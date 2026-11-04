import type { PageResponse } from '../../api/types'

export interface Device {
  id: string
  name: string
  description: string | null
  address: string | null
  maxConsumption: number
  userId: string | null
  createdAt: string
  updatedAt: string
}

export type DevicePage = PageResponse<Device>

export interface UpdateDeviceRequest {
  name: string
  description: string | null
  address: string | null
  maxConsumption: number
}

export type DeviceSort =
  | 'name,asc'
  | 'name,desc'
  | 'maxConsumption,asc'
  | 'maxConsumption,desc'
  | 'createdAt,desc'
