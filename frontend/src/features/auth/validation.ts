import type { RegisterRequest } from './types'

export type FieldErrors = Record<string, string>

export function validateRegistration(
  values: RegisterRequest & { confirmPassword: string },
): FieldErrors {
  const errors: FieldErrors = {}
  if (!values.firstName.trim()) errors.firstName = 'Introdu prenumele.'
  if (!values.lastName.trim()) errors.lastName = 'Introdu numele de familie.'
  if (values.firstName.trim().length > 100)
    errors.firstName = 'Folosește cel mult 100 de caractere.'
  if (values.lastName.trim().length > 100)
    errors.lastName = 'Folosește cel mult 100 de caractere.'
  if (values.username.trim().length < 3 || values.username.trim().length > 50)
    errors.username = 'Folosește între 3 și 50 de caractere.'
  if (
    !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.email.trim()) ||
    values.email.trim().length > 255
  )
    errors.email = 'Introdu o adresă de email validă.'
  return {
    ...errors,
    ...validatePassword(values.password, values.confirmPassword),
  }
}

export function validatePassword(
  password: string,
  confirmPassword: string,
): FieldErrors {
  const errors: FieldErrors = {}
  if (password.trim().length === 0 || password.length < 8)
    errors.password = 'Parola trebuie să aibă cel puțin 8 caractere.'
  if (new TextEncoder().encode(password).length > 72)
    errors.password = 'Parola este prea lungă (maximum 72 de octeți).'
  if (!confirmPassword) errors.confirmPassword = 'Confirmă parola.'
  else if (password !== confirmPassword)
    errors.confirmPassword = 'Parolele nu coincid.'
  return errors
}
