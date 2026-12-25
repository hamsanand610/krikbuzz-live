import { useEffect, useRef, useState } from 'react'
import { badge, current, rate, short, tone, type Match, type Ball } from './model'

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
      (marginRuns
        ? marginRuns + (marginRuns === 1 ? ' run' : ' runs')
        : marginWickets + (marginWickets === 1 ? ' wicket' : ' wickets'))
    : 'Match tied'
  return (
    <>
      <section className="hero" ref={ref} aria-label="Live score">
        <div className="meta">
          <span className="live">{f.complete ? 'Final' : status === 'live' ? 'Live' : 'Paused'}</span>{' '}
          T20 <i /> {f.innings === 1 ? '1st' : '2nd'} innings {f.freeHit && <strong>Free hit</strong>}
        </div>
        <h1>
          <Crest id={team.id} />
          {team.name}
        </h1>
        <div className="figures">
          <strong key={motion} className={motion && last ? 'score change ' + tone(last) : 'score'}>
            {f.runs}/{f.wickets}
          </strong>
          <div>
            <b>{f.overs}</b> overs
            <span>
              CRR <b>{rate(f.currentRate)}</b>
            </span>
          </div>
          {f.target !== null && (
            <div>
              Target <b>{f.target}</b>
              {!f.complete && (
                <span>
                  RRR <b>{rate(f.requiredRate)}</b>
                </span>
              )}
            </div>
          )}
        </div>
        <div className="opponent">
          vs <Crest id={other.id} />
          {other.name}{' '}
          {f.innings === 2 && (
            <b>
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
                <strong>{f.remainingRuns}</strong> needed from <strong>{f.remainingBalls}</strong> balls
              </>
            ) : (
              <>
                <strong>{f.remainingBalls}</strong> balls remaining
              </>
            )}
          </div>
          <div className="recent" role="group" aria-label="Last six deliveries">
            <small>Last six</small>
            {m.lastSix.map((b) => (
              <button
                aria-label={
                  'Delivery ' +
                  b.seq +
                  ', ' +
                  (b.outcome.dismissal || b.runs + ' runs, ' + b.outcome.extra)
                }
                key={b.seq}
                onClick={() => select(b.seq)}
                title={
                  'Delivery ' +
                  b.seq +
                  ' · ' +
                  (b.outcome.dismissal || b.runs + ' runs, ' + b.outcome.extra)
                }
              >
                <Chip ball={b} />
              </button>
            ))}
          </div>
        </div>
      </section>
      {mini && (
        <button className="mini" onClick={home}>
          <Crest id={team.id} />
          {short(team.name)}{' '}
          <b>
            {f.runs}/{f.wickets}
          </b>{' '}
          {f.overs} ov {last && <Chip ball={last} />}
          <small>{status} ↑</small>
        </button>
      )}
    </>
  )
}
