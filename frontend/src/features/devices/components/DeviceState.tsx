import DevicesOtherOutlined from '@mui/icons-material/DevicesOtherOutlined'
import ErrorOutlineRounded from '@mui/icons-material/ErrorOutlineRounded'
import RefreshRounded from '@mui/icons-material/RefreshRounded'
import { Link } from 'react-router'
import { deviceErrorMessage } from '../errors'

export default function DeviceState({
  loading = false,
  error,
  retry,
  back = false,
}: {
  loading?: boolean
  error?: unknown
  retry?: () => void
  back?: boolean
}) {
  return (
    <div className="device-state" aria-busy={loading}>
      <span className="device-state-icon">
        {loading ? <DevicesOtherOutlined /> : <ErrorOutlineRounded />}
      </span>
      <h2>
        {loading
          ? 'Se încarcă dispozitivele…'
          : 'Nu am putut încărca dispozitivele'}
      </h2>
      {loading ? (
        <p role="status">
          <span className="spinner spinner--green" /> Pregătim informațiile
          pentru tine.
        </p>
      ) : (
        <p role="alert">{deviceErrorMessage(error)}</p>
      )}
      {!loading && (
        <div className="device-state-actions">
          {retry && (
            <button className="button button--primary" onClick={retry}>
              <RefreshRounded /> Încearcă din nou
            </button>
          )}
          {back && (
            <Link className="button button--secondary" to="/devices">
              Înapoi la dispozitive
            </Link>
          )}
        </div>
      )}
    </div>
  )
}
