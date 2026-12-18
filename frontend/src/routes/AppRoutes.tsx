import { lazy, Suspense } from 'react'
import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router'
import type { ReactNode } from 'react'
import Brand from '../components/Brand'
import AppLayout from '../components/layout/AppLayout'
import { useAuth } from '../features/auth/authContext'
import HomePage from '../pages/HomePage'
import MyProfilePage from '../features/users/pages/MyProfilePage'
import LoginPage from '../features/auth/pages/LoginPage'
import RegisterPage from '../features/auth/pages/RegisterPage'
import GoogleCallbackPage from '../features/auth/pages/GoogleCallbackPage'
import DevicesPage from '../features/devices/pages/DevicesPage'
import ConsumptionPage from '../features/consumption/pages/ConsumptionPage'
import DeviceDetailPage from '../features/devices/pages/DeviceDetailPage'
import DeviceEditPage from '../features/devices/pages/DeviceEditPage'
import { redirectTarget } from './redirect'

// Administrator and support screens load on first use, so clients do not download them up front.
const AdminUsersPage = lazy(() => import('../features/users/pages/AdminUsersPage'))
const AdminUserFormPage = lazy(() => import('../features/users/pages/AdminUserFormPage'))
const AdminUserDetailPage = lazy(() => import('../features/users/pages/AdminUserDetailPage'))
const AdminDevicesPage = lazy(() => import('../features/devices/pages/AdminDevicesPage'))
const AdminDeviceFormPage = lazy(() => import('../features/devices/pages/AdminDeviceFormPage'))
const AdminDeviceDetailPage = lazy(() => import('../features/devices/pages/AdminDeviceDetailPage'))
const SupportPage = lazy(() => import('../features/support/SupportPage'))
const LiveChatPage = lazy(() => import('../features/support/LiveChatPage'))

function PageLoading() {
  return (
    <p className="page-loading" role="status">
      <span className="spinner spinner--green" /> Se încarcă…
    </p>
  )
}

function LazyOutlet() {
  return (
    <Suspense fallback={<PageLoading />}>
      <Outlet />
    </Suspense>
  )
}

function SessionStatus() {
  const { status, sessionError, retry } = useAuth()
  return (
    <main className="session-screen">
      <Brand />
      {status === 'checking' ? (
        <p role="status">
          <span className="spinner spinner--green" /> Se verifică sesiunea…
        </p>
      ) : (
        <div className="session-error">
          <h1>Conexiunea are nevoie de un moment.</h1>
          <p role="alert">{sessionError}</p>
          <button className="button button--primary" onClick={retry}>
            Încearcă din nou
          </button>
          <a className="text-link" href="/login">
            Mergi la autentificare
          </a>
        </div>
      )}
    </main>
  )
}

function PublicOnly({ children }: { children: ReactNode }) {
  const { status } = useAuth()
  const location = useLocation()
  if (status === 'checking') return <SessionStatus />
  if (status === 'authenticated') return <Navigate to={redirectTarget(location.state)} replace />
  return children
}

function ProtectedRoute() {
  const { status } = useAuth()
  const location = useLocation()
  if (status === 'checking' || status === 'error') return <SessionStatus />
  // Remember the requested page (for example a link from an alert) to return to it after sign-in.
  if (status === 'anonymous') return <Navigate to="/login" replace state={{ from: location }} />
  return <AppLayout />
}

function AdminRoute() {
  const { user } = useAuth()
  return user?.role === 'ADMIN' ? <LazyOutlet /> : <Navigate to="/" replace />
}

export default function AppRoutes() {
  return (
    <Routes>
      <Route
        path="/login"
        element={
          <PublicOnly>
            <LoginPage />
          </PublicOnly>
        }
      />
      <Route
        path="/register"
        element={
          <PublicOnly>
            <RegisterPage />
          </PublicOnly>
        }
      />
      <Route path="/auth/google/callback" element={<GoogleCallbackPage />} />
      <Route element={<ProtectedRoute />}>
        <Route index element={<HomePage />} />
        <Route path="profile" element={<MyProfilePage />} />
        <Route path="devices" element={<DevicesPage />} />
        <Route path="consumption" element={<ConsumptionPage />} />
        <Route element={<LazyOutlet />}>
          <Route path="support" element={<SupportPage />} />
          <Route path="chat" element={<LiveChatPage />} />
        </Route>
        <Route path="devices/:deviceId" element={<DeviceDetailPage />} />
        <Route path="devices/:deviceId/edit" element={<DeviceEditPage />} />
        <Route element={<AdminRoute />}>
          <Route path="admin/users" element={<AdminUsersPage />} />
          <Route path="admin/users/new" element={<AdminUserFormPage />} />
          <Route path="admin/users/:userId" element={<AdminUserDetailPage />} />
          <Route
            path="admin/users/:userId/edit"
            element={<AdminUserFormPage />}
          />
          <Route path="admin/devices" element={<AdminDevicesPage />} />
          <Route path="admin/devices/new" element={<AdminDeviceFormPage />} />
          <Route
            path="admin/devices/:deviceId"
            element={<AdminDeviceDetailPage />}
          />
          <Route
            path="admin/devices/:deviceId/edit"
            element={<AdminDeviceFormPage />}
          />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
