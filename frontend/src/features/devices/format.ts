const numberFormat = new Intl.NumberFormat('ro-RO', {
  maximumFractionDigits: 3,
})
const dateFormat = new Intl.DateTimeFormat('ro-RO', { dateStyle: 'medium' })

export const formatConsumption = (value: number) => `${numberFormat.format(value)} kWh/oră`
export function formatDeviceDate(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? 'Indisponibilă'
    : dateFormat.format(date)
}
