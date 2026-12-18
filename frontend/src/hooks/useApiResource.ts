import { useEffect, useState } from 'react'
import { ApiError } from '../api/httpClient'
import { useAuth } from '../features/auth/authContext'

type Resource<T> =
  | { key: string; status: 'success'; data: T }
  | { key: string; status: 'error'; error: unknown }

export function useApiResource<T>(
  key: string,
  loader: (signal: AbortSignal) => Promise<T>,
) {
  const [result, setResult] = useState<Resource<T> | null>(null)
  const { expireSession } = useAuth()

  useEffect(() => {
    const controller = new AbortController()
    loader(controller.signal)
      .then((data) => {
        if (!controller.signal.aborted)
          setResult({ key, status: 'success', data })
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        if (error instanceof ApiError && error.status === 401) expireSession()
        setResult({ key, status: 'error', error })
      })
    return () => controller.abort()
  }, [key, loader, expireSession])

  return result?.key === key ? result : { status: 'loading' as const }
}
