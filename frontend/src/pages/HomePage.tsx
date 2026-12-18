import PersonOutlineRounded from '@mui/icons-material/PersonOutlineRounded'
import { useAuth } from '../features/auth/authContext'
import { Link } from 'react-router'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'
import './home.css'

export default function HomePage() {
  const { user } = useAuth()
  if (!user) return null
  const admin = user.role === 'ADMIN'
  const action = admin
    ? {
        title: 'Administrarea platformei',
        description: 'Creează conturi și gestionează profilurile, rolurile și accesul utilizatorilor.',
        label: 'Gestionează utilizatorii',
        path: '/admin/users',
      }
    : {
        title: 'Dispozitivele tale',
        description: 'Consultă dispozitivele asociate contului tău și actualizează-le configurația.',
        label: 'Vezi dispozitivele mele',
        path: '/devices',
      }

  return (
    <div className="dashboard-content">
      <header className="page-heading">
        <h1>
          Bine ai venit, {user.firstName}
          <span className="heading-dot">.</span>
        </h1>
      </header>
      <div className="home-grid">
        <section className="home-intro" aria-labelledby="home-action-title">
          <div className="home-intro-copy">
            <h2 id="home-action-title">{action.title}</h2>
            <p>{action.description}</p>
            <Link className="button button--primary home-action" to={action.path}>
              {action.label} <ArrowForwardRounded />
            </Link>
          </div>
          <img
            src="/images/energy-home-1254.webp"
            srcSet="/images/energy-home-640.webp 640w, /images/energy-home-1024.webp 1024w, /images/energy-home-1254.webp 1254w"
            sizes="(max-width: 680px) 100vw, 640px"
            alt=""
            width="1024"
            height="1024"
            loading="lazy"
          />
        </section>
        <section className="profile-card" aria-labelledby="profile-title">
          <div className="section-heading">
            <span className="section-icon">
              <PersonOutlineRounded />
            </span>
            <h2 id="profile-title">Profilul tău</h2>
          </div>
          <dl className="profile-details">
            <div>
              <dt>Nume complet</dt>
              <dd>
                {user.firstName} {user.lastName}
              </dd>
            </div>
            <div>
              <dt>Nume de utilizator</dt>
              <dd>@{user.username}</dd>
            </div>
            <div>
              <dt>Adresă de email</dt>
              <dd>{user.email}</dd>
            </div>
            <div>
              <dt>Tip de cont</dt>
              <dd>
                <span className="role-badge">
                  {admin ? 'Administrator' : 'Client'}
                </span>
              </dd>
            </div>
          </dl>
          <Link className="text-link" to="/profile">
            Editează profilul
          </Link>
        </section>
      </div>
    </div>
  )
}
