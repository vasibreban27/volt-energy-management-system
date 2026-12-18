import { useAuth } from '../../features/auth/authContext'
import { Link, useLocation } from 'react-router'
import AlertsPanel from '../../features/alerts/AlertsPanel'

interface Breadcrumb {
  title: string
  parent?: { path: string; label: string }
}

function getBreadcrumb(pathname: string, admin: boolean): Breadcrumb {
  const sections = [
    { path: '/admin/users', label: 'Utilizatori' },
    { path: '/admin/devices', label: 'Dispozitive' },
  ]
  const section = sections.find(
    (item) => pathname === item.path || pathname.startsWith(`${item.path}/`),
  )
  if (section) {
    if (pathname === section.path) return { title: section.label }
    if (pathname.endsWith('/new')) return { title: 'Adăugare', parent: section }
    if (pathname.endsWith('/edit')) return { title: 'Editare', parent: section }
    return { title: 'Detalii', parent: section }
  }
  if (pathname === '/profile') return { title: 'Profilul meu' }
  if (pathname === '/consumption') return { title: 'Istoric consum' }
  if (pathname === '/support') return { title: 'Suport' }
  if (pathname === '/chat') return { title: admin ? 'Chat clienți' : 'Chat administrator' }
  if (pathname === '/devices') return { title: 'Dispozitivele mele' }
  if (pathname.startsWith('/devices/'))
    return {
      title: pathname.endsWith('/edit')
        ? 'Editare dispozitiv'
        : 'Detalii dispozitiv',
      parent: { path: '/devices', label: 'Dispozitive' },
    }
  return { title: 'Privire de ansamblu' }
}

export default function Header() {
  const { user } = useAuth()
  const { pathname } = useLocation()
  const admin = user?.role === 'ADMIN'
  const { title, parent } = getBreadcrumb(pathname, admin)
  return (
    <header className="app-header">
      <nav className="header-breadcrumbs" aria-label="Poziție în aplicație">
        <Link className="breadcrumb" to="/">
          {admin ? 'Administrare' : 'Spațiul meu'}
        </Link>
        <span className="breadcrumb-separator" aria-hidden="true">/</span>
        {parent && (
          <>
            <Link className="breadcrumb" to={parent.path}>
              {parent.label}
            </Link>
            <span className="breadcrumb-separator" aria-hidden="true">/</span>
          </>
        )}
        <span aria-current="page">{title}</span>
      </nav>
      <div className="header-user">
        <AlertsPanel />
        <Link
          to="/profile"
          className="header-profile-link"
          aria-label="Deschide profilul meu"
        >
          <span className="avatar" aria-hidden="true">
            {user?.firstName?.[0]}
            {user?.lastName?.[0]}
          </span>
          <span className="header-user-name">
            {user?.firstName} {user?.lastName}
          </span>
        </Link>
      </div>
    </header>
  )
}
