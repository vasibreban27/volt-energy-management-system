import { ApiError } from './httpClient'
import { refreshSession } from '../features/auth/authApi'

export async function authenticatedRequest<T>(
  operation: () => Promise<T>,
): Promise<T> {
  try {
    return await operation()
  } catch (error) {
    if (!(error instanceof ApiError) || error.status !== 401) throw error
    await refreshSession()
    return operation()
  }
}
