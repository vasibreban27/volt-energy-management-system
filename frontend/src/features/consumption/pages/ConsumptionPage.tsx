import { useCallback, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import BarChartRounded from '@mui/icons-material/BarChartRounded'
import CalendarMonthRounded from '@mui/icons-material/CalendarMonthRounded'
import RefreshRounded from '@mui/icons-material/RefreshRounded'
import ResourceState from '../../../components/common/ResourceState'
import { useAuth } from '../../auth/authContext'
import { useApiResource } from '../../../hooks/useApiResource'
import { consumptionApi } from '../consumptionApi'
import HourlyChart from '../components/HourlyChart'
import { formatEnergy, formatUtcDate, hourLabel, utcToday } from '../format'
import type { Device } from '../../devices/types'

function DailyResult({
  device,
  date,
  attempt,
  retry,
}: {
  device: Device
  date: string
  attempt: number
  retry: () => void
}) {
  const load = useCallback(
    (signal: AbortSignal) => consumptionApi.daily(device.id, date, signal),
    [device.id, date],
  )
  const resource = useApiResource(`${device.id}:${date}:${attempt}`, load)

  if (resource.status === 'loading') return <ResourceState loading />
  if (resource.status === 'error') {
    return (
      <ResourceState
        empty="Nu am putut încărca istoricul"
        error={resource.error}
        retry={retry}
      />
    )
  }

  const values = resource.data.hourlyConsumption
  const measured = values.filter((value) => value.energyKwh !== null)
  if (measured.length === 0) {
    return (
      <section className="consumption-empty">
        <span className="section-icon"><BarChartRounded /></span>
        <h2>Nu există măsurători pentru această zi.</h2>
        <p>Alege o altă dată sau revino după ce dispozitivul trimite valori.</p>
      </section>
    )
  }

  const total = measured.reduce((sum, value) => sum + value.energyKwh!, 0)
  const peak = measured.reduce((highest, value) =>
    value.energyKwh! > highest.energyKwh! ? value : highest,
  )

  return (
    <section className="consumption-panel" aria-labelledby="consumption-chart-title">
      <div className="consumption-panel-heading">
        <div>
          <span className="form-eyebrow">CONSUM PE ORE</span>
          <h2 id="consumption-chart-title">{formatUtcDate(date)}</h2>
          <p>{device.name} · valorile sunt afișate în kWh, pe ore UTC.</p>
        </div>
        <span className="consumption-period">00:00 – 23:59 UTC</span>
      </div>

      <div className="consumption-summary">
        <div><span>Total înregistrat</span><strong>{formatEnergy(total)} <small>kWh</small></strong></div>
        <div><span>Ora cu cel mai mare consum</span><strong>{hourLabel(peak.hour)}</strong></div>
        <div><span>Ore cu măsurători</span><strong>{measured.length} <small>din 24</small></strong></div>
      </div>

      <figure className="consumption-figure">
        <HourlyChart values={values} deviceName={device.name} />
        <p className="consumption-scroll-hint">Glisează graficul pentru a vedea toate orele.</p>
        <figcaption>
          Fiecare bară reprezintă energia consumată într-o oră. Orele fără bară
          nu au măsurători; acestea nu sunt tratate ca zero.
        </figcaption>
      </figure>

      <details className="consumption-values">
        <summary>Vezi valorile exacte pentru fiecare oră</summary>
        <div className="consumption-table-wrap">
          <table>
            <thead><tr><th scope="col">Ora (UTC)</th><th scope="col">Consum</th></tr></thead>
            <tbody>
              {values.map(({ hour, energyKwh }) => (
                <tr key={hour}>
                  <th scope="row">{hourLabel(hour)}</th>
                  <td>{energyKwh === null ? 'Fără măsurători' : `${formatEnergy(energyKwh)} kWh`}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </section>
  )
}

export default function ConsumptionPage() {
  const { user } = useAuth()
  const userId = user!.id
  const [searchParams, setSearchParams] = useSearchParams()
  const [date, setDate] = useState(utcToday)
  const [devicesAttempt, setDevicesAttempt] = useState(0)
  const [dayAttempt, setDayAttempt] = useState(0)
  const loadDevices = useCallback(
    (signal: AbortSignal) => consumptionApi.myDevices(userId, signal),
    [userId],
  )
  const devices = useApiResource(`${userId}:${devicesAttempt}`, loadDevices)
  const available = devices.status === 'success' ? devices.data : []
  const requestedId = searchParams.get('deviceId')
  const selectedDevice =
    available.find((device) => device.id === requestedId) ?? available[0]

  return (
    <div className="dashboard-content consumption-page">
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">ENERGIA TA, ORĂ CU ORĂ</span>
          <h1>Istoric consum<span className="heading-dot">.</span></h1>
          <p>Alege un dispozitiv și o zi pentru a vedea consumul înregistrat.</p>
        </div>
        <span className="account-status"><span className="status-dot" /> Datele tale</span>
      </div>

      <section className="consumption-intro">
        <span className="device-icon"><BarChartRounded /></span>
        <div>
          <h2>O imagine clară a fiecărei zile.</h2>
          <p>Compară orele cu măsurători și consultă valorile exacte pentru dispozitivele asociate contului tău.</p>
        </div>
      </section>

      {devices.status === 'loading' && <ResourceState loading />}
      {devices.status === 'error' && (
        <ResourceState
          empty="Nu am putut încărca dispozitivele"
          error={devices.error}
          retry={() => setDevicesAttempt((value) => value + 1)}
        />
      )}
      {devices.status === 'success' && available.length === 0 && (
        <section className="consumption-empty">
          <span className="section-icon"><BarChartRounded /></span>
          <h2>Nu ai încă dispozitive asociate.</h2>
          <p>Istoricul va apărea aici după ce primești un dispozitiv și acesta trimite măsurători.</p>
          <Link className="button button--secondary" to="/devices">Vezi dispozitivele mele</Link>
        </section>
      )}
      {selectedDevice && (
        <>
          <section className="consumption-controls" aria-label="Filtre pentru istoricul de consum">
            <label className="consumption-control">
              Dispozitiv
              <select
                value={selectedDevice.id}
                onChange={(event) => setSearchParams({ deviceId: event.target.value })}
              >
                {available.map((device) => (
                  <option key={device.id} value={device.id}>{device.name}</option>
                ))}
              </select>
            </label>
            <label className="consumption-control">
              Ziua
              <span className="consumption-date-input">
                <CalendarMonthRounded aria-hidden="true" />
                <input
                  type="date"
                  value={date}
                  max={utcToday()}
                  onChange={(event) => {
                    if (event.target.value) setDate(event.target.value)
                  }}
                />
              </span>
            </label>
            <button
              className="consumption-refresh"
              type="button"
              onClick={() => setDayAttempt((value) => value + 1)}
              aria-label="Reîmprospătează consumul"
              title="Reîmprospătează consumul"
            >
              <RefreshRounded />
            </button>
            <Link className="consumption-device-link" to={`/devices/${selectedDevice.id}`}>
              Detalii dispozitiv
            </Link>
          </section>
          <DailyResult
            device={selectedDevice}
            date={date}
            attempt={dayAttempt}
            retry={() => setDayAttempt((value) => value + 1)}
          />
        </>
      )}
    </div>
  )
}
