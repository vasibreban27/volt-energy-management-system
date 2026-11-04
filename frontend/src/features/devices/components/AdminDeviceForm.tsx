import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import DeviceFields from './DeviceFields'
import { devicesApi } from '../devicesApi'
import { apiErrorMessage, apiFieldErrors } from '../../../api/errorMessages'
import { deviceFormValues, devicePayload, validateDevice } from '../validation'
import type { DeviceFormValues } from '../validation'
import type { Device } from '../types'
import { useMutation } from '../../../hooks/useMutation'

export default function AdminDeviceForm({
  device,
  onSaved,
}: {
  device?: Device
  onSaved: (device: Device) => void
}) {
  const navigate = useNavigate()
  const [values, setValues] = useState<DeviceFormValues>(() =>
    device
      ? deviceFormValues(device)
      : { name: '', description: '', address: '', maxConsumption: '' },
  )
  const [errors, setErrors] = useState<Record<string, string>>({})
  const mutation = useMutation()

  function change(field: keyof DeviceFormValues, value: string) {
    setValues((current) => ({ ...current, [field]: value }))
    setErrors((current) => ({ ...current, [field]: '' }))
    mutation.clearError()
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const validation = validateDevice(values)
    setErrors(validation)
    if (Object.keys(validation).length) {
      document.getElementById(`device-${Object.keys(validation)[0]}`)?.focus()
      return
    }
    const payload = devicePayload(values)
    void mutation.run(
      () =>
        device
          ? devicesApi.update(device.id, payload)
          : devicesApi.create(payload),
      onSaved,
    )
  }

  return (
    <form className="device-edit-form admin-form" onSubmit={submit} noValidate>
      <h2>{device ? 'Detaliile dispozitivului' : 'Dispozitiv nou'}</h2>
      {!device && (
        <p className="admin-info">
          Dispozitivul este creat neasociat. Poți alege utilizatorul după
          salvare.
        </p>
      )}
      {mutation.error != null && (
        <div className="notice notice--error" role="alert">
          {apiErrorMessage(mutation.error)}
        </div>
      )}
      <DeviceFields
        values={values}
        errors={{ ...apiFieldErrors(mutation.error), ...errors }}
        disabled={mutation.busy}
        onChange={change}
      />
      <div className="device-form-footer">
        <button
          type="button"
          className="button button--secondary"
          disabled={mutation.busy}
          onClick={() =>
            navigate(device ? `/admin/devices/${device.id}` : '/admin/devices')
          }
        >
          Renunță
        </button>
        <button
          type="submit"
          className="button button--primary"
          disabled={mutation.busy}
        >
          {mutation.busy
            ? 'Se salvează…'
            : device
              ? 'Salvează modificările'
              : 'Creează dispozitivul'}
        </button>
      </div>
    </form>
  )
}
