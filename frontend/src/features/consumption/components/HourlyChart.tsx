import type { HourlyConsumption } from '../types'
import { formatAxis, formatEnergy, hourLabel } from '../format'

const left = 58
const top = 24
const width = 864
const height = 222
const step = width / 24
const barWidth = 22

function axisMaximum(values: HourlyConsumption[]) {
  const maximum = Math.max(
    0,
    ...values.map((item) => item.energyKwh ?? 0),
  )
  if (maximum === 0) return 1
  const magnitude = 10 ** Math.floor(Math.log10(maximum))
  const scaled = maximum / magnitude
  const rounded = [1, 2, 5, 10].find((value) => value >= scaled) ?? 10
  return rounded * magnitude
}

export default function HourlyChart({
  values,
  deviceName,
}: {
  values: HourlyConsumption[]
  deviceName: string
}) {
  const maximum = axisMaximum(values)

  return (
    <div className="consumption-chart-scroll">
      <svg
        className="consumption-chart"
        viewBox="0 0 950 290"
        role="img"
        aria-label={`Consum orar pentru ${deviceName}, de la ora 00 la 23, în kWh`}
      >
        <text x={left} y={12} className="consumption-axis-unit">
          kWh
        </text>
        {Array.from({ length: 5 }, (_, index) => {
          const y = top + (height * index) / 4
          return (
            <g key={index}>
              <line
                x1={left}
                x2={left + width}
                y1={y}
                y2={y}
                className="consumption-grid-line"
              />
              <text
                x={left - 10}
                y={y + 4}
                textAnchor="end"
                className="consumption-axis-label"
              >
                {formatAxis((maximum * (4 - index)) / 4)}
              </text>
            </g>
          )
        })}
        {values.map(({ hour, energyKwh }) => {
          const x = left + hour * step + (step - barWidth) / 2
          const barHeight =
            energyKwh === null ? 0 : Math.max(2, (energyKwh / maximum) * height)
          return (
            <g key={hour}>
              <rect
                x={left + hour * step}
                y={top}
                width={step}
                height={height}
                fill="transparent"
              >
                <title>
                  {energyKwh === null
                    ? `${hourLabel(hour)} – fără măsurători`
                    : `${hourLabel(hour)} – ${formatEnergy(energyKwh)} kWh`}
                </title>
              </rect>
              {energyKwh !== null && (
                <rect
                  x={x}
                  y={top + height - barHeight}
                  width={barWidth}
                  height={barHeight}
                  rx={4}
                  className="consumption-bar"
                >
                  <title>{`${hourLabel(hour)} – ${formatEnergy(energyKwh)} kWh`}</title>
                </rect>
              )}
              {(hour % 3 === 0 || hour === 23) && (
                <text
                  x={left + hour * step + step / 2}
                  y={top + height + 25}
                  textAnchor="middle"
                  className="consumption-axis-label"
                >
                  {String(hour).padStart(2, '0')}
                </text>
              )}
            </g>
          )
        })}
        <text
          x={left + width}
          y={top + height + 45}
          textAnchor="end"
          className="consumption-axis-unit"
        >
          Ora (UTC)
        </text>
      </svg>
    </div>
  )
}
