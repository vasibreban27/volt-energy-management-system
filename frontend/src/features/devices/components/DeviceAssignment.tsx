import { useState } from 'react'
import LinkRounded from '@mui/icons-material/LinkRounded'
import { devicesApi } from '../devicesApi'
import { apiErrorMessage } from '../../../api/errorMessages'
import type { Device } from '../types'
import { useMutation } from '../../../hooks/useMutation'
import UserPicker from '../../users/components/UserPicker'
import AssignedUser from '../../users/components/AssignedUser'
import DeleteAction from '../../../components/common/DeleteAction'

export default function DeviceAssignment({
  device,
  onChanged,
  onEditing,
}: {
  device: Device
  onChanged: () => void
  onEditing: () => void
}) {
  const [userId, setUserId] = useState(device.userId || '')
  const mutation = useMutation()

  return (
    <section
      className="admin-panel admin-assignment"
      aria-labelledby="assignment-heading"
    >
      <span className="device-icon">
        <LinkRounded />
      </span>
      <h2 id="assignment-heading">Asociere cu un utilizator</h2>
      <div className="admin-current-owner">
        <small>Asociere curentă</small>
        {device.userId ? (
          <AssignedUser userId={device.userId} />
        ) : (
          <strong>Dispozitiv neasociat</strong>
        )}
      </div>
      <p className="admin-muted">
        Selectează utilizatorul căruia îi revine acest dispozitiv. O nouă
        asociere o înlocuiește pe cea curentă.
      </p>
      <UserPicker
        value={userId}
        onChange={(id) => {
          setUserId(id)
          mutation.clearError()
          onEditing()
        }}
        disabled={mutation.busy}
      />
      {mutation.error != null && (
        <div className="notice notice--error" role="alert">
          {apiErrorMessage(mutation.error)}
        </div>
      )}
      <button
        type="button"
        className="button button--primary"
        disabled={!userId || userId === device.userId || mutation.busy}
        onClick={() => {
          onEditing()
          void mutation.run(
            () => devicesApi.assign(device.id, userId),
            onChanged,
          )
        }}
      >
        {mutation.busy ? 'Se asociază…' : 'Salvează asocierea'}
      </button>
      {device.userId && (
        <DeleteAction
          disabled={mutation.busy}
          label="Elimină asocierea"
          title="Elimini asocierea dispozitivului?"
          description="Dispozitivul rămâne în sistem și nu va mai fi asociat acestui utilizator."
          onConfirm={() => {
            onEditing()
            return devicesApi.unassign(device.id)
          }}
          onDeleted={onChanged}
        />
      )}
    </section>
  )
}
