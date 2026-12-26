import { useEffect, useState } from 'react'
import type { SummaryEvent } from '../../shared/api/matchStream'
import type { Match } from './model'

const ICONS: Record<string, string> = {
  bat: 'M14.5 3l6.5 6.5-9.5 9.5-3.5-3.5L14.5 3zM5 19l-2 2',
  bowl: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm-4.5 3c2.5 3.5 2.5 8.5 0 12m9-12c-2.5 3.5-2.5 8.5 0 12',
  over: 'M4 20V10m6 10V4m6 16v-7m4 7v-4',
  result: 'M8 21h8m-4-4v4m-5-17h10v5a5 5 0 0 1-10 0V4z',
  total: 'M3 12h18M3 6h18M3 18h12',
  extras: 'M12 5v14M5 12h14',
}

export function SummaryPanel({ m, summaries }: { m: Match; summaries: SummaryEvent[] }) {
  const cycleItems = summaries.filter((s) => s.cycle === m.cycle)
  const [selected, setSelected] = useState<number>(1)

  useEffect(() => {
    if (cycleItems.length && !cycleItems.some((s) => s.innings === selected)) {
      setSelected(cycleItems[cycleItems.length - 1]!.innings)
    }
  }, [cycleItems, selected])

  const active = cycleItems.find((s) => s.innings === selected) ?? cycleItems[0]

  return (
    <div className="summary-panel" aria-live="polite">
      {cycleItems.length > 1 && (
        <div className="switch summary-switch" role="group" aria-label="Select innings summary">
          {cycleItems.map((s) => (
            <button
              key={s.innings}
              type="button"
              aria-pressed={active?.innings === s.innings}
              onClick={() => setSelected(s.innings)}
            >
              Innings {s.innings}
            </button>
          ))}
        </div>
      )}
      {!active ? (
        <p className="empty">
          AI innings summary will appear automatically once Innings 1 finishes with three verified highlights.
        </p>
      ) : (
        <div className="summary-body">
          <div className="summary-head">
            <div>
              <strong>
                Innings {active.innings} · {active.teamName}
              </strong>
              <small>
                {active.score} in {active.overs} overs
              </small>
            </div>
            <span className="ai-tag">
              {active.status === 'AI_READY' ? 'AI · Verified' : 'Verified data'}
            </span>
          </div>
          {active.narrative && (
            <p className="summary-narrative">{active.narrative}</p>
          )}
          <ol className="summary-list">
            {active.highlights.slice(0, 3).map((h, idx) => (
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
