import FormField from '../../../components/FormField'
import type { DeviceFormValues } from '../validation'

interface Props {
  values: DeviceFormValues
  errors: Record<string, string>
  disabled: boolean
  /** Clients see the administrator-defined threshold but cannot change it. */
  thresholdLocked?: boolean
  onChange: (name: keyof DeviceFormValues, value: string) => void
}

export default function DeviceFields({
  values,
  errors,
  disabled,
  thresholdLocked = false,
  onChange: change,
}: Props) {
  return (
    <fieldset disabled={disabled}>
      <FormField
        id="device-name"
        name="name"
        label="Nume dispozitiv"
        value={values.name}
        onChange={(event) => change('name', event.target.value)}
        maxLength={100}
        required
        error={errors.name}
        placeholder="ex. Contor electric"
      />
      <FormField
        id="device-address"
        name="address"
        label="Adresă"
        value={values.address}
        onChange={(event) => change('address', event.target.value)}
        maxLength={255}
        error={errors.address}
        placeholder="Locația dispozitivului (opțional)"
      />
      <div
        className={`form-field${errors.description ? ' form-field--error' : ''}`}
      >
        <label htmlFor="device-description">
          Descriere <span className="device-optional">(opțional)</span>
        </label>
        <textarea
          id="device-description"
          name="description"
          value={values.description}
          onChange={(event) => change('description', event.target.value)}
          maxLength={1000}
          rows={4}
          placeholder="Adaugă câteva detalii despre dispozitiv…"
          aria-invalid={Boolean(errors.description)}
          aria-describedby="device-description-hint"
        />
        <span
          id="device-description-hint"
          className={`field-description${errors.description ? ' field-description--error' : ''}`}
        >
          {errors.description ||
            `${values.description.length.toLocaleString('ro-RO')} / 1.000 de caractere`}
        </span>
      </div>
      <FormField
        id="device-maxConsumption"
        name="maxConsumption"
        label="Consum maxim pe oră (kWh)"
        inputMode="decimal"
        value={values.maxConsumption}
        onChange={(event) => change('maxConsumption', event.target.value)}
        required
        readOnly={thresholdLocked}
        error={errors.maxConsumption}
        hint={
          thresholdLocked
            ? 'Pragul este stabilit de administrator și nu poate fi modificat aici.'
            : 'Pragul de energie pentru o oră. Valoare pozitivă, cu maximum 3 zecimale.'
        }
      />
    </fieldset>
  )
}
