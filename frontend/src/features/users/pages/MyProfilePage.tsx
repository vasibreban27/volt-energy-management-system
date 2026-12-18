import { useCallback, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import ResourceState from '../../../components/common/ResourceState'
import { useApiResource } from '../../../hooks/useApiResource'
import { useAuth } from '../../auth/authContext'
import { usersApi } from '../usersApi'
import MyProfileForm from '../components/MyProfileForm'

export default function MyProfilePage() {
  const { user, retry } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const [saved, setSaved] = useState(location.state?.saved === true)
  const [attempt, setAttempt] = useState(0)
  const load = useCallback((signal: AbortSignal) => usersApi.me(signal), [])
  const resource = useApiResource(`my-profile:${user!.id}:${attempt}`, load)

  function onSaved() {
    navigate('/profile', { replace: true, state: { saved: true } })
    retry()
  }

  return (
    <div className="dashboard-content admin-page">
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">CONTUL MEU</span>
          <h1>
            Profilul meu<span className="heading-dot">.</span>
          </h1>
          <p>Actualizează numele și datele de contact ale contului tău.</p>
        </div>
      </div>
      <div className="profile-role">
        <span className="role-badge">
          {user?.role === 'ADMIN' ? 'Administrator' : 'Client'}
        </span>
      </div>
      {saved && (
        <div className="notice notice--success" role="status">
          Profilul a fost actualizat.
        </div>
      )}
      {resource.status === 'loading' && <ResourceState loading />}
      {resource.status === 'error' && (
        <ResourceState
          error={resource.error}
          retry={() => setAttempt((current) => current + 1)}
        />
      )}
      {resource.status === 'success' && (
        <MyProfileForm
          profile={resource.data}
          onSaved={onSaved}
          onEditing={() => setSaved(false)}
        />
      )}
    </div>
  )
}
