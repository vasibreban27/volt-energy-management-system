import { BrowserRouter } from 'react-router'
import { AuthProvider } from './features/auth/AuthProvider'
import AppRoutes from './routes/AppRoutes'
import './styles.css'
import './features/devices/devices.css'
import './features/consumption/consumption.css'
import './styles/admin.css'

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <AppRoutes />
      </AuthProvider>
    </BrowserRouter>
  )
}
