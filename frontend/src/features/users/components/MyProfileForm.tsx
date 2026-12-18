import { useState } from 'react'
import type { FormEvent } from 'react'
import { apiErrorMessage, apiFieldErrors } from '../../../api/errorMessages'
import { useMutation } from '../../../hooks/useMutation'
import { usersApi } from '../usersApi'
import type { ProfileFields, UserProfile } from '../types'
import { profilePayload, validateProfile } from '../validation'
import UserProfileFields from './UserProfileFields'

export default function MyProfileForm({
  profile,
  onSaved,
  onEditing,
}: {
  profile: UserProfile
  onSaved: () => void
  onEditing: () => void
}) {
  const [values, setValues] = useState(() => profilePayload(profile))
  const [errors, setErrors] = useState<Record<string, string>>({})
  const mutation = useMutation()

  function change(field: keyof ProfileFields, value: string) {
    setValues((current) => ({ ...current, [field]: value }))
    setErrors((current) => ({ ...current, [field]: '' }))
    mutation.clearError()
    onEditing()
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const validation = validateProfile(values)
    setErrors(validation)
    if (Object.keys(validation).length) {
      document.getElementById(`user-${Object.keys(validation)[0]}`)?.focus()
      return
    }
    void mutation.run(() => usersApi.updateMe(profilePayload(values)), onSaved)
  }

  return (
    <form className="device-edit-form admin-form" onSubmit={submit} noValidate>
      <h2>Date personale</h2>
      {mutation.error != null && (
        <div className="notice notice--error" role="alert">
          {apiErrorMessage(mutation.error)}
        </div>
      )}
      <fieldset disabled={mutation.busy}>
        <UserProfileFields
          values={values}
          errors={{ ...apiFieldErrors(mutation.error), ...errors }}
          onChange={change}
        />
      </fieldset>
      <div className="device-form-footer">
        <button
          type="button"
          className="button button--secondary"
          disabled={mutation.busy}
          onClick={() => {
            setValues(profilePayload(profile))
            setErrors({})
            mutation.clearError()
            onEditing()
          }}
        >
          Renunță la modificări
        </button>
        <button
          type="submit"
          className="button button--primary"
          disabled={mutation.busy}
        >
          {mutation.busy ? 'Se salvează…' : 'Salvează modificările'}
        </button>
      </div>
    </form>
  )
}
