import { ApiError, get, post } from '../../api/httpClient'
import type { AuthResponse, AuthUser, LoginRequest, RegisterRequest } from './types'

let refreshRequest: Promise<AuthResponse> | null = null
let restoreRequest: Promise<AuthUser | null> | null = null

export function refreshSession() {
  // Refresh tokens rotate, and the server treats reuse of a rotated token as theft and ends the
  // session. One refresh at a time per tab, and the Web Locks API serializes tabs: a tab that waits
  // sends the refresh cookie the previous tab just received.
  if (!refreshRequest) {
    const refresh = () => post<AuthResponse>('/api/auth/refresh')
    const locked = typeof navigator !== 'undefined' && navigator.locks
      ? navigator.locks.request('volt-session-refresh', refresh)
      : refresh()
    refreshRequest = locked.finally(() => {
      refreshRequest = null
    })
  }
  return refreshRequest
}

export function restoreSession() {
  if (!restoreRequest) {
    restoreRequest = get<AuthUser>('/api/auth/me')
      .catch(async (error: unknown) => {
        if (!(error instanceof ApiError) || error.status !== 401) throw error
        try {
          return (await refreshSession()).user
        } catch (refreshError) {
          if (refreshError instanceof ApiError && refreshError.status === 401) return null
          throw refreshError
        }
      })
      .finally(() => { restoreRequest = null })
  }
  return restoreRequest
}

export const authApi = {
  login: (credentials: LoginRequest) => post<AuthResponse>('/api/auth/login', credentials),
  register: (profile: RegisterRequest) => post<AuthUser>('/api/auth/register', profile),
  logout: () => post<void>('/api/auth/logout'),
}

export function authErrorMessage(error: unknown, action: 'login' | 'register' | 'session' = 'session') {
  if (!(error instanceof ApiError)) return 'A apărut o eroare neașteptată. Încearcă din nou.'
  if (error.status === 0 || error.status === 502) return error.message
  if (error.status === 401) return action === 'login'
    ? 'Numele de utilizator sau parola este incorectă.'
    : 'Sesiunea a expirat. Autentifică-te din nou.'
  if (error.status === 409) {
    if (error.fields.email || error.message === 'Email is already in use.') return 'Adresa de email este deja folosită. Folosește alt email sau autentifică-te în contul existent.'
    if (error.fields.username || error.message === 'Username is already in use.') return 'Numele de utilizator este deja folosit. Alege alt nume de utilizator.'
    return 'Numele de utilizator sau adresa de email este deja folosită.'
  }
  if (error.status === 403) return 'Cererea nu a putut fi validată. Încearcă din nou.'
  if (error.status === 400) return 'Verifică datele introduse și încearcă din nou.'
  if (error.status === 429) return 'Prea multe încercări. Așteaptă puțin și încearcă din nou.'
  if (error.status === 504) return 'Serverul nu a răspuns la timp. Încearcă din nou în câteva momente.'
  return 'Serviciul este momentan indisponibil. Încearcă din nou mai târziu.'
}

export function registrationFieldErrors(error: ApiError): Record<string, string> {
  if (error.status === 409) {
    if (error.fields.email || error.message === 'Email is already in use.') return { email: 'Această adresă de email este deja folosită.' }
    if (error.fields.username || error.message === 'Username is already in use.') return { username: 'Acest nume de utilizator este deja folosit.' }
  }
  return Object.fromEntries(Object.keys(error.fields).map((key) => [key, 'Verifică valoarea introdusă.']))
}
