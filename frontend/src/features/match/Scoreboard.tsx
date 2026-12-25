import { useEffect, useRef, useState } from 'react'
import { Ball3D, Stumps3D } from './Icons'
import { badge, current, plural, rate, short, tone, type Match, type Ball } from './model'

export function Crest({ id }: { id: string }) {
  return (
    <img
      className="crest"
      width="42"
      height="46"
      src={id === 'reef' ? '/reef.svg' : '/ridge.svg'}
      alt=""
    />
  )
}
export function Chip({ ball }: { ball: Ball }) {
  return <span className={'chip ' + tone(ball)}>{badge(ball)}</span>
}
export function Scoreboard({
  m,
  status,
  motion,
  select,
  home,
}: {
  m: Match
  status: string
  motion: number
  select: (seq: number) => void
  home: () => void
}) {
  const ref = useRef<HTMLElement>(null)
  const [mini, setMini] = useState(false)
  useEffect(() => {
    const io = new IntersectionObserver(([e]) => setMini(!e?.isIntersecting), {
      rootMargin: '-72px 0px 0px',
    })
    io.observe(ref.current!)
    return () => io.disconnect()
  }, [])
  const f = current(m),
    team = m.teams.find((t) => t.id === f.team)!,
    other = m.teams.find((t) => t.id !== f.team)!
  const first = m.innings[0]!,
    last = m.lastSix.at(-1)
  const { winner, marginRuns, marginWickets } = m.result
  const result = winner
    ? m.teams.find((t) => t.id === winner)?.name +
      ' won by ' +
      (marginRuns ? plural(marginRuns, 'run') : plural(marginWickets ?? 0, 'wicket'))
    : 'Match tied'
  return (
    <>
      <section className="hero" ref={ref} aria-label="Live score">
        <div className="meta">
          <span className="live">
            {!f.complete && status === 'live' && <Ball3D spinning size={15} />}
            {f.complete ? 'Final' : status === 'live' ? 'Live' : 'Paused'}
          </span>{' '}
          <span className="format-tag">T20</span> <i /> {f.innings === 1 ? '1st' : '2nd'} innings{' '}
          {f.freeHit && <strong className="free-hit">Free hit</strong>}
          {motion > 0 && last?.outcome.dismissal && (
            <span className="event-badge wicket-pop" aria-hidden="true">
              <Stumps3D size={16} />
              Wicket
            </span>
          )}
          {motion > 0 && last?.outcome.bat === 6 && (
            <span className="event-badge six-pop" aria-hidden="true">
              Six!
            </span>
          )}
          {motion > 0 && last?.outcome.bat === 4 && (
            <span className="event-badge four-pop" aria-hidden="true">
              Four!
            </span>
          )}
        </div>
        <h1>
          <Crest id={team.id} />
          <span>{team.name}</span>
        </h1>
        <div className="figures">
          <strong key={motion} className={motion && last ? 'score change ' + tone(last) : 'score'}>
            {f.runs}
            <span className="wickets">/{f.wickets}</span>
          </strong>
          <div className="stat-col">
            <span className="stat-main">
              <b>{f.overs}</b> overs
            </span>
            <span className="stat-sub">
              CRR <b>{rate(f.currentRate)}</b>
            </span>
          </div>
          {f.target !== null && (
            <div className="stat-col">
              <span className="stat-main">
                Target <b>{f.target}</b>
              </span>
              {!f.complete && (
                <span className="stat-sub">
                  RRR <b>{rate(f.requiredRate)}</b>
                </span>
              )}
            </div>
          )}
        </div>
        <div className="opponent">
          <span className="vs-label">vs</span> <Crest id={other.id} />
          <span>{other.name}</span>
          {f.innings === 2 && (
            <b className="first-inn">
              {first.runs}/{first.wickets}
            </b>
          )}
        </div>
        <div className="heroFoot">
          <div className="equation">
            {f.complete ? (
              result
            ) : f.innings === 2 ? (
              <>
                <strong>{f.remainingRuns}</strong> needed from{' '}
                <strong>{plural(f.remainingBalls ?? 0, 'ball')}</strong>
              </>
            ) : (
              <>
                <strong>{plural(f.remainingBalls ?? 0, 'ball')}</strong> remaining
              </>
            )}
          </div>
          <div className="recent" role="group" aria-label="Last six deliveries">
            <small>Last six</small>
            {m.lastSix.map((b, idx) => {
              const info =
                'Delivery ' +
                b.seq +
                ', ' +
                (b.outcome.dismissal || plural(b.runs, 'run') + ', ' + b.outcome.extra.toLowerCase())
              const celebrate =
                motion > 0 &&
                idx === m.lastSix.length - 1 &&
                (b.outcome.bat === 6 || b.outcome.bat === 4 || !!b.outcome.dismissal)
              return (
                <button
                  aria-label={info}
                  className={celebrate ? 'recent-btn burst ' + tone(b) : 'recent-btn'}
                  key={b.seq}
                  onClick={() => select(b.seq)}
                  title={info}
                >
                  <Chip ball={b} />
                </button>
              )
            })}
          </div>
        </div>
      </section>
      {mini && (
        <button className="mini" onClick={home} aria-label="Back to live scoreboard">
          <Crest id={team.id} />
          <span className="mini-team">{short(team.name)}</span>
          <b className="mini-score">
            {f.runs}/{f.wickets}
          </b>
          <span className="mini-ov">{f.overs} ov</span>
          {last && <Chip ball={last} />}
          <small>{status === 'live' ? 'Live' : status} ↑</small>
        </button>
      )}
    </>
  )
}
