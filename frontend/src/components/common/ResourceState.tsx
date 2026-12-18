import ErrorOutlineRounded from '@mui/icons-material/ErrorOutlineRounded'
import InboxOutlined from '@mui/icons-material/InboxOutlined'
import { apiErrorMessage } from '../../api/errorMessages'

export default function ResourceState({
  loading = false,
  error,
  empty,
  retry,
}: {
  loading?: boolean
  error?: unknown
  empty?: string
  retry?: () => void
}) {
  return (
    <section className="device-state" aria-busy={loading}>
      <span className="device-state-icon">
        {error ? <ErrorOutlineRounded /> : <InboxOutlined />}
      </span>
      <h2>
        {loading
          ? 'Se încarcă informațiile…'
          : empty || 'Informațiile nu sunt disponibile'}
      </h2>
      {loading && (
        <p role="status">
          <span className="spinner spinner--green" /> Pregătim datele pentru
          tine.
        </p>
      )}
      {error != null && <p role="alert">{apiErrorMessage(error)}</p>}
      {!loading && retry && (
        <button
          className="button button--secondary admin-state-retry"
          onClick={retry}
        >
          Încearcă din nou
        </button>
      )}
    </section>
  )
}
