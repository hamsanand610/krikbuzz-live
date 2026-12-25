import { useEffect, useState } from 'react'
import { auth } from '../authentication/Account'
import type { User } from '../../shared/api/auth'
import { current, type Match } from '../match/model'

type LeaderboardEntry = {
  rank: number
  name: string
  points: number
  predictions: number
  exactHits: number
}

type MyPrediction = {
  id: string
  innings: number
  over: number
  bucket: '0-5' | '6-10' | '11+'
  actualRuns: number | null
  points: number | null
}

const buckets: ('0-5' | '6-10' | '11+')[] = ['0-5', '6-10', '11+']

export function PredictionsPanel({ m }: { m: Match }) {
  const [user, setUser] = useState<User>()
  const [board, setBoard] = useState<LeaderboardEntry[]>([])
  const [mine, setMine] = useState<MyPrediction[]>([])
  const [busy, setBusy] = useState(false)
  const [msg, setMsg] = useState('')

  const f = current(m)
  const nextOver = Math.floor(f.legalBalls / 6) + 2
  const canPredict = !f.complete && nextOver <= m.overs
  const existing = mine.find((p) => p.innings === f.innings && p.over === nextOver)

  async function refreshLeaderboard() {
    try {
      const res = await fetch('/api/matches/' + m.id + '/leaderboard', { cache: 'no-store' })
      if (res.ok) {
        const data = (await res.json()) as { leaderboard: LeaderboardEntry[] }
        setBoard(data.leaderboard)
      }
    } catch {
      /* keep prior leaderboard on transient error */
    }
  }

  async function refreshMine() {
    const owner = auth.user
    if (!owner) {
      setMine([])
      return
    }
    try {
      const res = await auth.request('/api/matches/' + m.id + '/predictions/mine')
      if (res.ok) {
        const data = (await res.json()) as { predictions: MyPrediction[] }
        if (owner === auth.user) setMine(data.predictions)
      }
    } catch {
      /* ignore transient fetch failure */
    }
  }

  useEffect(() => {
    const stop = auth.subscribe((u) => {
      setUser(u)
      setMine([])
      setMsg('')
      void refreshMine()
    })
    return () => {
      stop()
    }
  }, [m.id, m.cycle])

  useEffect(() => {
    void refreshLeaderboard()
    if (auth.user) void refreshMine()
  }, [m.id, m.cycle, Math.floor(f.legalBalls / 6), f.innings, f.complete])

  async function submit(bucket: '0-5' | '6-10' | '11+') {
    setBusy(true)
    setMsg('')
    try {
      const res = await auth.request('/api/matches/' + m.id + '/predictions', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ innings: f.innings, over: nextOver, bucket }),
      })
      if (res.status === 201) {
        setMsg('Locked in ' + bucket + ' runs for Over ' + nextOver)
        await Promise.all([refreshMine(), refreshLeaderboard()])
      } else {
        const err = (await res.json().catch(() => ({}))) as { error?: string }
        setMsg(
          err.error === 'over_locked'
            ? 'Over ' + nextOver + ' already started.'
            : err.error === 'already_predicted'
              ? 'Already predicted for Over ' + nextOver + '.'
              : 'Could not save prediction.',
        )
      }
    } catch {
      setMsg('Sign in to submit predictions.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="panel predictions">
      <div className="panelTitle">
        <div>
          <span className="eyebrow">Free fan game · 10 / 3 pts</span>
          <h2>Over Predictor</h2>
        </div>
        {canPredict && <span className="schedule-pill">Over {nextOver}</span>}
      </div>

      {canPredict ? (
        !user ? (
          <p className="empty">Sign in to predict runs for Over {nextOver} (0–5, 6–10, 11+).</p>
        ) : existing ? (
          <div className="pred-locked">
            <span>Over {nextOver} pick</span>
            <b>{existing.bucket} runs</b>
          </div>
        ) : (
          <div className="bucket-row" role="group" aria-label={'Predict runs for over ' + nextOver}>
            {buckets.map((b) => (
              <button key={b} className="bucket-btn" disabled={busy} onClick={() => void submit(b)}>
                {b}
              </button>
            ))}
          </div>
        )
      ) : (
        <p className="empty">Innings complete · final leaderboard below.</p>
      )}

      {msg && (
        <p className="pred-msg" role="status">
          {msg}
        </p>
      )}

      {mine.length > 0 && (
        <div className="my-preds">
          <span className="eyebrow">Your picks</span>
          {mine.slice(0, 3).map((p) => (
            <div key={p.id} className="pred-row">
              <span>
                Inn {p.innings} · Ov {p.over} ({p.bucket})
              </span>
              <b>{p.points !== null
                ? '+' + p.points + ' pts'
                : m.innings[p.innings - 1]?.complete ? 'Not played' : 'Pending'}</b>
            </div>
          ))}
        </div>
      )}

      <div className="leaderboard-box">
        <span className="eyebrow">Live leaderboard</span>
        {!board.length ? (
          <p className="empty">No scored predictions yet this cycle.</p>
        ) : (
          <ol className="lb-list">
            {board.slice(0, 5).map((entry) => (
              <li key={entry.rank + '-' + entry.name}>
                <span className="lb-rank">#{entry.rank}</span>
                <span className="lb-name">{entry.name}</span>
                <b className="lb-pts">{entry.points} pts</b>
              </li>
            ))}
          </ol>
        )}
      </div>
    </section>
  )
}
