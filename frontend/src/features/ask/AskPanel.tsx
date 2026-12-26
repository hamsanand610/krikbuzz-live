import { useState } from 'react'
import { current, type Match } from '../match/model'
import { useVoiceAsk } from './useVoiceAsk'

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
  const voice = useVoiceAsk((transcript) => setQuestion(transcript), offline)

  async function submitQuestion(text: string) {
    const clean = text.trim()
    if (!clean || blocked) return
    if (voice.listening) voice.stopListening(false)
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
                <div className="ask-a-row">
                  <p>{t.answer}</p>
                  {voice.ttsSupported && (
                    <button
                      type="button"
                      className={'voice-tts' + (voice.speakingId === t.id ? ' speaking' : '')}
                      aria-label={voice.speakingId === t.id ? 'Stop speaking answer' : 'Read answer aloud'}
                      onClick={() => voice.toggleSpeak(t.id, t.answer)}
                    >
                      <svg viewBox="0 0 24 24" aria-hidden="true">
                        <path
                          d={
                            voice.speakingId === t.id
                              ? 'M6 6h12v12H6z'
                              : 'M11 5L6 9H2v6h4l5 4V5zm4.5 3.5a5 5 0 0 1 0 7m2.8-9.8a9 9 0 0 1 0 12.6'
                          }
                        />
                      </svg>
                    </button>
                  )}
                </div>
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
        className="chat-form ask-form"
        onSubmit={(e) => {
          e.preventDefault()
          void submitQuestion(question)
        }}
      >
        <input
          aria-label="Ask a question about the match"
          maxLength={300}
          disabled={offline}
          placeholder={
            offline
              ? 'Offline — reconnect to ask'
              : voice.listening
                ? 'Listening… speak your question'
                : 'Ask about score, top scorer, wickets…'
          }
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
        />
        <button
          type="button"
          className={'voice-mic' + (voice.listening ? ' listening' : '')}
          disabled={offline || !voice.supported}
          aria-pressed={voice.listening}
          aria-label={
            !voice.supported
              ? 'Voice input not supported in this browser'
              : voice.listening
                ? 'Stop listening'
                : 'Speak your question'
          }
          title={
            !voice.supported
              ? 'Voice input not supported in this browser'
              : 'Speak your question (' + voice.lang + ')'
          }
          onClick={() => (voice.listening ? voice.stopListening(false) : voice.startListening())}
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path d="M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3zm7 10a7 7 0 0 1-14 0m7 7v3m-4 0h8" />
          </svg>
        </button>
        <button className="sign" disabled={blocked || !question.trim()}>
          {busy ? '…' : 'Ask'}
        </button>
      </form>
      {voice.listening && (
        <div className="voice-bar" role="status">
          <span className="voice-wave" aria-hidden="true">
            <i />
            <i />
            <i />
          </span>
          <span>Listening ({voice.lang}) · Edit transcript before asking</span>
          <button type="button" onClick={() => voice.stopListening(true)}>
            Cancel
          </button>
        </div>
      )}
      {voice.supported && (
        <p className="voice-privacy">
          Browser speech recognition may use your browser provider; audio is never uploaded to Krikbuzz.
        </p>
      )}
      {offline && (
        <p className="empty" role="status">
          Ask the Match requires an internet connection.
        </p>
      )}
      {(error || voice.voiceError) && (
        <p className="pred-msg" role="alert">
          {error || voice.voiceError}
        </p>
      )}
    </section>
  )
}
