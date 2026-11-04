import type { ProfileFields, UserFields } from './types'

export const emptyUser: UserFields = {
  username: '',
  firstName: '',
  lastName: '',
  email: '',
  role: 'CLIENT',
}

export function profilePayload(values: ProfileFields): ProfileFields {
  return {
    username: values.username.trim(),
    firstName: values.firstName.trim(),
    lastName: values.lastName.trim(),
    email: values.email.trim(),
  }
}

export function validateProfile(values: ProfileFields): Record<string, string> {
  const errors: Record<string, string> = {}
  const data = profilePayload(values)
  if (data.username.length < 3 || data.username.length > 50)
    errors.username = 'Folosește între 3 și 50 de caractere.'
  if (!data.firstName || data.firstName.length > 100)
    errors.firstName = 'Introdu un prenume de maximum 100 de caractere.'
  if (!data.lastName || data.lastName.length > 100)
    errors.lastName = 'Introdu un nume de maximum 100 de caractere.'
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(data.email) || data.email.length > 255)
    errors.email = 'Introdu o adresă de email validă.'
  return errors
}

export function userPayload(values: UserFields): UserFields {
  return { ...profilePayload(values), role: values.role }
}

export function validateUser(values: UserFields): Record<string, string> {
  const errors = validateProfile(values)
  if (values.role !== 'ADMIN' && values.role !== 'CLIENT')
    errors.role = 'Selectează un rol valid.'
  return errors
}
