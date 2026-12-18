import Google from '@mui/icons-material/Google'
import { googleAuthorizationUrl } from '../googleAuth'

export default function GoogleAuthButton({
  disabled = false,
}: {
  disabled?: boolean
}) {
  return (
    <a
      className="button button--secondary google-auth-button"
      href={googleAuthorizationUrl()}
      aria-disabled={disabled}
      onClick={(event) => {
        if (disabled) event.preventDefault()
      }}
    >
      <Google /> Continuă cu Google
    </a>
  )
}
