import { useEffect, useRef, useState } from 'react'
import { ApiError } from '../api/httpClient'
import { useAuth } from '../features/auth/authContext'

export function useMutation() {
  const { expireSession } = useAuth()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const mounted = useRef(false)
  const pending = useRef(false)

  useEffect(() => {
    mounted.current = true
    return () => {
      mounted.current = false
    }
  }, [])

  async function run<T>(
    operation: () => Promise<T>,
    onSuccess: (value: T) => void,
  ) {
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError(null)
    try {
      const value = await operation()
      if (mounted.current) onSuccess(value)
    } catch (cause) {
      if (!mounted.current) return
      if (cause instanceof ApiError && cause.status === 401) expireSession()
      else setError(cause)
    } finally {
      pending.current = false
      if (mounted.current) setBusy(false)
    }
  }

  return { busy, error, run, clearError: () => setError(null) }
}
