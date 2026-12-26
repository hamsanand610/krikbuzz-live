import { useState } from 'react'
import { current, type Match } from '../match/model'

type QaTurn = {
  id: number
  question: string
  answer: string
  snapshot: string
}

const suggestions = [
  'What is the score?',
  'Who is the top scorer?',
  'Highest wicket taker?',
  'Current partnership?',
  'Last six balls?',
]

export function AskPanel({ m, offline = false }: { m: Match; offline?: boolean }) {
  const [question, setQuestion] = useState('')
  const [busy, setBusy] = useState(false)
  const [turns, setTurns] = useState<QaTurn[]>([])
  const [error, setError] = useState('')

  const f = current(m)
  const snapLabel = 'Innings ' + f.innings + ' · ' + f.overs + ' ov'
  const blocked = busy || offline

  async function submitQuestion(text: string) {
    const clean = text.trim()
    if (!clean || blocked) return
    setBusy(true)
    setError('')
    try {
      const res = await fetch('/api/matches/' + m.id + '/ask', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ question: clean }),
      })
      if (res.ok) {
        const data = (await res.json()) as { answer: string }
        setTurns((prev) => [
          ...prev.slice(-9),
          { id: Date.now(), question: clean, answer: data.answer, snapshot: snapLabel },
        ])
        setQuestion('')
      } else if (res.status === 429) {
        setError('Rate limit reached. Please wait a few seconds.')
      } else {
        setError('Unable to answer right now.')
      }
    } catch {
      setError('Could not reach Ask the Match service.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="panel ask-panel" aria-label="Ask the Match AI assistant">
      <div className="panelTitle">
        <div>
          <span className="eyebrow">Grounded AI · {snapLabel}</span>
          <h2>Ask the Match</h2>
        </div>
        <span className="ai-tag">AI</span>
      </div>

      <div className="ask-chips" role="group" aria-label="Suggested match questions">
        {suggestions.map((s) => (
          <button key={s} type="button" className="ask-chip" disabled={blocked} onClick={() => void submitQuestion(s)}>
            {s}
          </button>
        ))}
      </div>

      <div className="ask-history" aria-live="polite">
        {!turns.length && !busy ? (
          <p className="empty">Ask any factual question about scores, players, partnerships, or overs.</p>
        ) : (
          turns.map((t) => (
            <div key={t.id} className="ask-turn">
              <div className="ask-q">{t.question}</div>
              <div className="ask-a">
                <p>{t.answer}</p>
                <small>Verified from stored match data · {t.snapshot}</small>
              </div>
            </div>
          ))
        )}
        {busy && (
          <div className="ask-typing" role="status">
            <span className="typing-dots" aria-hidden="true">
              <i />
              <i />
              <i />
            </span>
            Checking verified match facts…
          </div>
        )}
      </div>

      <form
        className="chat-form"
        onSubmit={(e) => {
          e.preventDefault()
          void submitQuestion(question)
        }}
      >
        <input
          aria-label="Ask a question about the match"
          maxLength={300}
          disabled={offline}
          placeholder={offline ? 'Offline — reconnect to ask' : 'Ask about score, top scorer, wickets…'}
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
        />
        <button className="sign" disabled={blocked || !question.trim()}>
          {busy ? '…' : 'Ask'}
        </button>
      </form>
      {offline && (
        <p className="empty" role="status">
          Ask the Match requires an internet connection.
        </p>
      )}
      {error && (
        <p className="pred-msg" role="alert">
          {error}
        </p>
      )}
    </section>
  )
}
