import { Link, Navigate, useSearchParams } from 'react-router'
import AuthLayout from '../components/AuthLayout'
import { useAuth } from '../authContext'
import { googleErrorMessage } from '../googleAuth'

export default function GoogleCallbackPage() {
  const [params] = useSearchParams()
  const { status, sessionError, retry } = useAuth()
  const errorCode = params.get('error')

  if (!errorCode && status === 'authenticated')
    return <Navigate to="/" replace />

  const message = errorCode
    ? googleErrorMessage(errorCode)
    : status === 'error'
      ? sessionError
      : 'Nu am putut confirma sesiunea Google. Revino la autentificare și încearcă din nou.'

  return (
    <AuthLayout>
      <div className="auth-card google-callback-card">
        <span className="form-eyebrow">CONTUL TĂU VOLT</span>
        <h2>
          Conectare cu Google<span className="heading-dot">.</span>
        </h2>
        {!errorCode && status === 'checking' ? (
          <p className="google-status" role="status">
            <span className="spinner spinner--green" /> Se confirmă sesiunea ta…
          </p>
        ) : (
          <>
            <div className="notice notice--error" role="alert">
              {message}
            </div>
            {!errorCode && status === 'error' && (
              <button className="button button--primary" onClick={retry}>
                Încearcă din nou
              </button>
            )}
            <Link className="button button--secondary" to="/login">
              Înapoi la autentificare
            </Link>
          </>
        )}
      </div>
    </AuthLayout>
  )
}
