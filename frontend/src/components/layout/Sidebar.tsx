import { useState } from 'react'
import { NavLink } from 'react-router'
import GridViewRounded from '@mui/icons-material/GridViewRounded'
import DevicesOtherOutlined from '@mui/icons-material/DevicesOtherOutlined'
import BarChartRounded from '@mui/icons-material/BarChartRounded'
import PersonOutlineRounded from '@mui/icons-material/PersonOutlineRounded'
import PeopleOutlineRounded from '@mui/icons-material/PeopleOutlineRounded'
import LogoutRounded from '@mui/icons-material/LogoutRounded'
import EnergySavingsLeafOutlined from '@mui/icons-material/EnergySavingsLeafOutlined'
import SupportAgentOutlined from '@mui/icons-material/SupportAgentOutlined'
import Brand from '../Brand'
import { useAuth } from '../../features/auth/authContext'
import { authErrorMessage } from '../../features/auth/authApi'

export default function Sidebar() {
  const { user, logout } = useAuth()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function handleLogout() {
    setBusy(true)
    setError('')
    try {
      await logout()
    } catch (cause) {
      setError(authErrorMessage(cause))
    } finally {
      setBusy(false)
    }
  }

  return (
    <aside className="sidebar">
      <Brand compact />
      <span className="sidebar-label">
        {user?.role === 'ADMIN' ? 'ADMINISTRARE' : 'SPAȚIUL MEU'}
      </span>
      <nav aria-label="Navigare principală">
        <NavLink to="/" end className="sidebar-link">
          <GridViewRounded /> Privire de ansamblu
        </NavLink>
        <NavLink to="/devices" className="sidebar-link">
          <DevicesOtherOutlined /> Dispozitivele mele
        </NavLink>
        <NavLink to="/consumption" className="sidebar-link">
          <BarChartRounded /> Istoric consum
        </NavLink>
        <NavLink to="/support" className="sidebar-link">
          <SupportAgentOutlined /> Suport
        </NavLink>
        <NavLink to="/chat" className="sidebar-link">
          <SupportAgentOutlined /> {user?.role === 'ADMIN' ? 'Chat clienți' : 'Chat administrator'}
        </NavLink>
        {user?.role === 'ADMIN' && (
          <>
            <NavLink to="/admin/users" className="sidebar-link">
              <PeopleOutlineRounded /> Utilizatori
            </NavLink>
            <NavLink to="/admin/devices" className="sidebar-link">
              <DevicesOtherOutlined /> Toate dispozitivele
            </NavLink>
          </>
        )}
        <NavLink to="/profile" className="sidebar-link">
          <PersonOutlineRounded /> Profilul meu
        </NavLink>
      </nav>
      <div className="sidebar-bottom">
        <div className="sidebar-message">
          <EnergySavingsLeafOutlined />
          <strong>Fiecare watt contează.</strong>
          <p>Mai multă atenție pentru energia de zi cu zi.</p>
        </div>
        <div className="sidebar-profile">
          <span className="avatar">
            {user?.firstName?.[0]}
            {user?.lastName?.[0]}
          </span>
          <div>
            <strong>
              {user?.firstName} {user?.lastName}
            </strong>
            <small>
              {user?.role === 'ADMIN' ? 'Administrator' : 'Cont client'}
            </small>
          </div>
        </div>
        {error && (
          <p className="logout-error" role="alert">
            {error}
          </p>
        )}
        <button
          className="logout-button"
          onClick={handleLogout}
          disabled={busy}
          aria-label={busy ? 'Se închide sesiunea' : 'Deconectează-te'}
        >
          <LogoutRounded /> {busy ? 'Se închide sesiunea…' : 'Deconectează-te'}
        </button>
      </div>
    </aside>
  )
}
