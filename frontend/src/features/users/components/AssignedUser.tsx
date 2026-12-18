import Username from './Username'
import { useCallback } from 'react'
import { Link } from 'react-router'
import { usersApi } from '../usersApi'
import { useApiResource } from '../../../hooks/useApiResource'

export default function AssignedUser({ userId }: { userId: string }) {
  const load = useCallback(
    (signal: AbortSignal) => usersApi.get(userId, signal),
    [userId],
  )
  const resource = useApiResource(`assigned-user:${userId}`, load)
  if (resource.status === 'loading')
    return <span className="admin-muted">Se încarcă profilul…</span>
  if (resource.status === 'error')
    return <span className="admin-muted">Profil indisponibil.</span>
  return (
    <Link className="admin-assigned-name" to={`/admin/users/${userId}`}>
      {resource.data.firstName} {resource.data.lastName}
      <small>
        <Username username={resource.data.username} />
      </small>
    </Link>
  )
}
