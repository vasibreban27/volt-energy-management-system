import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import SaveOutlined from '@mui/icons-material/SaveOutlined'
import { ApiError } from '../../../api/httpClient'
import DeviceFields from './DeviceFields'
import { useAuth } from '../../auth/authContext'
import { devicesApi } from '../devicesApi'
import { deviceErrorMessage } from '../errors'
import { deviceFormValues, devicePayload, validateDevice } from '../validation'
import type { DeviceFormValues } from '../validation'
import type { Device } from '../types'

export default function DeviceEditForm({ device }: { device: Device }) {
  const { user, expireSession } = useAuth()
  const navigate = useNavigate()
  const [values, setValues] = useState(() => deviceFormValues(device))
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [unavailable, setUnavailable] = useState(false)
  const mounted = useRef(false)
  useEffect(() => {
    mounted.current = true
    return () => {
      mounted.current = false
    }
  }, [])

  function change(name: keyof DeviceFormValues, value: string) {
    setValues((current) => ({ ...current, [name]: value }))
    setErrors((current) => ({ ...current, [name]: '' }))
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy || unavailable) return
    const validation = validateDevice(values)
    setErrors(validation)
    setError('')
    if (Object.keys(validation).length) {
      document.getElementById(`device-${Object.keys(validation)[0]}`)?.focus()
      return
    }
    setBusy(true)
    try {
      await devicesApi.updateMine(device.id, user!.id, devicePayload(values))
      if (mounted.current)
        navigate(`/devices/${device.id}`, {
          replace: true,
          state: { deviceUpdated: true },
        })
    } catch (cause) {
      if (!mounted.current) return
      if (cause instanceof ApiError && cause.status === 401) {
        expireSession()
        return
      }
      setError(deviceErrorMessage(cause))
      if (cause instanceof ApiError) {
        if (cause.status === 404) setUnavailable(true)
        const messages: Record<string, string> = {
          name: 'Verifică numele dispozitivului.',
          description: 'Verifică descrierea (maximum 1.000 de caractere).',
          address: 'Verifică adresa (maximum 255 de caractere).',
          maxConsumption:
            'Introdu o valoare pozitivă, cu cel mult 9 cifre întregi și 3 zecimale.',
        }
        setErrors(
          Object.fromEntries(
            Object.keys(cause.fields)
              .filter((key) => Object.hasOwn(messages, key))
              .map((key) => [key, messages[key]]),
          ),
        )
      }
    } finally {
      if (mounted.current) setBusy(false)
    }
  }

  return (
    <form className="device-edit-form" onSubmit={submit} noValidate>
      <div className="device-form-heading">
        <span className="device-icon">
          <SaveOutlined />
        </span>
        <div>
          <h2>Detaliile dispozitivului</h2>
          <p>Actualizează informațiile care te ajută să îl identifici.</p>
        </div>
      </div>
      {error && (
        <div className="notice notice--error" role="alert">
          {error}
        </div>
      )}
      <DeviceFields
        values={values}
        errors={errors}
        disabled={busy || unavailable}
        thresholdLocked
        onChange={change}
      />
      <div className="device-form-footer">
        <button
          type="button"
          className="button button--secondary"
          onClick={() => navigate(`/devices/${device.id}`)}
          disabled={busy}
        >
          Renunță
        </button>
        <button
          type="submit"
          className="button button--primary"
          disabled={busy || unavailable}
        >
          {busy ? (
            <>
              <span className="spinner" /> Se salvează…
            </>
          ) : (
            <>
              <SaveOutlined /> Salvează modificările
            </>
          )}
        </button>
      </div>
    </form>
  )
}
