import { useCallback, useState } from 'react'
import DevicesOtherOutlined from '@mui/icons-material/DevicesOtherOutlined'
import RefreshRounded from '@mui/icons-material/RefreshRounded'
import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'
import DeviceCard from '../components/DeviceCard'
import SearchField from '../../../components/common/SearchField'
import DeviceState from '../components/DeviceState'
import { useAuth } from '../../auth/authContext'
import { devicesApi } from '../devicesApi'
import { useApiResource } from '../../../hooks/useApiResource'
import type { DeviceSort } from '../types'

export default function DevicesPage() {
  const { user } = useAuth()
  const userId = user!.id
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(6)
  const [sort, setSort] = useState<DeviceSort>('name,asc')
  const [attempt, setAttempt] = useState(0)
  const [search, setSearch] = useState('')
  const load = useCallback(
    (signal: AbortSignal) =>
      devicesApi.listMine(userId, page, size, sort, signal, search),
    [userId, page, size, sort, search],
  )
  const resource = useApiResource(
    `${userId}:${page}:${size}:${sort}:${search}:${attempt}`,
    load,
  )
  const data = resource.status === 'success' ? resource.data : null
  const loading = resource.status === 'loading'

  function refresh() {
    setAttempt((value) => value + 1)
  }

  return (
    <div className="dashboard-content devices-page">
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">ENERGIA CASEI TALE, ORGANIZATĂ</span>
          <h1>
            Dispozitivele mele<span className="heading-dot">.</span>
          </h1>
          <p>
            Dispozitivele asociate contului tău și setările lor, într-un singur
            loc.
          </p>
        </div>
        <span className="account-status">
          <span className="status-dot" />{' '}
          {user?.role === 'ADMIN' ? 'Cont administrator' : 'Cont client'}
        </span>
      </div>
      <section className="devices-intro" aria-label="Despre dispozitivele tale">
        <span className="device-icon">
          <DevicesOtherOutlined />
        </span>
        <div>
          <h2>Mai multă claritate, dispozitiv cu dispozitiv.</h2>
          <p>
            Consultă detaliile, verifică adresele și actualizează configurația
            dispozitivelor tale.
          </p>
        </div>
      </section>
      <SearchField
        label="Caută în dispozitivele mele"
        placeholder="Nume, descriere sau adresă"
        onSearch={(value) => {
          setSearch(value)
          setPage(0)
          setAttempt((current) => current + 1)
        }}
      />
      <div className="device-toolbar">
        <div className="device-total" role="status">
          {data ? (
            <>
              <strong>{data.totalElements.toLocaleString('ro-RO')}</strong>{' '}
              {data.totalElements === 1
                ? 'dispozitiv asociat'
                : 'dispozitive asociate'}
            </>
          ) : loading ? (
            'Se încarcă lista…'
          ) : (
            'Dispozitivele tale'
          )}
        </div>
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
            onClick={refresh}
            disabled={loading}
            aria-label="Reîmprospătează dispozitivele"
            title="Reîmprospătează dispozitivele"
          >
            <RefreshRounded />
          </button>
        </div>
      </div>
      {loading && <DeviceState loading />}
      {resource.status === 'error' && (
        <DeviceState error={resource.error} retry={refresh} />
      )}
      {data && data.content.length === 0 && (
        <section className="device-empty">
          <span className="device-state-icon">
            <DevicesOtherOutlined />
          </span>
          <h2>
            {search
              ? 'Niciun dispozitiv găsit.'
              : data.totalElements
                ? 'Această pagină nu mai conține dispozitive.'
                : 'Un spațiu pregătit pentru dispozitivele tale.'}
          </h2>
          <p>
            {search
              ? 'Încearcă alt nume, o adresă sau șterge căutarea.'
              : data.totalElements
                ? 'Lista s-a modificat. Revino la prima pagină pentru a vedea dispozitivele disponibile.'
                : user?.role === 'ADMIN'
                  ? 'Nu ai încă dispozitive asociate. Le poți asocia contului tău din pagina Toate dispozitivele.'
                  : 'Nu ai încă dispozitive asociate contului. Când administratorul îți atribuie un dispozitiv, îl vei găsi aici.'}
          </p>
          <button
            className="button button--secondary"
            onClick={() => {
              setPage(0)
              refresh()
            }}
          >
            {data.totalElements ? 'Mergi la prima pagină' : 'Verifică din nou'}{' '}
            <RefreshRounded />
          </button>
        </section>
      )}
      {data && data.content.length > 0 && (
        <>
          <ul className="device-grid" aria-label="Dispozitive asociate">
            {data.content.map((device) => (
              <li key={device.id}>
                <DeviceCard device={device} />
              </li>
            ))}
          </ul>
          <div className="device-pagination">
            <label className="device-select">
              Pe pagină
              <select
                value={size}
                onChange={(event) => {
                  setSize(Number(event.target.value))
                  setPage(0)
                }}
              >
                <option value={6}>6 dispozitive</option>
                <option value={12}>12 dispozitive</option>
                <option value={24}>24 dispozitive</option>
              </select>
            </label>
            <span>
              Pagina {data.page + 1} din {Math.max(1, data.totalPages)}
            </span>
            <div className="device-page-buttons">
              <button
                onClick={() => setPage(data.page - 1)}
                disabled={data.page === 0}
                aria-label="Pagina anterioară"
              >
                <ArrowBackRounded />
              </button>
              <button
                onClick={() => setPage(data.page + 1)}
                disabled={data.page + 1 >= data.totalPages}
                aria-label="Pagina următoare"
              >
                <ArrowForwardRounded />
              </button>
            </div>
          </div>
        </>
      )}
    </div>
  )
}
