import { useCallback, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import EditOutlined from '@mui/icons-material/EditOutlined'
import { usersApi } from '../usersApi'
import { useApiResource } from '../../../hooks/useApiResource'
import { useAuth } from '../../auth/authContext'
import { formatDeviceDate as formatDate } from '../../devices/format'
import ResourceState from '../../../components/common/ResourceState'
import DeleteAction from '../../../components/common/DeleteAction'
import UserDevices from '../components/UserDevices'

export default function AdminUserDetailPage() {
  const { userId = '' } = useParams()
  const { user, expireSession } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [attempt, setAttempt] = useState(0)
  const load = useCallback(
    (signal: AbortSignal) => usersApi.get(userId, signal),
    [userId],
  )
  const resource = useApiResource(`admin-user:${userId}:${attempt}`, load)
  const profile = resource.status === 'success' ? resource.data : null

  function deleted() {
    if (userId === user?.id) {
      expireSession()
      navigate('/login', { replace: true })
    } else navigate('/admin/users', { replace: true, state: { deletionRequested: true } })
  }

  return (
    <div className="dashboard-content admin-page">
      <Link className="device-back" to="/admin/users">
        <ArrowBackRounded /> Înapoi la utilizatori
      </Link>
      {resource.status === 'loading' && <ResourceState loading />}
      {resource.status === 'error' && (
        <ResourceState
          error={resource.error}
          retry={() => setAttempt((current) => current + 1)}
        />
      )}
      {profile && (
        <>
          <div className="page-heading">
            <div>
              <span className="form-eyebrow">PROFIL UTILIZATOR</span>
              <h1>
                {profile.firstName} {profile.lastName}
                <span className="heading-dot">.</span>
              </h1>
              <p>@{profile.username}</p>
            </div>
            <div className="admin-page-actions">
              <Link
                className="button button--primary"
                to={`/admin/users/${profile.id}/edit`}
              >
                <EditOutlined /> Editează profilul
              </Link>
              <DeleteAction
                label="Șterge utilizatorul"
                title={`Ștergi profilul @${profile.username}?`}
                description={`Contul va fi blocat imediat. Dispozitivele vor fi dezasociate și păstrate, iar profilul și credențialele vor fi șterse. Dacă un serviciu nu răspunde, operația continuă automat.${userId === user?.id ? ' Vei fi deconectat din interfață.' : ''}`}
                onConfirm={() => usersApi.remove(profile.id)}
                onDeleted={deleted}
              />
            </div>
          </div>
          {location.state?.saved === true && (
            <div className="notice notice--success" role="status">
              Profilul a fost salvat.
            </div>
          )}
          <section className="admin-panel">
            <h2>Informații profil</h2>
            <dl className="admin-record-fields">
              <div>
                <dt>Prenume</dt>
                <dd>{profile.firstName}</dd>
              </div>
              <div>
                <dt>Nume</dt>
                <dd>{profile.lastName}</dd>
              </div>
              <div>
                <dt>Username</dt>
                <dd>@{profile.username}</dd>
              </div>
              <div>
                <dt>Adresă de email</dt>
                <dd>{profile.email}</dd>
              </div>
              <div>
                <dt>Rol</dt>
                <dd>
                  <span className="role-badge">
                    {profile.role === 'ADMIN' ? 'Administrator' : 'Client'}
                  </span>
                </dd>
              </div>
              <div>
                <dt>Identificator</dt>
                <dd className="device-id">{profile.id}</dd>
              </div>
              <div>
                <dt>Creat la</dt>
                <dd>{formatDate(profile.createdAt)}</dd>
              </div>
              <div>
                <dt>Actualizat la</dt>
                <dd>{formatDate(profile.updatedAt)}</dd>
              </div>
            </dl>
          </section>
          <UserDevices key={profile.id} userId={profile.id} />
        </>
      )}
    </div>
  )
}
