import CheckRounded from '@mui/icons-material/CheckRounded'
import PersonOutlineRounded from '@mui/icons-material/PersonOutlineRounded'
import ShieldOutlined from '@mui/icons-material/ShieldOutlined'
import DevicesOtherOutlined from '@mui/icons-material/DevicesOtherOutlined'
import EnergySavingsLeafOutlined from '@mui/icons-material/EnergySavingsLeafOutlined'
import { useAuth } from '../features/auth/authContext'
import { Link } from 'react-router'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'

export default function HomePage() {
  const { user } = useAuth()
  if (!user) return null

  return (
    <div className="dashboard-content">
      <div className="page-heading">
        <div>
          <span className="form-eyebrow">
            O NOUĂ PERSPECTIVĂ ASUPRA ENERGIEI
          </span>
          <h1>
            Bine ai venit, {user.firstName}
            <span className="heading-dot">.</span>
          </h1>
          <p>Acesta este spațiul tău pentru o energie mai bine gestionată.</p>
        </div>
        <span className="account-status">
          <span className="status-dot" /> Cont activ
        </span>
      </div>
      <section className="welcome-banner" aria-labelledby="welcome-title">
        <div className="welcome-copy">
          <span className="eyebrow-pill">
            <EnergySavingsLeafOutlined /> CONECTAT LA VIITOR
          </span>
          <h2 id="welcome-title">
            Energia ta.
            <br />
            <span>O perspectivă mai clară.</span>
          </h2>
          <p>
            Contul tău este pregătit. Aici începe un mod mai simplu de a
            înțelege și gestiona energia.
          </p>
          <span className="welcome-check">
            <CheckRounded /> Autentificare reușită
          </span>
        </div>
        <img
          src="/images/energy-home.png"
          alt="Casă inteligentă cu panouri solare"
          width="1024"
          height="1024"
        />
      </section>
      <div className="dashboard-grid">
        <section className="profile-card" aria-labelledby="profile-title">
          <div className="section-heading">
            <span className="section-icon">
              <PersonOutlineRounded />
            </span>
            <div>
              <h2 id="profile-title">Profilul tău</h2>
              <p>Detaliile contului cu care ești conectat.</p>
            </div>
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
                  {user.role === 'ADMIN' ? 'Administrator' : 'Client'}
                </span>
              </dd>
            </div>
          </dl>
          <Link className="text-link" to="/profile">
            Editează profilul
          </Link>
          <div className="profile-security">
            <ShieldOutlined />
            <span>Sesiunea ta este protejată.</span>
          </div>
        </section>
        <section className="next-step-card" aria-labelledby="next-step-title">
          <span className="section-icon">
            <DevicesOtherOutlined />
          </span>
          <h2 id="next-step-title">
            Dispozitivele tale,
            <br /> într-un singur loc.
          </h2>
          <p>
            {user.role === 'CLIENT'
              ? 'Vezi dispozitivele asociate contului tău și actualizează detaliile și configurația lor.'
              : 'Gestionează energia din spațiul tău Volt.'}
          </p>
          <Link
            className="button button--primary home-devices-link"
            to="/devices"
          >
            Vezi dispozitivele mele <ArrowForwardRounded />
          </Link>
          {user.role === 'ADMIN' && (
            <div className="admin-home-links">
              <Link className="button button--primary" to="/admin/users">
                Gestionează utilizatorii <ArrowForwardRounded />
              </Link>
              <Link className="button button--secondary" to="/admin/devices">
                Gestionează dispozitivele <ArrowForwardRounded />
              </Link>
            </div>
          )}
        </section>
      </div>
    </div>
  )
}
