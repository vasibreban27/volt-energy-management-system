import { BrowserRouter } from 'react-router'
import { AuthProvider } from './features/auth/AuthProvider'
import ErrorBoundary from './components/ErrorBoundary'
import AppRoutes from './routes/AppRoutes'
import './styles.css'
import './features/devices/devices.css'
import './features/consumption/consumption.css'
import './styles/admin.css'

export default function App() {
  return (
    <ErrorBoundary>
      <BrowserRouter>
        <AuthProvider>
          <AppRoutes />
        </AuthProvider>
      </BrowserRouter>
    </ErrorBoundary>
  )
}
