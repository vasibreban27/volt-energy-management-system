import { useCallback, useState } from 'react'
import { devicesApi } from '../../devices/devicesApi'
import { useApiResource } from '../../../hooks/useApiResource'
import DeviceTable from '../../devices/components/DeviceTable'
import Pagination from '../../../components/common/Pagination'
import ResourceState from '../../../components/common/ResourceState'

export default function UserDevices({ userId }: { userId: string }) {
  const [page, setPage] = useState(0)
  const [attempt, setAttempt] = useState(0)
  const load = useCallback(
    (signal: AbortSignal) =>
      devicesApi.list(page, 10, 'name,asc', userId, signal),
    [page, userId],
  )
  const resource = useApiResource(
    `user-devices:${userId}:${page}:${attempt}`,
    load,
  )

  return (
    <section
      className="admin-user-devices"
      aria-labelledby="user-devices-title"
    >
      <div className="admin-section-title">
        <div>
          <h2 id="user-devices-title">Dispozitive asociate</h2>
          <p>Asocierile pot fi modificate din pagina fiecărui dispozitiv.</p>
        </div>
      </div>
      {resource.status === 'loading' && <ResourceState loading />}
      {resource.status === 'error' && (
        <ResourceState
          error={resource.error}
          retry={() => setAttempt((current) => current + 1)}
        />
      )}
      {resource.status === 'success' &&
        (resource.data.content.length ? (
          <>
            <DeviceTable devices={resource.data.content} />
            <Pagination data={resource.data} onPageChange={setPage} />
          </>
        ) : (
          <ResourceState
            empty="Utilizatorul nu are dispozitive asociate pe această pagină."
            retry={() => {
              setPage(0)
              setAttempt((current) => current + 1)
            }}
          />
        ))}
    </section>
  )
}
