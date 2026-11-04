import { useCallback, useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { ApiError } from '../../api/httpClient'
import { authApi, authErrorMessage, refreshSession, restoreSession } from './authApi'
import { AuthContext } from './authContext'
import type { AuthUser, LoginRequest } from './types'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [status, setStatus] = useState<'checking' | 'authenticated' | 'anonymous' | 'error'>('checking')
  const [sessionError, setSessionError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [refreshAfter, setRefreshAfter] = useState(10 * 60_000)
  const generation = useRef(0)
  const logoutInProgress = useRef(false)
  const refreshSessionInProgress = useRef<ReturnType<typeof refreshSession> | null>(null)

  const expireSession = useCallback(() => {
    generation.current += 1
    setUser(null)
    setSessionError('')
    setStatus('anonymous')
  }, [])

  useEffect(() => {
    let cancelled = false
    const current = generation.current
    restoreSession().then((profile) => {
      if (cancelled || current !== generation.current) return
      setUser(profile)
      setStatus(profile ? 'authenticated' : 'anonymous')
      setSessionError('')
    }).catch((error: unknown) => {
      if (cancelled || current !== generation.current) return
      setSessionError(authErrorMessage(error))
      setStatus('error')
    })
    return () => { cancelled = true }
  }, [attempt])

  const login = useCallback(async (credentials: LoginRequest) => {
    const session = await authApi.login(credentials)
    generation.current += 1
    setUser(session.user)
    setRefreshAfter(Math.max(1000, session.expiresIn * 800))
    setSessionError('')
    setStatus('authenticated')
  }, [])

  const logout = useCallback(async () => {
    // Wait for any in-flight refresh before revoking its replacement cookie.
    logoutInProgress.current = true
    try {
      await refreshSessionInProgress.current?.catch(() => undefined)
      await authApi.logout()
    } finally {
      logoutInProgress.current = false
    }
    generation.current += 1
    setUser(null)
    setSessionError('')
    setStatus('anonymous')
  }, [])

  useEffect(() => {
    if (status !== 'authenticated') return
    let cancelled = false
    let timer: ReturnType<typeof setTimeout>

    const renew = async () => {
      if (logoutInProgress.current) {
        timer = setTimeout(renew, 1000)
        return
      }
      const current = generation.current
      try {
        const pending = refreshSession()
        refreshSessionInProgress.current = pending
        const session = await pending
        if (cancelled || current !== generation.current) return
        setUser(session.user)
        timer = setTimeout(renew, Math.max(1000, session.expiresIn * 800))
      } catch (error) {
        if (cancelled || current !== generation.current) return
        if (error instanceof ApiError && error.status === 401) {
          setUser(null)
          setStatus('anonymous')
        } else {
          timer = setTimeout(renew, 30_000)
        }
      } finally {
        refreshSessionInProgress.current = null
      }
    }
    timer = setTimeout(renew, refreshAfter)
    return () => { cancelled = true; clearTimeout(timer) }
  }, [status, refreshAfter])

  function retry() {
    setStatus('checking')
    setAttempt((value) => value + 1)
  }

  return (
    <AuthContext.Provider value={{ user, status, sessionError, login, logout, retry, expireSession }}>
      {children}
    </AuthContext.Provider>
  )
}
