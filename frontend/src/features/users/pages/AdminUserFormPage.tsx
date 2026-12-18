import { useCallback, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import UserForm from '../components/UserForm'
import ResourceState from '../../../components/common/ResourceState'
import { usersApi } from '../usersApi'
import type { UserProfile } from '../types'
import { useApiResource } from '../../../hooks/useApiResource'
import { useAuth } from '../../auth/authContext'

export default function AdminUserFormPage() {
  const { userId } = useParams()
  const navigate = useNavigate()
  const { user, retry } = useAuth()
  const [attempt, setAttempt] = useState(0)
  const load = useCallback(
    (signal: AbortSignal) =>
      userId ? usersApi.get(userId, signal) : Promise.resolve(null),
    [userId],
  )
  const resource = useApiResource<UserProfile | null>(
    `user-form:${userId || 'new'}:${attempt}`,
    load,
  )

  function saved(profile: UserProfile) {
    if (profile.id === user?.id) retry()
    navigate(`/admin/users/${profile.id}`, {
      replace: true,
      state: { saved: true },
    })
  }

  return (
    <div className="dashboard-content admin-page">
      <Link className="device-back" to="/admin/users">
        <ArrowBackRounded /> Înapoi la utilizatori
      </Link>
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">ADMINISTRARE UTILIZATORI</span>
          <h1>
            {userId ? 'Editează utilizatorul' : 'Adaugă utilizator'}
            <span className="heading-dot">.</span>
          </h1>
          <p>Profilul și rolul utilizatorului în aplicație.</p>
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
        <UserForm
          key={resource.data?.id || 'new'}
          profile={resource.data || undefined}
          onSaved={saved}
        />
      )}
    </div>
  )
}
