export default function Username({ username }: { username: string }) {
  return (
    <span className="username-text" title={`@${username}`}>
      @{username}
    </span>
  )
}
