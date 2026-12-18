import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'
import PersonOutlineRounded from '@mui/icons-material/PersonOutlineRounded'
import LockOutlined from '@mui/icons-material/LockOutlined'
import CheckCircleOutlineRounded from '@mui/icons-material/CheckCircleOutlineRounded'
import AuthLayout from '../components/AuthLayout'
import FormField from '../../../components/FormField'
import GoogleAuthButton from '../components/GoogleAuthButton'
import { useAuth } from '../authContext'
import { authErrorMessage } from '../authApi'
import { redirectTarget } from '../../../routes/redirect'
import type { FieldErrors } from '../validation'

export default function LoginPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const { login } = useAuth()
  const registeredUsername =
    typeof location.state?.registeredUsername === 'string'
      ? location.state.registeredUsername
      : ''
  const [username, setUsername] = useState(registeredUsername)
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<FieldErrors>({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    const nextErrors: FieldErrors = {}
    if (!username.trim()) nextErrors.username = 'Introdu numele de utilizator.'
    if (!password.trim()) nextErrors.password = 'Introdu parola.'
    setErrors(nextErrors)
    setError('')
    if (Object.keys(nextErrors).length) {
      document.getElementById(Object.keys(nextErrors)[0])?.focus()
      return
    }
    setBusy(true)
    try {
      await login({ username: username.trim(), password })
      navigate(redirectTarget(location.state), { replace: true })
    } catch (cause) {
      setError(authErrorMessage(cause, 'login'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout>
      <div className="auth-card">
        <span className="form-eyebrow">SPAȚIUL TĂU DE ENERGIE</span>
        <h2>
          Bine ai revenit<span className="heading-dot">.</span>
        </h2>
        <p className="form-subtitle">
          Conectează-te și preia controlul energiei tale.
        </p>
        {registeredUsername && (
          <div className="notice notice--success" role="status">
            <CheckCircleOutlineRounded />
            <span>Contul tău a fost creat. Acum te poți autentifica.</span>
          </div>
        )}
        <form onSubmit={handleSubmit} noValidate>
          {error && (
            <div className="notice notice--error" role="alert">
              {error}
            </div>
          )}
          <fieldset disabled={busy}>
            <FormField
              id="username"
              name="username"
              label="Nume de utilizator"
              placeholder="Numele tău de utilizator"
              autoComplete="username"
              maxLength={50}
              required
              icon={<PersonOutlineRounded />}
              value={username}
              onChange={(event) => {
                setUsername(event.target.value)
                setErrors({ ...errors, username: '' })
              }}
              error={errors.username}
            />
            <FormField
              id="password"
              name="password"
              label="Parolă"
              placeholder="Introdu parola"
              type="password"
              autoComplete="current-password"
              maxLength={72}
              required
              icon={<LockOutlined />}
              value={password}
              onChange={(event) => {
                setPassword(event.target.value)
                setErrors({ ...errors, password: '' })
              }}
              error={errors.password}
            />
            <button
              className="button button--primary auth-submit"
              type="submit"
              disabled={busy}
            >
              {busy ? (
                <>
                  <span className="spinner" /> Se verifică…
                </>
              ) : (
                <>
                  Autentifică-te <ArrowForwardRounded />
                </>
              )}
            </button>
          </fieldset>
        </form>
        <div className="form-divider google-divider">
          <span>sau continuă cu</span>
        </div>
        <GoogleAuthButton disabled={busy} />
        <div className="form-divider">
          <span>Nou în comunitatea Volt?</span>
        </div>
        <Link className="button button--secondary" to="/register">
          Creează un cont <ArrowForwardRounded />
        </Link>
        <p className="form-footnote">
          Un consum mai conștient începe cu un singur pas.
        </p>
      </div>
    </AuthLayout>
  )
}
