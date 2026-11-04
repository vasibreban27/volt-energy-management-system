import { useCallback, useState } from 'react'
import { Link, useLocation } from 'react-router'
import AddRounded from '@mui/icons-material/AddRounded'
import RefreshRounded from '@mui/icons-material/RefreshRounded'
import { devicesApi } from '../devicesApi'
import type { DeviceSort } from '../types'
import { useApiResource } from '../../../hooks/useApiResource'
import DeviceTable from '../components/DeviceTable'
import Pagination from '../../../components/common/Pagination'
import ResourceState from '../../../components/common/ResourceState'
import SearchField from '../../../components/common/SearchField'

export default function AdminDevicesPage() {
  const location = useLocation()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [sort, setSort] = useState<DeviceSort>('name,asc')
  const [attempt, setAttempt] = useState(0)
  const [search, setSearch] = useState('')
  const load = useCallback(
    (signal: AbortSignal) =>
      devicesApi.list(page, size, sort, undefined, signal, search),
    [page, size, sort, search],
  )
  const resource = useApiResource(
    `admin-devices:${page}:${size}:${sort}:${search}:${attempt}`,
    load,
  )

  return (
    <div className="dashboard-content admin-page">
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">ADMINISTRARE</span>
          <h1>
            Dispozitive<span className="heading-dot">.</span>
          </h1>
          <p>
            Gestionează toate dispozitivele și asocierile lor cu utilizatorii.
          </p>
        </div>
        <Link
          className="button button--primary admin-create"
          to="/admin/devices/new"
        >
          <AddRounded /> Adaugă dispozitiv
        </Link>
      </div>
      {location.state?.deleted === true && (
        <div className="notice notice--success" role="status">
          Dispozitivul a fost șters.
        </div>
      )}
      <SearchField
        label="Caută dispozitive"
        placeholder="Nume, descriere sau adresă"
        onSearch={(value) => {
          setSearch(value)
          setPage(0)
          setAttempt((current) => current + 1)
        }}
      />
      <div className="device-toolbar">
        <span className="device-total">
          {resource.status === 'success'
            ? `${resource.data.totalElements} dispozitive`
            : 'Toate dispozitivele'}
        </span>
        <div className="device-toolbar-controls">
          <label className="device-select">
            Sortează după
            <select
              value={sort}
              onChange={(event) => {
                setSort(event.target.value as DeviceSort)
                setPage(0)
              }}
            >
              <option value="name,asc">Nume, A–Z</option>
              <option value="name,desc">Nume, Z–A</option>
              <option value="maxConsumption,asc">
                Consum maxim, crescător
              </option>
              <option value="maxConsumption,desc">
                Consum maxim, descrescător
              </option>
              <option value="createdAt,desc">Cele mai noi</option>
            </select>
          </label>
          <button
            className="device-refresh"
            aria-label="Reîmprospătează dispozitivele"
            disabled={resource.status === 'loading'}
            onClick={() => setAttempt((current) => current + 1)}
          >
            <RefreshRounded />
          </button>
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
        <>
          {resource.data.content.length ? (
            <DeviceTable devices={resource.data.content} />
          ) : (
            <ResourceState
              empty={
                search
                  ? 'Nu am găsit dispozitive pentru această căutare.'
                  : 'Nu există dispozitive pe această pagină.'
              }
              retry={() => {
                setPage(0)
                setAttempt((current) => current + 1)
              }}
            />
          )}
          {resource.data.totalElements > 0 && (
            <Pagination
              data={resource.data}
              onPageChange={setPage}
              onSizeChange={(value) => {
                setSize(value)
                setPage(0)
              }}
            />
          )}
        </>
      )}
    </div>
  )
}
