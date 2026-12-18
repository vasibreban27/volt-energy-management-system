import { useCallback, useState } from 'react'
import { usersApi } from '../usersApi'
import { useApiResource } from '../../../hooks/useApiResource'
import ResourceState from '../../../components/common/ResourceState'
import Pagination from '../../../components/common/Pagination'
import SearchField from '../../../components/common/SearchField'

export default function UserPicker({
  value,
  onChange,
  disabled = false,
}: {
  value: string
  onChange: (id: string) => void
  disabled?: boolean
}) {
  const [page, setPage] = useState(0)
  const [attempt, setAttempt] = useState(0)
  const [size, setSize] = useState(20)
  const [search, setSearch] = useState('')
  const [choice, setChoice] = useState({ id: '', label: '' })
  const load = useCallback(
    (signal: AbortSignal) =>
      usersApi.list(page, size, 'lastName,asc', signal, search),
    [page, size, search],
  )
  const resource = useApiResource(
    `picker:${page}:${size}:${search}:${attempt}`,
    load,
  )
  const data = resource.status === 'success' ? resource.data : null

  return (
    <div className="admin-user-picker">
      <SearchField
        label="Caută utilizator pentru asociere"
        placeholder="Nume, username sau email"
        disabled={disabled}
        onSearch={(value) => {
          setSearch(value)
          setPage(0)
          setAttempt((current) => current + 1)
        }}
      />
      {resource.status === 'loading' && (
        <p className="admin-muted" role="status">
          Se încarcă utilizatorii…
        </p>
      )}
      {resource.status === 'error' && (
        <ResourceState
          error={resource.error}
          retry={() => setAttempt((current) => current + 1)}
        />
      )}
      {data && (
        <>
          <label className="form-field admin-select-field">
            Utilizator
            <select
              value={value}
              disabled={disabled}
              onChange={(event) => {
                const id = event.target.value
                setChoice({
                  id,
                  label:
                    event.target.selectedOptions[0].textContent ||
                    'Utilizator selectat',
                })
                onChange(id)
              }}
            >
              <option value="">Selectează un utilizator</option>
              {value && !data.content.some((user) => user.id === value) && (
                <option value={value}>
                  {choice.id === value
                    ? choice.label
                    : 'Utilizator asociat curent'}
                </option>
              )}
              {data.content.map((user) => (
                <option key={user.id} value={user.id}>
                  {user.firstName} {user.lastName} — {user.email}
                </option>
              ))}
            </select>
          </label>
          <p className="admin-picker-summary" role="status">
            {search ? 'Utilizatori găsiți' : 'Utilizatori disponibili'}:{' '}
            {data.totalElements}. Căutarea include toate paginile.
          </p>
          {data.totalElements === 0 && (
            <p className="admin-muted">
              {search
                ? 'Niciun utilizator nu corespunde căutării.'
                : 'Nu există utilizatori disponibili.'}
            </p>
          )}
          <fieldset disabled={disabled}>
            <Pagination
              data={data}
              onPageChange={setPage}
              onSizeChange={(value) => {
                setSize(value)
                setPage(0)
              }}
            />
          </fieldset>
        </>
      )}
    </div>
  )
}
