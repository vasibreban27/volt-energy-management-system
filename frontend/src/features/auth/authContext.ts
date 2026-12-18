import { createContext, useContext } from 'react'
import type { AuthUser, LoginRequest } from './types'

interface AuthContextValue {
  user: AuthUser | null
  status: 'checking' | 'authenticated' | 'anonymous' | 'error'
  sessionError: string
  login: (credentials: LoginRequest) => Promise<void>
  logout: () => Promise<void>
  retry: () => void
  expireSession: () => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
