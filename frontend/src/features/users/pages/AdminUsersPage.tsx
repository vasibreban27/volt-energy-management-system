import { useCallback, useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router'
import AddRounded from '@mui/icons-material/AddRounded'
import RefreshRounded from '@mui/icons-material/RefreshRounded'
import { usersApi } from '../usersApi'
import type { UserSort } from '../types'
import { useApiResource } from '../../../hooks/useApiResource'
import Username from '../components/Username'
import Pagination from '../../../components/common/Pagination'
import ResourceState from '../../../components/common/ResourceState'
import SearchField from '../../../components/common/SearchField'

export default function AdminUsersPage() {
  const location = useLocation()
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [sort, setSort] = useState<UserSort>('username,asc')
  const [attempt, setAttempt] = useState(0)
  const [search, setSearch] = useState('')
  const load = useCallback(
    async (signal: AbortSignal) => {
      const deletions = await usersApi.pendingDeletions(signal)
      const profiles = await usersApi.list(page, size, sort, signal, search)
      return { profiles, deletions }
    },
    [page, size, sort, search],
  )
  const resource = useApiResource(
    `admin-users:${page}:${size}:${sort}:${search}:${attempt}`,
    load,
  )

  const pending = resource.status === 'success' ? resource.data.deletions : []
  const hasPending = pending.length > 0

  useEffect(() => {
    if (!hasPending) return
    const timer = window.setInterval(() => setAttempt((current) => current + 1), 5000)
    return () => window.clearInterval(timer)
  }, [hasPending])

  return (
    <div className="dashboard-content admin-page">
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">ADMINISTRARE</span>
          <h1>
            Utilizatori<span className="heading-dot">.</span>
          </h1>
          <p>Gestionează profilurile, rolurile și dispozitivele asociate.</p>
        </div>
        <Link
          className="button button--primary admin-create"
          to="/admin/users/new"
        >
          <AddRounded /> Adaugă utilizator
        </Link>
      </div>
      {location.state?.deletionRequested === true && (
        <div className="notice notice--success" role="status">
          Cererea de ștergere a fost înregistrată. Contul este blocat, iar curățarea datelor continuă automat.
        </div>
      )}
      {hasPending && (
        <div className="notice notice--success" role="status">
          {pending.length} operații de ștergere în curs. Lista se actualizează automat.
          {pending.some((deletion) => deletion.lastError) &&
            ' Un serviciu nu a răspuns; sistemul reîncearcă automat.'}
        </div>
      )}
      <SearchField
        label="Caută utilizatori"
        placeholder="Nume complet, username sau email"
        onSearch={(value) => {
          setSearch(value)
          setPage(0)
          setAttempt((current) => current + 1)
        }}
      />
      <div className="device-toolbar">
        <span className="device-total">
          {resource.status === 'success'
            ? `${resource.data.profiles.totalElements} profiluri`
            : 'Profiluri utilizatori'}
        </span>
        <div className="device-toolbar-controls">
          <label className="device-select">
            Sortează după
            <select
              value={sort}
              onChange={(event) => {
                setSort(event.target.value as UserSort)
                setPage(0)
              }}
            >
              <option value="username,asc">Username, A–Z</option>
              <option value="username,desc">Username, Z–A</option>
              <option value="lastName,asc">Nume, A–Z</option>
              <option value="email,asc">Email, A–Z</option>
              <option value="role,asc">Rol</option>
            </select>
          </label>
          <button
            className="device-refresh"
            aria-label="Reîmprospătează utilizatorii"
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
          {resource.data.profiles.content.length ? (
            <div className="admin-table-wrap">
              <table className="admin-table">
                <caption className="sr-only">Utilizatori</caption>
                <thead>
                  <tr>
                    <th scope="col">Nume</th>
                    <th scope="col">Username</th>
                    <th scope="col">Email</th>
                    <th scope="col">Rol</th>
                    <th scope="col">Acțiuni</th>
                  </tr>
                </thead>
                <tbody>
                  {resource.data.profiles.content.map((profile) => (
                    <tr key={profile.id}>
                      <td>
                        <Link
                          className="admin-record-link"
                          to={`/admin/users/${profile.id}`}
                        >
                          {profile.firstName} {profile.lastName}
                        </Link>
                      </td>
                      <td>
                        <Username username={profile.username} />
                      </td>
                      <td>{profile.email}</td>
                      <td>
                        <span className="role-badge">
                          {profile.role === 'ADMIN'
                            ? 'Administrator'
                            : 'Client'}
                        </span>
                      </td>
                      <td>
                        <div className="admin-row-actions">
                          <Link to={`/admin/users/${profile.id}`}>Detalii</Link>
                          {pending.some((deletion) => deletion.userId === profile.id) ? (
                            <span className="role-badge">Ștergere în curs</span>
                          ) : (
                            <Link
                              to={`/admin/users/${profile.id}/edit`}
                              aria-label={`Editează ${profile.username}`}
                            >
                              Editează
                            </Link>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : (
            <ResourceState
              empty={
                search
                  ? 'Nu am găsit utilizatori pentru această căutare.'
                  : 'Nu există utilizatori pe această pagină.'
              }
              retry={() => {
                setPage(0)
                setAttempt((current) => current + 1)
              }}
            />
          )}
          {resource.data.profiles.totalElements > 0 && (
            <Pagination
              data={resource.data.profiles}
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
