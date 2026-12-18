import { ApiError } from './httpClient'

export function apiErrorMessage(error: unknown) {
  if (!(error instanceof ApiError))
    return 'A apărut o eroare neașteptată. Încearcă din nou.'
  if (error.status === 0 || error.status === 502) return error.message
  if (error.status === 401) return 'Sesiunea a expirat. Autentifică-te din nou.'
  if (error.status === 403)
    return 'Nu ai permisiunea de a efectua această operație.'
  if (error.status === 404)
    return 'Înregistrarea nu a fost găsită. Este posibil să fi fost ștearsă.'
  if (error.status === 400)
    return 'Verifică datele introduse și încearcă din nou.'
  if (error.status === 409) {
    if (error.message === 'Email is already in use.' || error.fields.email)
      return 'Adresa de email este deja folosită de alt utilizator.'
    if (
      error.message === 'Username is already in use.' ||
      error.fields.username
    )
      return 'Numele de utilizator este deja folosit.'
    return 'Operația intră în conflict cu datele existente. Reîncarcă informațiile și încearcă din nou.'
  }
  if (error.status === 504)
    return 'Serverul nu a răspuns la timp. Încearcă din nou.'
  return 'Serviciul este momentan indisponibil. Încearcă din nou mai târziu.'
}

export function apiFieldErrors(error: unknown): Record<string, string> {
  if (!(error instanceof ApiError)) return {}
  if (error.status === 409) {
    if (error.message === 'Email is already in use.' || error.fields.email)
      return { email: 'Această adresă de email este deja folosită.' }
    if (
      error.message === 'Username is already in use.' ||
      error.fields.username
    )
      return { username: 'Acest nume de utilizator este deja folosit.' }
  }
  const labels: Record<string, string> = {
    username: 'Verifică numele de utilizator.',
    firstName: 'Verifică prenumele.',
    lastName: 'Verifică numele.',
    email: 'Introdu o adresă de email validă.',
    role: 'Selectează un rol valid.',
    password:
      'Folosește o parolă de cel puțin 8 caractere și maximum 72 de octeți.',
    name: 'Verifică numele dispozitivului.',
    address: 'Adresa poate avea maximum 255 de caractere.',
    description: 'Descrierea poate avea maximum 1.000 de caractere.',
    maxConsumption:
      'Introdu o valoare pozitivă, cu maximum 9 cifre întregi și 3 zecimale.',
    userId: 'Selectează un utilizator valid.',
  }
  const errors: Record<string, string> = {}
  for (const [field, message] of Object.entries(labels)) {
    if (Object.hasOwn(error.fields, field)) errors[field] = message
  }
  return errors
}
