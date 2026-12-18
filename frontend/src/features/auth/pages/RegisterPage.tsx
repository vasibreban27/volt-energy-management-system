import { useState } from 'react'
import type { ChangeEvent, FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'
import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import AlternateEmailRounded from '@mui/icons-material/AlternateEmailRounded'
import PersonOutlineRounded from '@mui/icons-material/PersonOutlineRounded'
import LockOutlined from '@mui/icons-material/LockOutlined'
import { ApiError } from '../../../api/httpClient'
import AuthLayout from '../components/AuthLayout'
import FormField from '../../../components/FormField'
import GoogleAuthButton from '../components/GoogleAuthButton'
import { authApi, authErrorMessage, registrationFieldErrors } from '../authApi'
import { validateRegistration } from '../validation'
import type { FieldErrors } from '../validation'

const initialValues = {
  firstName: '',
  lastName: '',
  username: '',
  email: '',
  password: '',
  confirmPassword: '',
}

export default function RegisterPage() {
  const navigate = useNavigate()
  const [values, setValues] = useState(initialValues)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  function field(name: keyof typeof initialValues) {
    return {
      name,
      id: name,
      value: values[name],
      error: errors[name],
      required: true,
      onChange: (event: ChangeEvent<HTMLInputElement>) => {
        setValues({ ...values, [name]: event.target.value })
        setErrors({ ...errors, [name]: '' })
      },
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    const nextErrors = validateRegistration(values)
    setErrors(nextErrors)
    setError('')
    if (Object.keys(nextErrors).length) {
      document.getElementById(Object.keys(nextErrors)[0])?.focus()
      return
    }
    setBusy(true)
    try {
      await authApi.register({
        firstName: values.firstName.trim(),
        lastName: values.lastName.trim(),
        username: values.username.trim(),
        email: values.email.trim(),
        password: values.password,
      })
      navigate('/login', {
        replace: true,
        state: { registeredUsername: values.username.trim() },
      })
    } catch (cause) {
      setError(authErrorMessage(cause, 'register'))
      if (cause instanceof ApiError) {
        setErrors(registrationFieldErrors(cause))
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout register>
      <div className="auth-card auth-card--register">
        <Link className="back-link" to="/login">
          <ArrowBackRounded /> Înapoi la autentificare
        </Link>
        <h2>
          Un început mai verde<span className="heading-dot">.</span>
        </h2>
        <p className="form-subtitle">
          Creează-ți contul. Energia ta merită mai multă atenție.
        </p>
        <GoogleAuthButton disabled={busy} />
        <div className="form-divider google-divider">
          <span>sau completează datele tale</span>
        </div>
        <form onSubmit={handleSubmit} noValidate>
          {error && (
            <div className="notice notice--error" role="alert">
              {error}
            </div>
          )}
          <fieldset disabled={busy}>
            <div className="form-row">
              <FormField
                {...field('firstName')}
                label="Prenume"
                placeholder="ex. Andrei"
                autoComplete="given-name"
                maxLength={100}
              />
              <FormField
                {...field('lastName')}
                label="Nume"
                placeholder="ex. Popescu"
                autoComplete="family-name"
                maxLength={100}
              />
            </div>
            <FormField
              {...field('username')}
              label="Nume de utilizator"
              placeholder="Alege un nume de utilizator"
              autoComplete="username"
              minLength={3}
              maxLength={50}
              icon={<PersonOutlineRounded />}
            />
            <FormField
              {...field('email')}
              label="Adresă de email"
              placeholder="nume@exemplu.ro"
              type="email"
              autoComplete="email"
              maxLength={255}
              icon={<AlternateEmailRounded />}
            />
            <div className="form-row">
              <FormField
                {...field('password')}
                label="Parolă"
                placeholder="Minimum 8 caractere"
                type="password"
                autoComplete="new-password"
                minLength={8}
                maxLength={72}
                icon={<LockOutlined />}
              />
              <FormField
                {...field('confirmPassword')}
                label="Confirmă parola"
                placeholder="Repetă parola"
                type="password"
                autoComplete="new-password"
                maxLength={72}
              />
            </div>
            <p className="password-hint">
              Folosește o parolă de cel puțin 8 caractere.
            </p>
            <button
              className="button button--primary auth-submit"
              type="submit"
              disabled={busy}
            >
              {busy ? (
                <>
                  <span className="spinner" /> Se creează contul…
                </>
              ) : (
                <>
                  Creează contul <ArrowForwardRounded />
                </>
              )}
            </button>
          </fieldset>
        </form>
        <p className="register-login">
          Ai deja un cont? <Link to="/login">Autentifică-te</Link>
        </p>
      </div>
    </AuthLayout>
  )
}
