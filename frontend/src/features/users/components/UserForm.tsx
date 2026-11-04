import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import FormField from '../../../components/FormField'
import UserProfileFields from './UserProfileFields'
import { usersApi } from '../usersApi'
import { apiErrorMessage, apiFieldErrors } from '../../../api/errorMessages'
import { emptyUser, userPayload, validateUser } from '../validation'
import type { UserFields, UserProfile } from '../types'
import { useMutation } from '../../../hooks/useMutation'
import { useAuth } from '../../auth/authContext'
import { validatePassword } from '../../auth/validation'

export default function UserForm({
  profile,
  onSaved,
}: {
  profile?: UserProfile
  onSaved: (profile: UserProfile) => void
}) {
  const navigate = useNavigate()
  const { user } = useAuth()
  const [values, setValues] = useState<UserFields>(() =>
    profile ? userPayload(profile) : { ...emptyUser },
  )
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const mutation = useMutation()
  const fieldErrors = { ...apiFieldErrors(mutation.error), ...errors }

  function change(field: keyof UserFields, value: string) {
    setValues((current) => ({ ...current, [field]: value }))
    setErrors((current) => ({ ...current, [field]: '' }))
    mutation.clearError()
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const validation = {
      ...validateUser(values),
      ...(!profile ? validatePassword(password, confirmPassword) : {}),
    }
    setErrors(validation)
    if (Object.keys(validation).length) {
      document.getElementById(`user-${Object.keys(validation)[0]}`)?.focus()
      return
    }
    const payload = userPayload(values)
    void mutation.run(
      () =>
        profile
          ? usersApi.update(profile.id, payload)
          : usersApi.create({ ...payload, password }),
      onSaved,
    )
  }

  return (
    <form className="device-edit-form admin-form" onSubmit={submit} noValidate>
      <h2>{profile ? 'Editează profilul' : 'Cont nou'}</h2>
      {!profile && (
        <p className="admin-info">
          Utilizatorul se va putea autentifica folosind numele de utilizator și
          parola stabilite aici.
        </p>
      )}
      {mutation.error != null && (
        <div className="notice notice--error" role="alert">
          {apiErrorMessage(mutation.error)}
        </div>
      )}
      <fieldset disabled={mutation.busy}>
        <UserProfileFields
          values={values}
          errors={fieldErrors}
          onChange={change}
        />
        {!profile && (
          <div className="form-row">
            <FormField
              id="user-password"
              label="Parolă"
              name="password"
              type="password"
              value={password}
              onChange={(event) => {
                setPassword(event.target.value)
                setErrors((current) => ({
                  ...current,
                  password: '',
                  confirmPassword: '',
                }))
                mutation.clearError()
              }}
              autoComplete="new-password"
              minLength={8}
              maxLength={72}
              required
              error={fieldErrors.password}
            />
            <FormField
              id="user-confirmPassword"
              label="Confirmă parola"
              name="confirmPassword"
              type="password"
              value={confirmPassword}
              onChange={(event) => {
                setConfirmPassword(event.target.value)
                setErrors((current) => ({ ...current, confirmPassword: '' }))
              }}
              autoComplete="new-password"
              maxLength={72}
              required
              error={fieldErrors.confirmPassword}
            />
          </div>
        )}
        <label className="form-field admin-select-field">
          Rol
          <select
            id="user-role"
            name="role"
            value={values.role}
            onChange={(event) => change('role', event.target.value)}
            required
            aria-invalid={Boolean(fieldErrors.role)}
            aria-describedby={fieldErrors.role ? 'user-role-error' : undefined}
          >
            <option value="CLIENT">Client</option>
            <option value="ADMIN">Administrator</option>
          </select>
        </label>
        {fieldErrors.role && (
          <p
            id="user-role-error"
            className="field-description field-description--error"
          >
            {fieldErrors.role}
          </p>
        )}
        {profile?.id === user?.id && values.role !== user?.role && (
          <p className="admin-info">
            Schimbarea propriului rol poate restrânge accesul la administrare.
          </p>
        )}
      </fieldset>
      <div className="device-form-footer">
        <button
          type="button"
          className="button button--secondary"
          disabled={mutation.busy}
          onClick={() =>
            navigate(profile ? `/admin/users/${profile.id}` : '/admin/users')
          }
        >
          Renunță
        </button>
        <button
          className="button button--primary"
          type="submit"
          disabled={mutation.busy}
        >
          {mutation.busy
            ? 'Se salvează…'
            : profile
              ? 'Salvează modificările'
              : 'Creează contul'}
        </button>
      </div>
    </form>
  )
}
