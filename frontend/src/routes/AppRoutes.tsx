import { Navigate, Outlet, Route, Routes } from 'react-router'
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
import AdminUsersPage from '../features/users/pages/AdminUsersPage'
import AdminUserFormPage from '../features/users/pages/AdminUserFormPage'
import AdminUserDetailPage from '../features/users/pages/AdminUserDetailPage'
import AdminDevicesPage from '../features/devices/pages/AdminDevicesPage'
import AdminDeviceFormPage from '../features/devices/pages/AdminDeviceFormPage'
import AdminDeviceDetailPage from '../features/devices/pages/AdminDeviceDetailPage'
import SupportPage from '../features/support/SupportPage'
import LiveChatPage from '../features/support/LiveChatPage'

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
  if (status === 'checking') return <SessionStatus />
  if (status === 'authenticated') return <Navigate to="/" replace />
  return children
}

function ProtectedRoute() {
  const { status } = useAuth()
  if (status === 'checking' || status === 'error') return <SessionStatus />
  if (status === 'anonymous') return <Navigate to="/login" replace />
  return <AppLayout />
}

function AdminRoute() {
  const { user } = useAuth()
  return user?.role === 'ADMIN' ? <Outlet /> : <Navigate to="/" replace />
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
        <Route path="support" element={<SupportPage />} />
        <Route path="chat" element={<LiveChatPage />} />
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
