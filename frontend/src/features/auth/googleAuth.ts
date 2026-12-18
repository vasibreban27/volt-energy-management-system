export function googleAuthorizationUrl() {
  // Keep the existing :8083 Google callback registration in local development.
  // Production may use a same-origin gateway or an explicitly configured API host.
  const origin = import.meta.env.VITE_GOOGLE_AUTH_BASE_URL
    || (import.meta.env.DEV ? 'http://localhost:8083' : import.meta.env.VITE_API_BASE_URL || window.location.origin)
  const url = new URL('/oauth2/authorization/google', origin)
  url.searchParams.set('flow', 'web')
  return url.toString()
}

const googleErrors: Record<string, string> = {
  email_conflict: 'Există deja un cont cu această adresă de email. Autentifică-te folosind metoda inițială. Conturile nu se asociază automat cu Google.',
  service_unavailable: 'Serviciul de autentificare este momentan indisponibil. Încearcă din nou mai târziu.',
  service_timeout: 'Serverul nu a răspuns la timp. Reia autentificarea cu Google în câteva momente.',
  email_not_verified: 'Google trebuie să confirme adresa ta de email înainte de autentificare.',
  profile_incomplete: 'Contul Google trebuie să conțină o adresă de email validă, prenume și nume.',
  authentication_failed: 'Autentificarea cu Google a fost anulată sau nu a reușit. Încearcă din nou.',
}

export function googleErrorMessage(error: string) {
  return Object.hasOwn(googleErrors, error) ? googleErrors[error] : googleErrors.authentication_failed
}
