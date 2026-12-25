import { useEffect, useState } from 'react'
import { badge, current, describe, player, plural, rate, timeline, tone, type Match } from './model'
import { Chip } from './Scoreboard'

export function Feed({ m, select }: { m: Match; select: (seq: number) => void }) {
  const [key, setKey] = useState(false)
  const [paused, setPaused] = useState<number>()
  const [limit, setLimit] = useState(8)
  useEffect(() => {
    const pause = () => {
      if (scrollY > 310) setPaused((prev) => prev ?? m.lastSeq)
      else if (scrollY < 80) setPaused(undefined)
    }
    window.addEventListener('scroll', pause)
    return () => window.removeEventListener('scroll', pause)
  }, [m.lastSeq])
  const chase = m.history.find((x, i) => x.innings === 2 && m.history[i - 1]?.innings === 1)?.seq
  const rows = timeline(m).filter(
    (b) =>
      (!paused || b.seq <= paused) &&
      (!key || tone(b) || b.seq === chase || (current(m).complete && b.seq === m.lastSeq)),
  )
  return (
    <section className="panel feed">
      <div className="panelTitle">
        <div>
          <span className="eyebrow">Live commentary</span>
          <h2>Delivery updates</h2>
        </div>
        <div className="switch">
          {['Ball-by-ball', 'Key moments'].map((s, i) => (
            <button
              key={s}
              aria-pressed={key === !!i}
              onClick={() => {
                setKey(!!i)
                setPaused(undefined)
              }}
            >
              {s}
            </button>
          ))}
        </div>
      </div>
      {paused && m.lastSeq > paused && (
        <button
          className="new"
          onClick={() => {
            setPaused(undefined)
            window.scrollTo(0, 300)
          }}
        >
          ↑ {plural(m.lastSeq - paused, 'new delivery', 'new deliveries')}
        </button>
      )}
      {!rows.length && <p className="empty">{key ? 'No key moments yet.' : 'Waiting for the first delivery.'}</p>}
      {rows.slice(0, limit).map((b) => (
        <button key={b.seq} className={'delivery ' + tone(b)} onClick={() => select(b.seq)}>
          <code>{b.label}</code>
          <Chip ball={b} />
          <span>
            <b>
              {player(m, b.bowler)?.name} <em>to</em> {player(m, b.striker)?.name}
            </b>
            <small>
              {current(m).complete && b.seq === m.lastSeq ? 'Match complete · ' : ''}
              {b.innings === 2 && b.seq === chase ? 'Chase begins · ' : ''}
              {describe(m, b)}
            </small>
          </span>
          <span className="chev">›</span>
        </button>
      ))}
      {rows.length > limit && (
        <button className="more" onClick={() => setLimit(limit + 20)}>
          Earlier deliveries ↓
        </button>
      )}
    </section>
  )
}

export function Side({
  m,
  select,
  profile,
}: {
  m: Match
  select: (seq: number) => void
  profile: (id: string) => void
}) {
  const f = current(m)
  const balls = m.history.slice(-12)
  const lastBall = m.lastSix.at(-1)
  return (
    <aside>
      {!f.complete && (
        <section className="panel crease">
          <div className="panelTitle">
            <div>
              <span className="eyebrow">Match pulse</span>
              <h2>At the crease</h2>
            </div>
          </div>
          <div className="line labels">
            <span>Batting</span>
            <span>R</span>
            <span>B</span>
            <span>SR</span>
          </div>
          {[f.striker, f.nonStriker].map((id) => {
            const a = m.batting.find((p) => p.player === id)
            const onStrike = id === f.striker
            const justSix = onStrike && lastBall?.striker === id && lastBall?.outcome.bat === 6
            const justFour = onStrike && lastBall?.striker === id && lastBall?.outcome.bat === 4
            return (
              id && (
                <button
                  className={
                    onStrike
                      ? 'line active-batter' + (justSix ? ' six-hit' : justFour ? ' four-hit' : '')
                      : 'line'
                  }
                  key={id}
                  onClick={() => profile(id)}
                >
                  <b className="batter-name">
                    {onStrike && (
                      <svg className="bat-ico" viewBox="0 0 24 24" aria-hidden="true">
                        <path d="M14 4l6 6-9 9-4-1-1-4 8-10zM6 18l-2 2" />
                      </svg>
                    )}
                    {player(m, id)?.name}
                    {onStrike && <strong className="strike-dot" aria-label="on strike"> *</strong>}
                  </b>
                  <b>{a?.runs ?? 0}</b>
                  <span>{a?.balls ?? 0}</span>
                  <span>{rate(a?.strikeRate)}</span>
                </button>
              )
            )
          })}
          <div className="line labels">
            <span>Bowling</span>
            <span>W</span>
            <span>R</span>
            <span>Eco</span>
          </div>
          {m.bowling
            .filter((p) => p.player === f.bowler)
            .map((p) => (
              <button key={p.player} className="line" onClick={() => profile(p.player)}>
                <b>{player(m, p.player)?.name}</b>
                <b>{p.wickets}</b>
                <span>{p.conceded}</span>
                <span>{rate(p.economy)}</span>
              </button>
            ))}
          {!m.bowling.some((p) => p.player === f.bowler) && (
            <button className="line" onClick={() => profile(f.bowler!)}>
              <b>{player(m, f.bowler)?.name}</b>
              <span>0</span>
              <span>0</span>
              <span>–</span>
            </button>
          )}
        </section>
      )}
      <section className="panel momentum">
        <div className="panelTitle">
          <div>
            <span className="eyebrow">Recent form</span>
            <h2>Momentum</h2>
          </div>
          <small>Last {plural(balls.length, 'ball')}</small>
        </div>
        <div className="bars" role="group" aria-label="Last twelve deliveries">
          {balls.map((b) => (
            <button
              key={b.seq}
              aria-label={'Delivery ' + b.seq + ' · ' + describe(m, b)}
              title={describe(m, b)}
              onClick={() => select(b.seq)}
            >
              <i className={tone(b)} style={{ height: 10 + 6 * b.runs }} />
              <span>{badge(b)}</span>
            </button>
          ))}
        </div>
      </section>
    </aside>
  )
}
