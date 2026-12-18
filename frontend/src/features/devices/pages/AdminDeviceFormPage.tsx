import { useCallback, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import AdminDeviceForm from '../components/AdminDeviceForm'
import ResourceState from '../../../components/common/ResourceState'
import { devicesApi } from '../devicesApi'
import type { Device } from '../types'
import { useApiResource } from '../../../hooks/useApiResource'

export default function AdminDeviceFormPage() {
  const { deviceId } = useParams()
  const navigate = useNavigate()
  const [attempt, setAttempt] = useState(0)
  const load = useCallback(
    (signal: AbortSignal) =>
      deviceId ? devicesApi.get(deviceId, signal) : Promise.resolve(null),
    [deviceId],
  )
  const resource = useApiResource<Device | null>(
    `admin-device-form:${deviceId || 'new'}:${attempt}`,
    load,
  )

  return (
    <div className="dashboard-content admin-page">
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">ADMINISTRARE DISPOZITIVE</span>
          <h1>
            {deviceId ? 'Editează dispozitivul' : 'Adaugă dispozitiv'}
            <span className="heading-dot">.</span>
          </h1>
          <p>Configurează detaliile și consumul maxim al dispozitivului.</p>
        </div>
      </div>
      {resource.status === 'loading' && <ResourceState loading />}
      {resource.status === 'error' && (
        <ResourceState
          error={resource.error}
          retry={() => setAttempt((current) => current + 1)}
        />
      )}
      {resource.status === 'success' && (
        <AdminDeviceForm
          key={resource.data?.id || 'new'}
          device={resource.data || undefined}
          onSaved={(device) =>
            navigate(`/admin/devices/${device.id}`, {
              replace: true,
              state: { saved: true },
            })
          }
        />
      )}
    </div>
  )
}
