/** The in-app path to open after sign-in: the page that required it, or the home page. */
export function redirectTarget(state: unknown): string {
  const from = (state as { from?: { pathname?: unknown; search?: unknown } } | null)?.from
  if (!from || typeof from.pathname !== 'string') return '/'
  // Only same-app paths; never a protocol-relative or absolute URL.
  if (!from.pathname.startsWith('/') || from.pathname.startsWith('//') || from.pathname === '/login') return '/'
  return from.pathname + (typeof from.search === 'string' ? from.search : '')
}
