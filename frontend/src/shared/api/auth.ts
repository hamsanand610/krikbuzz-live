export type User = Readonly<{ id: string; name: string; email: string; role: 'FAN' | 'ADMIN' }>
type Session = { token: string; user: User }
type Credentials = { email: string; password: string }

export function createAuth() {
  let session: Session | undefined
  let revision = 0
  let expiry: ReturnType<typeof setTimeout> | undefined
  const listeners = new Set<(user?: User) => void>()

  function update(next?: Session) {
    clearTimeout(expiry)
    session = next
    // UI expiry only. The server independently verifies all signed claims.
    const payload = next?.token.split('.')[1]
    if (payload) {
      const { exp } = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/')))
      expiry = setTimeout(() => update(), Math.max(0, exp * 1000 - Date.now()))
    }
    for (const listener of listeners) listener(session?.user)
  }

  async function authenticate(action: 'signup' | 'login', input: Credentials) {
    const version = ++revision
    const response = await fetch('/api/auth/' + action, {
      method: 'POST',
      credentials: 'omit',
      redirect: 'error',
      cache: 'no-store',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(input),
    })
    if (!response.ok) throw new Error('Authentication failed (' + response.status + ')')
    const next: Session = await response.json()
    if (version !== revision) throw new Error('Authentication cancelled')
    update(next)
    return next.user
  }

  return {
    signup: (input: Credentials & { name: string }) => authenticate('signup', input),
    login: (input: Credentials) => authenticate('login', input),
    get user() {
      return session?.user
    },
    subscribe(listener: (user?: User) => void) {
      listeners.add(listener)
      listener(session?.user)
      return () => listeners.delete(listener)
    },
    async request(path: string, init: RequestInit = {}) {
      if (
        !session ||
        !path.startsWith('/api/') ||
        new URL(path, location.origin).origin !== location.origin
      ) {
        throw new Error('Invalid authenticated request')
      }
      const current = session
      const headers = new Headers(init.headers)
      headers.set('Authorization', 'Bearer ' + current.token)
      const response = await fetch(path, {
        ...init,
        headers,
        credentials: 'omit',
        redirect: 'error',
        cache: 'no-store',
      })
      if (response.status === 401 && current === session) update()
      return response
    },
    async logout() {
      ++revision
      const current = session
      update()
      if (!current) return
      const response = await fetch('/api/auth/logout', {
        method: 'POST',
        credentials: 'omit',
        redirect: 'error',
        headers: { Authorization: 'Bearer ' + current.token },
      })
      if (!response.ok && response.status !== 401) throw new Error('Server logout unconfirmed')
    },
  }
}
