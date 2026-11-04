import { useState } from 'react'
import type { InputHTMLAttributes, ReactNode } from 'react'
import VisibilityOutlined from '@mui/icons-material/VisibilityOutlined'
import VisibilityOffOutlined from '@mui/icons-material/VisibilityOffOutlined'

interface Props extends InputHTMLAttributes<HTMLInputElement> {
  label: string
  icon?: ReactNode
  error?: string
  hint?: string
}

export default function FormField({ label, icon, error, hint, type, id, ...props }: Props) {
  const [visible, setVisible] = useState(false)
  const password = type === 'password'
  const descriptionId = `${id}-description`

  return (
    <div className={`form-field${error ? ' form-field--error' : ''}`}>
      <label htmlFor={id}>{label}</label>
      <div className="input-wrap">
        {icon && <span className="input-icon">{icon}</span>}
        <input
          {...props}
          id={id}
          type={password && visible ? 'text' : type}
          aria-invalid={Boolean(error)}
          aria-describedby={error || hint ? descriptionId : undefined}
          className={`${icon ? 'with-icon' : ''}${password ? ' with-toggle' : ''}`}
        />
        {password && (
          <button type="button" className="password-toggle" aria-label={visible ? `Ascunde ${label.toLowerCase()}` : `Arată ${label.toLowerCase()}`} aria-pressed={visible} onClick={() => setVisible(!visible)}>
            {visible ? <VisibilityOffOutlined /> : <VisibilityOutlined />}
          </button>
        )}
      </div>
      {(error || hint) && <span id={descriptionId} className={`field-description${error ? ' field-description--error' : ''}`}>{error || hint}</span>}
    </div>
  )
}
