import { ApiError } from '../../api/httpClient'

export function deviceErrorMessage(error: unknown) {
  if (!(error instanceof ApiError))
    return 'A apărut o eroare neașteptată. Încearcă din nou.'
  if (error.status === 0 || error.status === 502) return error.message
  if (error.status === 401) return 'Sesiunea a expirat. Autentifică-te din nou.'
  if (error.status === 403)
    return 'Nu ai permisiunea de a efectua această operație.'
  if (error.status === 404)
    return 'Dispozitivul nu a fost găsit sau nu mai este asociat contului tău.'
  if (error.status === 400)
    return 'Verifică datele introduse și încearcă din nou.'
  if (error.status === 409)
    return 'Modificările nu pot fi salvate deoarece datele dispozitivului sunt în conflict. Reîncarcă pagina și încearcă din nou.'
  if (error.status === 504)
    return 'Serverul nu a răspuns la timp. Încearcă din nou în câteva momente.'
  return 'Dispozitivele nu sunt disponibile momentan. Încearcă din nou mai târziu.'
}
