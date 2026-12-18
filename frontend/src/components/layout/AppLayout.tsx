import { Outlet } from 'react-router'
import Header from './Header'
import Sidebar from './Sidebar'

export default function AppLayout() {
  return (
    <div className="app-layout">
      <Sidebar />
      <div className="app-body">
        <Header />
        <main className="dashboard-main"><Outlet /></main>
        <footer className="dashboard-footer">© {new Date().getFullYear()} Volt. Energie gestionată cu grijă.</footer>
      </div>
    </div>
  )
}
