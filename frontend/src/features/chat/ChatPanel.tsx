import { useEffect, useState } from 'react'
import type { ChatEvent } from '../../shared/api/matchStream'
import type { User } from '../../shared/api/auth'
import { auth } from '../authentication/Account'

export function ChatPanel({ matchId, messages }: { matchId: string; messages: ChatEvent[] }) {
  const [user, setUser] = useState<User>()
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    const stop = auth.subscribe(setUser)
    return () => {
      stop()
    }
  }, [])

  async function send(e: React.FormEvent) {
    e.preventDefault()
    const clean = text.trim()
    if (!clean || busy) return
    setBusy(true)
    setError('')
    try {
      const res = await auth.request('/api/matches/' + matchId + '/chat', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ text: clean }),
      })
      if (res.status === 201) {
        setText('')
      } else if (res.status === 422) {
        setError('Message blocked by moderation policy.')
      } else if (res.status === 503) {
        setError('Moderation unavailable. Message not sent.')
      } else if (res.status === 429) {
        setError('Slow down — max 5 messages per 10 seconds.')
      } else {
        setError('Could not send message.')
      }
    } catch {
      setError('Sign in to join fan chat.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="panel chat-panel">
      <div className="panelTitle">
        <div>
          <span className="eyebrow">Moderated · 5 / 10s</span>
          <h2>Fan Chat</h2>
        </div>
        <span className="schedule-pill">{messages.length}</span>
      </div>

      <div className="chat-feed" aria-live="polite">
        {!messages.length ? (
          <p className="empty">No fan messages yet. Start the conversation.</p>
        ) : (
          messages.slice(-20).map((m) => (
            <div key={m.id} className="chat-item">
              <b>{m.name}</b>
              <span>{m.text}</span>
            </div>
          ))
        )}
      </div>

      {user ? (
        <form className="chat-form" onSubmit={(e) => void send(e)}>
          <input
            aria-label="Fan chat message"
            maxLength={500}
            placeholder="Say something about the match…"
            value={text}
            onChange={(e) => setText(e.target.value)}
          />
          <button className="sign" disabled={busy || !text.trim()}>
            {busy ? '…' : 'Send'}
          </button>
        </form>
      ) : (
        <p className="empty">Sign in to post in live fan chat.</p>
      )}
      {error && (
        <p className="pred-msg" role="alert">
          {error}
        </p>
      )}
    </section>
  )
}
