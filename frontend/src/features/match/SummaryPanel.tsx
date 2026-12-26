import { useEffect, useState } from 'react'
import { base } from '../../shared/api/config'
import type { Match } from './model'

type Highlight = { kind: string; title: string; detail: string }
type Summary = {
  matchId: string
  cycle: number
  innings: number
  teamName: string
  score: string
  overs: string
  status: string
  provider: string
  highlights: Highlight[]
}

const ICONS: Record<string, string> = {
  bat: 'M14.5 3l6.5 6.5-9.5 9.5-3.5-3.5L14.5 3zM5 19l-2 2',
  bowl: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm-4.5 3c2.5 3.5 2.5 8.5 0 12m9-12c-2.5 3.5-2.5 8.5 0 12',
  over: 'M4 20V10m6 10V4m6 16v-7m4 7v-4',
  result: 'M8 21h8m-4-4v4m-5-17h10v5a5 5 0 0 1-10 0V4z',
  total: 'M3 12h18M3 6h18M3 18h12',
  extras: 'M12 5v14M5 12h14',
}

export function SummaryPanel({ m }: { m: Match }) {
  const [items, setItems] = useState<Summary[]>([])
  const [selected, setSelected] = useState<number>(1)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let active = true
    async function load() {
      try {
        const res = await fetch(base + '/matches/' + m.id + '/summaries?cycle=' + m.cycle, { cache: 'no-store' })
        if (!res.ok) return
        const data = (await res.json()) as { summaries: Summary[] }
        if (active) {
          setItems(data.summaries)
          if (data.summaries.length && !data.summaries.some((s) => s.innings === selected)) {
            setSelected(data.summaries[data.summaries.length - 1]!.innings)
          }
        }
      } catch {
        /* Offline or temporarily unreachable: keep current state. */
      } finally {
        if (active) setLoading(false)
      }
    }
    void load()
    const timer = window.setInterval(() => void load(), 10_000)
    return () => {
      active = false
      window.clearInterval(timer)
    }
  }, [m.id, m.cycle, selected])

  const activeSummary = items.find((s) => s.innings === selected) ?? items[0]

  return (
    <div className="summary-panel" aria-live="polite">
      {items.length > 1 && (
        <div className="switch summary-switch" role="group" aria-label="Select innings summary">
          {items.map((s) => (
            <button
              key={s.innings}
              type="button"
              aria-pressed={activeSummary?.innings === s.innings}
              onClick={() => setSelected(s.innings)}
            >
              Innings {s.innings}
            </button>
          ))}
        </div>
      )}
      {loading && !activeSummary ? (
        <p className="empty">Checking completed innings summaries…</p>
      ) : !activeSummary ? (
        <p className="empty">
          AI innings summary will appear automatically once Innings 1 finishes with three verified highlights.
        </p>
      ) : (
        <div className="summary-body">
          <div className="summary-head">
            <div>
              <strong>
                Innings {activeSummary.innings} · {activeSummary.teamName}
              </strong>
              <small>
                {activeSummary.score} in {activeSummary.overs} overs
              </small>
            </div>
            <span className="ai-tag">
              {activeSummary.provider === 'verified' ? 'Verified data' : 'AI · Verified'}
            </span>
          </div>
          <ol className="summary-list">
            {activeSummary.highlights.slice(0, 3).map((h, idx) => (
              <li key={idx} className="summary-card">
                <svg viewBox="0 0 24 24" aria-hidden="true">
                  <path d={ICONS[h.kind] || ICONS.total} />
                </svg>
                <div>
                  <b>{h.title}</b>
                  <p>{h.detail}</p>
                </div>
              </li>
            ))}
          </ol>
        </div>
      )}
    </div>
  )
}
