import { useEffect, useRef, useState, type ReactNode } from 'react'
import { createAuth, type User } from '../../shared/api/auth'
import { short } from '../match/model'

export const auth = createAuth()
export function Dialog({
  children,
  close,
  title,
}: {
  children: ReactNode
  close: () => void
  title: string
}) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const el = ref.current!
    el.showModal()
    return () => el.close()
  }, [])
  return (
    <dialog
      ref={ref}
      aria-label={title}
      onCancel={close}
      onClick={(e) => {
        if (e.target === ref.current) close()
      }}
    >
      <div className="body">
        <button className="close" aria-label="Close" onClick={close}>
          ×
        </button>
        {children}
      </div>
    </dialog>
  )
}

export function Account() {
  const [user, setUser] = useState<User>(),
    [open, setOpen] = useState(false),
    [signup, setSignup] = useState(false)
  const [show, setShow] = useState(false),
    [busy, setBusy] = useState(false),
    [error, setError] = useState('')
  useEffect(() => {
    const stop = auth.subscribe(setUser)
    return () => {
      stop()
    }
  }, [])
  function close() {
    setOpen(false)
    setShow(false)
    setError('')
    setSignup(false)
  }
  const title = user ? 'My account' : signup ? 'Create account' : 'Sign in'
  return (
    <>
      <button className="sign" onClick={() => setOpen(true)} aria-label={title}>
        {user ? short(user.name).slice(0, 2) : 'Sign in'}
      </button>
      {open && (
        <Dialog title={title} close={close}>
          <div className="picture" />
          <h2>{title}</h2>
          {user ? (
            <>
              <p>
                {user.name} · {user.email}
              </p>
              <button
                className="sign"
                onClick={async () => {
                  try {
                    await auth.logout()
                    close()
                  } catch {
                    setError('Signed out here. Server logout could not be confirmed.')
                  }
                }}
              >
                Sign out
              </button>
            </>
          ) : (
            <form
              onSubmit={async (e) => {
                e.preventDefault()
                const data = new FormData(e.currentTarget)
                const email = String(data.get('email')),
                  password = String(data.get('password'))
                if (new TextEncoder().encode(password).length > 72) {
                  setError('Password exceeds 72 UTF-8 bytes.')
                  return
                }
                setBusy(true)
                setError('')
                try {
                  if (signup) await auth.signup({ name: String(data.get('name')), email, password })
                  else await auth.login({ email, password })
                  close()
                } catch (err) {
                  const msg = String(err)
                  setError(
                    msg.includes('429')
                      ? 'Too many attempts. Try again in a minute.'
                      : msg.includes('409')
                        ? 'Email unavailable. Try signing in.'
                        : msg.includes('401')
                          ? 'Incorrect email or password.'
                          : msg.includes('400')
                            ? 'Please check your details.'
                            : 'Unable to connect. Please retry.',
                  )
                } finally {
                  setBusy(false)
                }
              }}
            >
              {signup && (
                <label>
                  Name
                  <input required name="name" maxLength={80} autoComplete="name" />
                </label>
              )}
              <label>
                Email
                <input required type="email" name="email" maxLength={254} autoComplete="email" />
              </label>
              <label>
                Password
                <input
                  name="password"
                  required
                  type={show ? 'text' : 'password'}
                  minLength={signup ? 12 : 1}
                  maxLength={72}
                  autoComplete={signup ? 'new-password' : 'current-password'}
                />
              </label>
              {signup && <small>At least 12 characters, up to 72 UTF-8 bytes.</small>}
              <button type="button" onClick={() => setShow(!show)}>
                {show ? 'Hide' : 'Show'} password
              </button>
              <button className="sign" disabled={busy}>
                {busy ? 'Please wait…' : title}
              </button>
              <button
                type="button"
                disabled={busy}
                onClick={() => {
                  setSignup(!signup)
                  setError('')
                  setShow(false)
                }}
              >
                {signup ? 'Already registered? Sign in' : 'New here? Create account'}
              </button>
            </form>
          )}
          {error && (
            <p role="alert" className="out">
              {error}
            </p>
          )}
        </Dialog>
      )}
    </>
  )
}
