import { useCallback, useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { ApiError } from '../../api/httpClient'
import { authApi, authErrorMessage, refreshSession, restoreSession } from './authApi'
import { AuthContext } from './authContext'
import type { AuthUser, LoginRequest } from './types'

// Session cookies are shared by every tab of a browser profile, so the last
// login or logout applies to all of them. Tabs announce the signed-in user and
// any tab showing a different user reloads, instead of keeping a stale UI
// (for example the admin menu while the cookie already belongs to a client).
const SESSION_CHANNEL = 'volt-auth-session'
const FOCUS_CHECK_INTERVAL_MS = 3000

function openSessionChannel() {
  return typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(SESSION_CHANNEL)
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [status, setStatus] = useState<'checking' | 'authenticated' | 'anonymous' | 'error'>('checking')
  const [sessionError, setSessionError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [refreshAfter, setRefreshAfter] = useState(10 * 60_000)
  const generation = useRef(0)
  const logoutInProgress = useRef(false)
  const refreshSessionInProgress = useRef<ReturnType<typeof refreshSession> | null>(null)
  const currentUserId = useRef<string | null>(null)
  const sessionKnown = useRef(false)
  const sessionChannel = useRef<BroadcastChannel | null>(null)

  useEffect(() => {
    currentUserId.current = user?.id ?? null
  }, [user])

  const announceSession = useCallback((userId: string | null) => {
    sessionChannel.current?.postMessage({ userId })
  }, [])

  useEffect(() => {
    const channel = openSessionChannel()
    sessionChannel.current = channel
    let lastCheck = 0

    const follow = (userId: string | null) => {
      if (!sessionKnown.current || logoutInProgress.current) return
      if (userId !== currentUserId.current) window.location.assign('/')
    }
    const onMessage = (event: MessageEvent<{ userId?: unknown }>) => {
      const userId = event.data?.userId
      follow(typeof userId === 'string' ? userId : null)
    }
    const onFocus = () => {
      if (document.visibilityState !== 'visible' || !sessionKnown.current) return
      if (Date.now() - lastCheck < FOCUS_CHECK_INTERVAL_MS) return
      lastCheck = Date.now()
      restoreSession().then((profile) => follow(profile?.id ?? null)).catch(() => undefined)
    }

    channel?.addEventListener('message', onMessage)
    window.addEventListener('focus', onFocus)
    document.addEventListener('visibilitychange', onFocus)
    return () => {
      channel?.removeEventListener('message', onMessage)
      channel?.close()
      sessionChannel.current = null
      window.removeEventListener('focus', onFocus)
      document.removeEventListener('visibilitychange', onFocus)
    }
  }, [])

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
      currentUserId.current = profile?.id ?? null
      sessionKnown.current = true
      announceSession(currentUserId.current)
    }).catch((error: unknown) => {
      if (cancelled || current !== generation.current) return
      setSessionError(authErrorMessage(error))
      setStatus('error')
    })
    return () => { cancelled = true }
  }, [attempt, announceSession])

  const login = useCallback(async (credentials: LoginRequest) => {
    const session = await authApi.login(credentials)
    generation.current += 1
    setUser(session.user)
    setRefreshAfter(Math.max(1000, session.expiresIn * 800))
    setSessionError('')
    setStatus('authenticated')
    currentUserId.current = session.user.id
    sessionKnown.current = true
    announceSession(session.user.id)
  }, [announceSession])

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
    currentUserId.current = null
    announceSession(null)
  }, [announceSession])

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
        if (session.user.id !== currentUserId.current) {
          // Another tab signed in as someone else; the refreshed cookie is theirs.
          window.location.assign('/')
          return
        }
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
