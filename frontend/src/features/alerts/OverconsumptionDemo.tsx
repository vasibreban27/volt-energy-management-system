import { useState } from 'react'
import BoltRounded from '@mui/icons-material/BoltRounded'
import { post } from '../../api/httpClient'
import { authenticatedRequest } from '../../api/authenticatedRequest'
import { resourcePath } from '../../api/resourcePath'
import { useMutation } from '../../hooks/useMutation'
import { formatEnergy } from '../consumption/format'
import type { Device } from '../devices/types'

interface SimulationResult {
  energyKwh: number
  thresholdKwh: number
  alreadyAlerted: boolean
}

function errorText(error: unknown) {
  const status = (error as { status?: number } | null)?.status
  if (status === 409) return 'Dispozitivul trebuie să fie asociat unui client, ca alerta să aibă destinatar.'
  if (status === 404) return 'Serviciul de monitorizare nu cunoaște încă acest dispozitiv. Încearcă din nou peste câteva secunde.'
  return 'Citirea de test nu a putut fi trimisă. Încearcă din nou.'
}

/** Admin-only demo: sends one reading over the threshold through the real RabbitMQ pipeline. */
export default function OverconsumptionDemo({ device }: { device: Device }) {
  const mutation = useMutation()
  const [result, setResult] = useState<SimulationResult | null>(null)

  return (
    <section className="admin-panel overconsumption-demo" aria-labelledby="overconsumption-demo-heading">
      <h2 id="overconsumption-demo-heading">Test alertă de consum</h2>
      <p className="admin-muted">
        Trimite o citire care depășește pragul de {formatEnergy(device.maxConsumption)} kWh/oră.
        Citirea trece prin coada RabbitMQ, load balancer și o replică de monitorizare, iar alerta
        ajunge prin WebSocket la client și la administratori.
      </p>
      {!device.userId && (
        <p className="admin-muted">Asociază mai întâi dispozitivul unui client.</p>
      )}
      {mutation.error != null && (
        <div className="notice notice--error" role="alert">{errorText(mutation.error)}</div>
      )}
      {result && (
        <div className="notice notice--success" role="status">
          {result.alreadyAlerted
            ? `Am trimis ${formatEnergy(result.energyKwh)} kWh. Pentru ora curentă există deja o alertă; sistemul trimite o singură alertă pe oră pentru fiecare dispozitiv.`
            : `Am trimis ${formatEnergy(result.energyKwh)} kWh. Alerta apare la clopoțel în câteva secunde.`}
        </div>
      )}
      <button
        type="button"
        className="button button--primary"
        disabled={!device.userId || mutation.busy}
        onClick={() => {
          setResult(null)
          void mutation.run(
            () => authenticatedRequest(() => post<SimulationResult>(
              `${resourcePath('devices', device.id).replace('/api/devices/', '/api/consumption/devices/')}/simulated-overconsumption`,
            )),
            setResult,
          )
        }}
      >
        <BoltRounded /> {mutation.busy ? 'Se trimite…' : 'Simulează depășirea pragului'}
      </button>
    </section>
  )
}
