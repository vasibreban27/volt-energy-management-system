import { Link } from 'react-router'
import ElectricalServicesRounded from '@mui/icons-material/ElectricalServicesRounded'
import PlaceOutlined from '@mui/icons-material/PlaceOutlined'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'
import EditOutlined from '@mui/icons-material/EditOutlined'
import type { Device } from '../types'
import { formatConsumption } from '../format'

export default function DeviceCard({ device }: { device: Device }) {
  return (
    <article className="device-card" aria-labelledby={`device-${device.id}`}>
      <div className="device-card-top">
        <span className="device-icon">
          <ElectricalServicesRounded />
        </span>
        <span className="device-assignment">
          <span className="status-dot" /> Asociat contului tău
        </span>
      </div>
      <h2 id={`device-${device.id}`}>
        <Link to={`/devices/${device.id}`}>{device.name}</Link>
      </h2>
      <p className="device-card-description">
        {device.description || 'Nu ai adăugat încă o descriere.'}
      </p>
      <p className="device-address">
        <PlaceOutlined />
        <span>{device.address || 'Adresă nespecificată'}</span>
      </p>
      <div className="device-consumption">
        <span>Consum maxim configurat</span>
        <strong>{formatConsumption(device.maxConsumption)}</strong>
      </div>
      <div className="device-card-actions">
        <Link to={`/devices/${device.id}`} className="device-details-link">
          Vezi detalii <ArrowForwardRounded />
        </Link>
        <Link
          to={`/devices/${device.id}/edit`}
          className="device-edit-link"
          aria-label={`Editează ${device.name}`}
        >
          <EditOutlined /> Editează
        </Link>
      </div>
    </article>
  )
}
