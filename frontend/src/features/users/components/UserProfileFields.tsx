import FormField from '../../../components/FormField'
import type { ProfileFields } from '../types'

export default function UserProfileFields({
  values,
  errors,
  onChange: change,
}: {
  values: ProfileFields
  errors: Record<string, string>
  onChange: (field: keyof ProfileFields, value: string) => void
}) {
  return (
    <>
      <div className="form-row">
        <FormField
          id="user-firstName"
          label="Prenume"
          name="firstName"
          value={values.firstName}
          onChange={(event) => change('firstName', event.target.value)}
          maxLength={100}
          autoComplete="given-name"
          required
          error={errors.firstName}
        />
        <FormField
          id="user-lastName"
          label="Nume"
          name="lastName"
          value={values.lastName}
          onChange={(event) => change('lastName', event.target.value)}
          maxLength={100}
          autoComplete="family-name"
          required
          error={errors.lastName}
        />
      </div>
      <FormField
        id="user-username"
        label="Nume de utilizator"
        name="username"
        value={values.username}
        onChange={(event) => change('username', event.target.value)}
        minLength={3}
        maxLength={50}
        autoComplete="off"
        required
        error={errors.username}
      />
      <FormField
        id="user-email"
        label="Adresă de email"
        name="email"
        type="email"
        value={values.email}
        onChange={(event) => change('email', event.target.value)}
        maxLength={255}
        autoComplete="email"
        required
        error={errors.email}
      />
    </>
  )
}
