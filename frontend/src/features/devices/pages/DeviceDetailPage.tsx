import { useCallback, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import EditOutlined from '@mui/icons-material/EditOutlined'
import BarChartRounded from '@mui/icons-material/BarChartRounded'
import ElectricalServicesRounded from '@mui/icons-material/ElectricalServicesRounded'
import PlaceOutlined from '@mui/icons-material/PlaceOutlined'
import CheckCircleOutlineRounded from '@mui/icons-material/CheckCircleOutlineRounded'
import DeviceState from '../components/DeviceState'
import { useAuth } from '../../auth/authContext'
import { devicesApi } from '../devicesApi'
import { useApiResource } from '../../../hooks/useApiResource'
import { formatConsumption, formatDeviceDate } from '../format'

export default function DeviceDetailPage() {
  const { user } = useAuth()
  const userId = user!.id
  const { deviceId = '' } = useParams()
  const location = useLocation()
  const [attempt, setAttempt] = useState(0)
  const load = useCallback(
    (signal: AbortSignal) => devicesApi.getMine(deviceId, userId, signal),
    [deviceId, userId],
  )
  const resource = useApiResource(`${userId}:${deviceId}:${attempt}`, load)
  const device = resource.status === 'success' ? resource.data : null

  return (
    <div className="dashboard-content device-detail-page">
      <Link className="device-back" to="/devices">
        <ArrowBackRounded /> Înapoi la dispozitive
      </Link>
      {resource.status === 'loading' && <DeviceState loading />}
      {resource.status === 'error' && (
        <DeviceState
          error={resource.error}
          retry={() => setAttempt((value) => value + 1)}
          back
        />
      )}
      {device && (
        <>
          <div className="page-heading">
            <div>
              <span className="form-eyebrow">DETALII DISPOZITIV</span>
              <h1>
                {device.name}
                <span className="heading-dot">.</span>
              </h1>
              <p>Informațiile și configurația dispozitivului tău.</p>
            </div>
            <div className="device-detail-actions">
              <Link
                className="button button--secondary device-edit-button"
                to={`/consumption?deviceId=${device.id}`}
              >
                <BarChartRounded /> Vezi consumul
              </Link>
              <Link
                className="button button--primary device-edit-button"
                to={`/devices/${device.id}/edit`}
              >
                <EditOutlined /> Editează dispozitivul
              </Link>
            </div>
          </div>
          {location.state?.deviceUpdated === true && (
            <div className="notice notice--success" role="status">
              <CheckCircleOutlineRounded /> Modificările au fost salvate.
            </div>
          )}
          <div className="device-detail-grid">
            <section className="device-info-panel">
              <div className="section-heading">
                <span className="device-icon">
                  <ElectricalServicesRounded />
                </span>
                <div>
                  <h2>Despre dispozitiv</h2>
                  <p>Asociat contului tău</p>
                </div>
              </div>
              <div className="device-description-block">
                <h3>Descriere</h3>
                <p>
                  {device.description ||
                    'Nu ai adăugat încă o descriere pentru acest dispozitiv.'}
                </p>
              </div>
              <div className="device-location-block">
                <PlaceOutlined />
                <div>
                  <h3>Adresă</h3>
                  <p>{device.address || 'Adresă nespecificată'}</p>
                </div>
              </div>
              <dl className="device-metadata">
                <div>
                  <dt>Identificator dispozitiv</dt>
                  <dd className="device-id">{device.id}</dd>
                </div>
                <div>
                  <dt>Adăugat la</dt>
                  <dd>{formatDeviceDate(device.createdAt)}</dd>
                </div>
                <div>
                  <dt>Ultima actualizare</dt>
                  <dd>{formatDeviceDate(device.updatedAt)}</dd>
                </div>
              </dl>
            </section>
            <aside className="device-config-panel">
              <span className="form-eyebrow">CONFIGURAȚIE</span>
              <h2>Consum maxim</h2>
              <strong className="device-large-value">
                {formatConsumption(device.maxConsumption)}
              </strong>
              <p>Valoarea maximă configurată pentru acest dispozitiv.</p>
              <div className="device-owner">
                <span className="avatar">
                  {user?.firstName?.[0]}
                  {user?.lastName?.[0]}
                </span>
                <div>
                  <small>Cont asociat</small>
                  <strong>
                    {user?.firstName} {user?.lastName}
                  </strong>
                </div>
              </div>
              <span className="device-config-note">
                Poți actualiza această valoare din formularul de editare.
              </span>
            </aside>
          </div>
        </>
      )}
    </div>
  )
}
