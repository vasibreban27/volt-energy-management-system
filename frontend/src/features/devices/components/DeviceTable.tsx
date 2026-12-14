import { Link } from 'react-router'
import type { Device } from '../types'
import { formatConsumption } from '../format'
import { useDeviceOwners } from '../hooks/useDeviceOwners'

export default function DeviceTable({ devices }: { devices: Device[] }) {
  const owners = useDeviceOwners(devices)

  function ownerName(userId: string) {
    if (owners.status === 'loading') return 'Se încarcă…'
    const owner = owners.status === 'success' ? owners.data[userId] : null
    return owner ? `${owner.firstName} ${owner.lastName}` : 'Profil indisponibil'
  }

  return (
    <div className="admin-table-wrap">
      <table className="admin-table">
        <caption className="sr-only">Dispozitive</caption>
        <thead>
          <tr>
            <th scope="col">Dispozitiv</th>
            <th scope="col">Adresă</th>
            <th scope="col">Consum maxim pe oră</th>
            <th scope="col">Asociere</th>
            <th scope="col">Acțiuni</th>
          </tr>
        </thead>
        <tbody>
          {devices.map((device) => (
            <tr key={device.id}>
              <td>
                <Link
                  className="admin-record-link"
                  to={`/admin/devices/${device.id}`}
                >
                  {device.name}
                </Link>
              </td>
              <td>{device.address || 'Nespecificată'}</td>
              <td>{formatConsumption(device.maxConsumption)}</td>
              <td>
                {device.userId ? (
                  <Link
                    className="admin-owner-link"
                    to={`/admin/users/${device.userId}`}
                    title="Vezi profilul utilizatorului"
                  >
                    {ownerName(device.userId)}
                  </Link>
                ) : (
                  <span className="admin-unassigned">Neasociat</span>
                )}
              </td>
              <td>
                <div className="admin-row-actions">
                  <Link to={`/admin/devices/${device.id}`}>Detalii</Link>
                  <Link
                    to={`/admin/devices/${device.id}/edit`}
                    aria-label={`Editează ${device.name}`}
                  >
                    Editează
                  </Link>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
