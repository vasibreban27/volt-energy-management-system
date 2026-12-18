export interface HourlyConsumption {
  hour: number
  energyKwh: number | null
}

export interface DailyConsumption {
  deviceId: string
  date: string
  hourlyConsumption: HourlyConsumption[]
}
