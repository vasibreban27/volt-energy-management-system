const energyFormat = new Intl.NumberFormat('ro-RO', {
  maximumFractionDigits: 6,
})
const axisFormat = new Intl.NumberFormat('ro-RO', {
  maximumFractionDigits: 6,
})

export const formatEnergy = (value: number) => energyFormat.format(value)
export const formatAxis = (value: number) => axisFormat.format(value)
export const hourLabel = (hour: number) => `${String(hour).padStart(2, '0')}:00`

export function utcToday() {
  return new Date().toISOString().slice(0, 10)
}

export function formatUtcDate(date: string) {
  return new Intl.DateTimeFormat('ro-RO', {
    dateStyle: 'long',
    timeZone: 'UTC',
  }).format(new Date(`${date}T00:00:00Z`))
}
