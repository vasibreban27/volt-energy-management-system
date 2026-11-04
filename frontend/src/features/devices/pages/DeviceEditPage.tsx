import { useCallback, useState } from 'react'
import { Link, useParams } from 'react-router'
import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import InfoOutlined from '@mui/icons-material/InfoOutlined'
import DeviceEditForm from '../components/DeviceEditForm'
import DeviceState from '../components/DeviceState'
import { useAuth } from '../../auth/authContext'
import { devicesApi } from '../devicesApi'
import { useApiResource } from '../../../hooks/useApiResource'

export default function DeviceEditPage() {
  const { user } = useAuth()
  const userId = user!.id
  const { deviceId = '' } = useParams()
  const [attempt, setAttempt] = useState(0)
  const load = useCallback(
    (signal: AbortSignal) => devicesApi.getMine(deviceId, userId, signal),
    [deviceId, userId],
  )
  const resource = useApiResource(`${userId}:${deviceId}:${attempt}`, load)

  return (
    <div className="dashboard-content device-edit-page">
      <Link className="device-back" to="/devices">
        <ArrowBackRounded /> Înapoi la dispozitive
      </Link>
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">SETĂRILE DISPOZITIVULUI</span>
          <h1>
            Editează dispozitivul<span className="heading-dot">.</span>
          </h1>
          <p>Păstrează informațiile dispozitivelor tale la zi.</p>
        </div>
      </div>
      {resource.status === 'loading' && <DeviceState loading />}
      {resource.status === 'error' && (
        <DeviceState
          error={resource.error}
          retry={() => setAttempt((value) => value + 1)}
          back
        />
      )}
      {resource.status === 'success' && (
        <div className="device-edit-grid">
          <DeviceEditForm key={resource.data.id} device={resource.data} />
          <aside className="device-edit-aside">
            <InfoOutlined />
            <h2>Un dispozitiv ușor de recunoscut.</h2>
            <p>
              Alege un nume clar și o adresă precisă, ca să găsești rapid
              dispozitivul de care ai nevoie.
            </p>
            <div>
              <strong>{resource.data.name}</strong>
              <span className="device-id">{resource.data.id}</span>
            </div>
            <p>Dispozitivul rămâne asociat contului tău după editare.</p>
          </aside>
        </div>
      )}
    </div>
  )
}
