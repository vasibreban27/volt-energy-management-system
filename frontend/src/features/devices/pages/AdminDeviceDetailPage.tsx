import { useCallback, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import EditOutlined from '@mui/icons-material/EditOutlined'
import { devicesApi } from '../devicesApi'
import { formatConsumption, formatDeviceDate } from '../format'
import { useApiResource } from '../../../hooks/useApiResource'
import ResourceState from '../../../components/common/ResourceState'
import DeleteAction from '../../../components/common/DeleteAction'
import DeviceAssignment from '../components/DeviceAssignment'
import OverconsumptionDemo from '../../alerts/OverconsumptionDemo'

export default function AdminDeviceDetailPage() {
  const { deviceId = '' } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const [attempt, setAttempt] = useState(0)
  const [associationSaved, setAssociationSaved] = useState(false)
  const load = useCallback(
    (signal: AbortSignal) => devicesApi.get(deviceId, signal),
    [deviceId],
  )
  const resource = useApiResource(`admin-device:${deviceId}:${attempt}`, load)
  const device = resource.status === 'success' ? resource.data : null

  function associationChanged() {
    setAssociationSaved(true)
    setAttempt((current) => current + 1)
  }

  return (
    <div className="dashboard-content admin-page">
      <Link className="device-back" to="/admin/devices">
        <ArrowBackRounded /> Înapoi la dispozitive
      </Link>
      {resource.status === 'loading' && <ResourceState loading />}
      {resource.status === 'error' && (
        <ResourceState
          error={resource.error}
          retry={() => setAttempt((current) => current + 1)}
        />
      )}
      {device && (
        <>
          <div className="page-heading">
            <div>
              <span className="form-eyebrow">DISPOZITIV</span>
              <h1>
                {device.name}
                <span className="heading-dot">.</span>
              </h1>
              <p>Configurație și asociere cu un utilizator.</p>
            </div>
            <div className="admin-page-actions">
              <Link
                className="button button--primary"
                to={`/admin/devices/${device.id}/edit`}
              >
                <EditOutlined /> Editează dispozitivul
              </Link>
              <DeleteAction
                label="Șterge dispozitivul"
                title={`Ștergi dispozitivul „${device.name}”?`}
                description="Dispozitivul și asocierea lui vor fi eliminate. Utilizatorul asociat nu este șters."
                onConfirm={() => devicesApi.remove(device.id)}
                onDeleted={() =>
                  navigate('/admin/devices', {
                    replace: true,
                    state: { deleted: true },
                  })
                }
              />
            </div>
          </div>
          {location.state?.saved === true && (
            <div className="notice notice--success" role="status">
              Dispozitivul a fost salvat.
            </div>
          )}
          {associationSaved && (
            <div className="notice notice--success" role="status">
              Asocierea dispozitivului a fost actualizată.
            </div>
          )}
          <div className="admin-detail-grid">
            <section className="admin-panel">
              <h2>Detalii dispozitiv</h2>
              <dl className="admin-record-fields">
                <div>
                  <dt>Nume</dt>
                  <dd>{device.name}</dd>
                </div>
                <div>
                  <dt>Adresă</dt>
                  <dd>{device.address || 'Nespecificată'}</dd>
                </div>
                <div className="admin-field-wide">
                  <dt>Descriere</dt>
                  <dd className="admin-description">
                    {device.description || 'Nespecificată'}
                  </dd>
                </div>
                <div>
                  <dt>Consum maxim pe oră</dt>
                  <dd className="admin-consumption">
                    {formatConsumption(device.maxConsumption)}
                  </dd>
                </div>
                <div>
                  <dt>Identificator</dt>
                  <dd className="device-id">{device.id}</dd>
                </div>
                <div>
                  <dt>Creat la</dt>
                  <dd>{formatDeviceDate(device.createdAt)}</dd>
                </div>
                <div>
                  <dt>Actualizat la</dt>
                  <dd>{formatDeviceDate(device.updatedAt)}</dd>
                </div>
              </dl>
            </section>
            <DeviceAssignment
              key={`${device.id}:${device.userId}:${attempt}`}
              device={device}
              onChanged={associationChanged}
              onEditing={() => setAssociationSaved(false)}
            />
            <OverconsumptionDemo key={`demo:${device.id}:${device.userId}`} device={device} />
          </div>
        </>
      )}
    </div>
  )
}
