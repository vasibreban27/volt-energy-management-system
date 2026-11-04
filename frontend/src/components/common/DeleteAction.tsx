import { useEffect, useId, useRef, useState } from 'react'
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded'
import { useMutation } from '../../hooks/useMutation'
import { apiErrorMessage } from '../../api/errorMessages'

export default function DeleteAction({
  label,
  title,
  description,
  onConfirm,
  onDeleted,
  disabled = false,
}: {
  label: string
  title: string
  description: string
  onConfirm: () => Promise<unknown>
  onDeleted: () => void
  disabled?: boolean
}) {
  const [open, setOpen] = useState(false)
  const dialog = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const mutation = useMutation()

  useEffect(() => {
    if (open) dialog.current?.showModal()
  }, [open])

  function confirm() {
    void mutation.run(onConfirm, () => {
      setOpen(false)
      onDeleted()
    })
  }

  return (
    <>
      <button
        type="button"
        className="button button--danger-outline"
        disabled={disabled}
        onClick={() => {
          mutation.clearError()
          setOpen(true)
        }}
      >
        <DeleteOutlineRounded /> {label}
      </button>
      {open && (
        <dialog
          className="admin-dialog"
          ref={dialog}
          aria-labelledby={titleId}
          onClose={() => setOpen(false)}
          onCancel={(event) => {
            if (mutation.busy) event.preventDefault()
          }}
        >
          <span className="admin-danger-icon">
            <DeleteOutlineRounded />
          </span>
          <h2 id={titleId}>{title}</h2>
          <p>{description}</p>
          {mutation.error != null && (
            <div className="notice notice--error" role="alert">
              {apiErrorMessage(mutation.error)}
            </div>
          )}
          <div className="admin-dialog-actions">
            <button
              type="button"
              className="button button--secondary"
              autoFocus
              disabled={mutation.busy}
              onClick={() => dialog.current?.close()}
            >
              Renunță
            </button>
            <button
              type="button"
              className="button button--danger"
              disabled={mutation.busy}
              onClick={confirm}
            >
              {mutation.busy ? 'Se procesează…' : 'Confirmă'}
            </button>
          </div>
        </dialog>
      )}
    </>
  )
}
