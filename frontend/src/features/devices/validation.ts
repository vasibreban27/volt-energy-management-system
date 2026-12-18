import type { Device, UpdateDeviceRequest } from './types'

export interface DeviceFormValues {
  name: string
  description: string
  address: string
  maxConsumption: string
}

export function deviceFormValues(device: Device): DeviceFormValues {
  return {
    name: device.name,
    description: device.description ?? '',
    address: device.address ?? '',
    maxConsumption: String(device.maxConsumption).replace('.', ','),
  }
}

export function validateDevice(
  values: DeviceFormValues,
): Record<string, string> {
  const errors: Record<string, string> = {}
  if (!values.name.trim()) errors.name = 'Introdu numele dispozitivului.'
  else if (values.name.trim().length > 100)
    errors.name = 'Folosește cel mult 100 de caractere.'
  if (values.description.length > 1000)
    errors.description = 'Folosește cel mult 1.000 de caractere.'
  if (values.address.length > 255)
    errors.address = 'Folosește cel mult 255 de caractere.'
  const consumption = values.maxConsumption.trim().replace(',', '.')
  if (
    !/^\d+(\.\d{1,3})?$/.test(consumption) ||
    !Number.isFinite(Number(consumption)) ||
    Number(consumption) <= 0
  ) {
    errors.maxConsumption =
      'Introdu o valoare pozitivă, cu cel mult 3 zecimale.'
  } else if (consumption.split('.')[0].replace(/^0+/, '').length > 9) {
    errors.maxConsumption =
      'Folosește cel mult 9 cifre înainte de separatorul zecimal.'
  }
  return errors
}

export function devicePayload(values: DeviceFormValues): UpdateDeviceRequest {
  return {
    name: values.name.trim(),
    description: values.description.trim() || null,
    address: values.address.trim() || null,
    maxConsumption: Number(values.maxConsumption.trim().replace(',', '.')),
  }
}
